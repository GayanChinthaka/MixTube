package com.pokerlanka.mixtube.sync2.service

import android.content.Context
import android.util.Log
import com.pokerlanka.mixtube.sync.apply.PeerInfo
import com.pokerlanka.mixtube.sync.apply.SyncApplier
import com.pokerlanka.mixtube.sync.crypto.SyncBytes
import com.pokerlanka.mixtube.sync.identity.DeviceIdentity
import com.pokerlanka.mixtube.sync.protocol.CollectionWire
import com.pokerlanka.mixtube.sync.protocol.SyncCollection
import com.pokerlanka.mixtube.sync2.changes.COLLECTION_TABLES
import com.pokerlanka.mixtube.sync2.changes.IncomingBatch
import com.pokerlanka.mixtube.sync2.changes.TableChanges
import com.pokerlanka.mixtube.sync2.changes.applyBatches
import com.pokerlanka.mixtube.sync2.changes.collectionsToPush
import com.pokerlanka.mixtube.sync2.crypto.MemberSecrets
import com.pokerlanka.mixtube.sync2.data.KeptBatches
import com.pokerlanka.mixtube.sync2.data.LinkedDatabase
import com.pokerlanka.mixtube.sync2.data.ProfileLinkRow
import com.pokerlanka.mixtube.sync2.device.DeviceKeys
import com.pokerlanka.mixtube.sync2.engine.LinkedException
import com.pokerlanka.mixtube.sync2.engine.Session
import com.pokerlanka.mixtube.sync2.engine.collectGarbage
import com.pokerlanka.mixtube.sync2.engine.isDue
import com.pokerlanka.mixtube.sync2.engine.writeSnapshot
import com.pokerlanka.mixtube.sync2.linking.DeviceMeta
import com.pokerlanka.mixtube.sync2.linking.deviceNames
import com.pokerlanka.mixtube.sync2.linking.rotateEpoch
import com.pokerlanka.mixtube.sync2.roster.Op
import com.pokerlanka.mixtube.sync2.store.LocalStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** When the last sync ran, and why it failed if it did. */
data class LastSync(
    val atMs: Long,
    val error: LinkedError?,
)

/** What one sync applied from one device. */
data class Received(
    val from: String,
    val changes: Int,
)

/**
 * One sync of this device's group, for the worker and for Sync now, one at a time.
 */
@Singleton
class LinkedSync
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val db: LinkedDatabase,
        private val keys: DeviceKeys,
        private val applier: SyncApplier,
        private val identity: DeviceIdentity,
        private val local: LocalStore,
        private val indicator: SyncIndicator,
        private val reset: LinkedReset,
        private val tables: TableChanges,
        private val profiles: LinkedProfiles,
        private val kept: KeptBatches,
        private val leaving: LeftOut,
    ) {
        private val running = Mutex()
        private val last = MutableStateFlow<LastSync?>(null)
        private val active = MutableStateFlow(false)
        private val arrivals = MutableSharedFlow<Received>(extraBufferCapacity = 16)

        val lastSync: StateFlow<LastSync?> = last.asStateFlow()

        val syncing: StateFlow<Boolean> = active.asStateFlow()

        /** Each device a sync the user asked for applied changes from. */
        val received: SharedFlow<Received> = arrivals.asSharedFlow()

        /** A session on what this device holds of its group. */
        suspend fun open(device: MemberSecrets): Session = Session.open(db, local, device)

        /** [announce]: say what arrived, for a sync the user asked for; the others stay silent. */
        suspend fun syncNow(announce: Boolean = false): LastSync =
            running.withLock {
                active.value = true
                // A cancelled sync is not a failed one: it stops, and the next run picks up where it left off.
                val error =
                    try {
                        withContext(Dispatchers.Default) { run(announce) }
                        null
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // Out of the group: a verified roster drops this device.
                        when (e) {
                            is LinkedException.Removed -> reset.removed()
                            is LinkedException.RemovalUnconfirmed -> LinkedSyncWorker.cancel(context)
                        }
                        e.linkedError()
                    } finally {
                        active.value = false
                        indicator.hide()
                    }
                error?.let { Log.w(TAG, "Linked-devices sync failed: $it") }
                LastSync(System.currentTimeMillis(), error).also { last.value = it }
            }

        private suspend fun export(collections: List<String> = SyncCollection.ANDROID_SYNCABLE): Map<String, CollectionWire> =
            applier.exportPayload(collections, identity.hlcNode(), identity.newClock().now().encode())

        /**
         * Uploads what changed in [link] here, exporting only the collections that can have changed: exporting
         * the whole library on every sync held tens of megabytes at once, several times a minute
         * while another device played.
         */
        private suspend fun push(
            session: Session,
            link: String,
            leftOut: Set<String>,
        ): Int {
            val lastSent = db.sent().lastSent(link).associate { it.collection to it.sentAt }
            val collections = collectionsToPush(sendable(leftOut), tables.unchanged(), lastSent, System.currentTimeMillis())
            val tracked = collections.filter { it in COLLECTION_TABLES }
            tables.exporting(tracked)
            return try {
                session.push(export(collections), link)
            } catch (e: Throwable) {
                tables.failed(tracked)
                throw e
            }
        }

        private suspend fun run(announce: Boolean) {
            if (reset.leaveFailed.value != null) return
            db.groups().group() ?: return
            val device = keys.load()
            var session = open(device)
            // A group links two devices: once the other one disconnected or was removed, this one disconnects too.
            if (session.state.members.size == 1 && session.entries.any { it.op == Op.LEAVE || it.op == Op.REMOVE }) {
                reset.forget()
                return
            }
            val links = profiles.links(session)
            // A device left: start the epoch it never receives before writing anything, then read the roster back (spec/protocol.md, Leaving).
            if (session.state.rotate) {
                if (rotateEpoch(session, device)) db.snapshots().snapshotSoon()
                session = open(device)
            }
            exchange(session, links, announce)
            session.collectGarbage(links.mapTo(HashSet<String?>()) { it.link } + null)
        }

        /**
         * Sends this device's changes when it has a link, then reads its link's batches: they are applied after what was
         * kept for it, and batches of other links are kept.
         */
        private suspend fun exchange(
            session: Session,
            links: List<ProfileLinkRow>,
            announce: Boolean,
        ) {
            val active = profiles.activeLink()
            val leftOut = leaving.current()
            var names: Map<String, DeviceMeta>? = null
            val hlc = identity.newClock().now().encode()
            val counts = mutableMapOf<String, Int>()
            var merged = 0L
            var named = 0L

            suspend fun apply(
                sender: String,
                read: List<IncomingBatch>,
            ) {
                // A collection this device leaves out is read and counts as consumed, but isn't merged.
                val batches = read.filterNot { it.collection in leftOut }
                if (batches.isEmpty()) return
                val meta = (names ?: deviceNames(session).also { names = it })[sender]
                applyBatches(db.sent(), checkNotNull(active), batches, System.currentTimeMillis(), ::export) { received ->
                    applier.applyPayload(PeerInfo(sender, meta?.name.orEmpty(), meta?.platform.orEmpty()), received, hlc, onceEach = false)
                    counts.merge(sender, received.values.sumOf { it.lines.size }, Int::plus)
                }
                merged += batches.sumOf { it.size.toLong() }
            }

            suspend fun route(read: Map<String, List<IncomingBatch>>) {
                for ((sender, all) in read) {
                    val (names, batches) = all.partition { it.link == null }
                    profiles.merge(names)
                    named += names.sumOf { it.size.toLong() }
                    val (here, elsewhere) = batches.partition { it.link == active }
                    elsewhere.forEach { kept.keep(checkNotNull(it.link), sender, it) }
                    if (here.isNotEmpty()) apply(sender, here)
                }
            }

            for (row in links.filterNot { it.caughtUp }) {
                route(session.startReading(row.link) ?: continue)
                db.profiles().caughtUp(row.link)
            }
            // A collection taken back is read from each link's newest snapshot, as when a device links to it, and sent
            // again only once that read is done (spec/protocol.md, Leaving collections out).
            val catchingUp = leaving.catchingUp()
            var started = true
            if (catchingUp.isNotEmpty() && db.profiles().reads().isEmpty()) {
                for (row in links) {
                    val read = session.startReading(row.link)
                    if (read == null) started = false else route(read.only(catchingUp))
                }
            }
            if (active != null) {
                while (true) {
                    val batch = kept.first(active) ?: break
                    apply(batch.sender, listOf(batch.batch))
                    kept.applied(batch)
                }
            }
            val pushed = (if (active != null) push(session, active, leftOut + catchingUp) else 0) + session.push(profiles.export(), null)
            val pulled = session.pull(links.mapTo(HashSet<String?>()) { it.link } + null)
            if (pushed > 0 || merged > 0 || pulled.batches.isNotEmpty()) indicator.show()
            route(pulled.batches)
            session.finish(pulled)
            // Finishing the pull is what drops the reads it completed.
            if (catchingUp.isNotEmpty() && started && db.profiles().reads().isEmpty()) leaving.caughtUp(catchingUp)
            if (announce) {
                counts.filterValues { it > 0 }.forEach { (sender, changes) ->
                    arrivals.tryEmit(Received(names?.get(sender)?.name.orEmpty(), changes))
                }
            }
            val now = System.currentTimeMillis()
            db.snapshots().noteMerged("", named, now)
            if (db.snapshots().isDue("", now)) session.writeSnapshot(profiles.export(), null)
            if (active == null) return
            db.snapshots().noteMerged(active, merged, now)
            // A snapshot must hold every collection of the link, so a device that leaves some out writes none.
            if (leftOut.isEmpty() && db.snapshots().isDue(active, now) && holdsAll(active)) session.writeSnapshot(export(), active)
        }

        /** The batches of [collections] only. */
        private fun Map<String, List<IncomingBatch>>.only(collections: Set<String>) =
            mapValues { (_, batches) -> batches.filter { it.collection in collections } }

        /** Whether everything this device read of [link] is merged: nothing kept for it, nothing left to catch up. */
        private suspend fun holdsAll(link: String): Boolean = kept.count(link) == 0 && db.profiles().reads().none { it.link == link }

        private companion object {
            const val TAG = "LinkedSync"
        }
    }
