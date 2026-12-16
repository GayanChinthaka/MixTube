package com.pokerlanka.mixtube.sync2.service

import android.content.Context
import com.pokerlanka.mixtube.di.ApplicationScope
import com.pokerlanka.mixtube.sync.crypto.SyncBytes
import com.pokerlanka.mixtube.sync.identity.DeviceIdentity
import com.pokerlanka.mixtube.sync2.crypto.isPairingCode
import com.pokerlanka.mixtube.sync2.crypto.normalizePairingCode
import com.pokerlanka.mixtube.sync2.data.GroupRecord
import com.pokerlanka.mixtube.sync2.data.LOCAL_PROFILE
import com.pokerlanka.mixtube.sync2.data.LinkedDatabase
import com.pokerlanka.mixtube.sync2.data.RosterPinRow
import com.pokerlanka.mixtube.sync2.device.DeviceKeys
import com.pokerlanka.mixtube.sync2.engine.ContestSide
import com.pokerlanka.mixtube.sync2.engine.LinkedException
import com.pokerlanka.mixtube.sync2.engine.Session
import com.pokerlanka.mixtube.sync2.engine.contestSides
import com.pokerlanka.mixtube.sync2.lan.LanMet
import com.pokerlanka.mixtube.sync2.lan.LanSync
import com.pokerlanka.mixtube.sync2.lan.lanPort
import com.pokerlanka.mixtube.sync2.linking.Channel
import com.pokerlanka.mixtube.sync2.linking.DeviceMeta
import com.pokerlanka.mixtube.sync2.linking.LanPipe
import com.pokerlanka.mixtube.sync2.linking.LinkRole
import com.pokerlanka.mixtube.sync2.linking.addDevice
import com.pokerlanka.mixtube.sync2.linking.advertisePairing
import com.pokerlanka.mixtube.sync2.linking.awaitShown
import com.pokerlanka.mixtube.sync2.linking.createGroup
import com.pokerlanka.mixtube.sync2.linking.deviceNames
import com.pokerlanka.mixtube.sync2.linking.findShowers
import com.pokerlanka.mixtube.sync2.linking.joinGroup
import com.pokerlanka.mixtube.sync2.linking.linkRole
import com.pokerlanka.mixtube.sync2.linking.listen
import com.pokerlanka.mixtube.sync2.linking.newOffer
import com.pokerlanka.mixtube.sync2.linking.reachScanned
import com.pokerlanka.mixtube.sync2.linking.reachTyped
import com.pokerlanka.mixtube.sync2.linking.readCode
import com.pokerlanka.mixtube.sync2.linking.removeDevices
import com.pokerlanka.mixtube.sync2.linking.renameDevice
import com.pokerlanka.mixtube.sync2.roster.devicesAddedBy
import com.pokerlanka.mixtube.sync2.store.LocalStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

private const val NAME_LIMIT = 64
private const val PLATFORM = "android"

/** Where linking another device is: the codes this device shows, and the outcome. */
sealed interface LinkPhase {
    data object Idle : LinkPhase

    /** This device shows [qr] and the six-digit [code], and waits for the other device. */
    data class Showing(
        val qr: String,
        val code: String,
    ) : LinkPhase

    /** Finding the other device, or adding one to the other's group. */
    data object Linking : LinkPhase

    data object Done : LinkPhase

    data class Failed(
        val error: LinkedError,
    ) : LinkPhase
}

data class LinkedDevice(
    val id: String,
    val name: String,
    val platform: String,
    val thisDevice: Boolean,
    /** When it last synced with this device on this network. */
    val seen: Long? = null,
)

/** What the Linked devices screen can do. Linking runs in the application scope, so it survives the screen. */
@Singleton
class LinkedActions
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val db: LinkedDatabase,
        private val keys: DeviceKeys,
        private val sync: LinkedSync,
        private val identity: DeviceIdentity,
        private val local: LocalStore,
        lan: LanSync,
        private val lanMet: LanMet,
        private val reset: LinkedReset,
        private val profiles: LinkedProfiles,
        @ApplicationScope private val scope: CoroutineScope,
    ) {
        private val phase = MutableStateFlow<LinkPhase>(LinkPhase.Idle)
        private var task: Job? = null

        val group: Flow<GroupRecord?> = db.groups().observeGroup()
        val lastSync: StateFlow<LastSync?> = sync.lastSync
        val link: StateFlow<LinkPhase> = phase.asStateFlow()
        val nearby: StateFlow<Map<String, Long>> = lan.nearby

        private suspend fun meta() = DeviceMeta(identity.deviceId(), identity.deviceName(), PLATFORM)

        private suspend fun session(): Session = sync.open(keys.load())

        private fun linkedNow() {
            LinkedSyncWorker.schedule(context)
            scope.launch { sync.syncNow() }
        }

        /** This group's devices, this one first. */
        suspend fun devices(): List<LinkedDevice> {
            val session = session()
            val names = deviceNames(session)
            val me = SyncBytes.toHex(session.device.did)
            val met = lanMet.times(session.record.groupId)
            return session.state.members.keys
                .map { id -> LinkedDevice(id, names[id]?.name.orEmpty(), names[id]?.platform.orEmpty(), id == me, met[id]) }
                .sortedByDescending { it.thisDevice }
        }

        suspend fun rename(
            id: String,
            name: String,
        ) {
            val session = session()
            val current = deviceNames(session)[id] ?: DeviceMeta("", "", "")
            renameDevice(session, keys.load(), id, current.copy(name = name.trim().take(NAME_LIMIT)))
        }

        /** Removes [id] and [also]. */
        suspend fun remove(
            id: String,
            also: List<String>,
        ) {
            // The cut names what this device has read, so read what it can first (spec/protocol.md, Removal).
            sync.syncNow()
            removeDevices(session(), keys.load(), also + id)
            db.snapshots().snapshotSoon()
        }

        /** The current devices [id] added, for the user to remove with it if they don't recognise them. */
        suspend fun addedBy(id: String): List<String> = devicesAddedBy(session().entries, id)

        /** Leaves the group, telling the others ([LinkedReset.leave]). */
        suspend fun leave() = reset.leave()

        /** Why the last leave couldn't tell the other devices, while the user decides. */
        val leaveFailed: StateFlow<LinkedError?> = reset.leaveFailed

        fun keepGroup() = reset.keepGroup()

        /** The sides to choose between while two devices have removed each other. */
        suspend fun contest(): List<ContestSide> = contestSides(db, local, keys.load())

        /** Keeps one side on this device, and syncs from it. */
        suspend fun keepSide(entry: String) {
            if (contest().none { it.entry == entry }) throw LinkedException.Unexpected()
            db.groups().addRosterPin(RosterPinRow(entry))
            LinkedSyncWorker.syncSoon(context, announce = true)
        }

        /** Forgets the group and this device's keys without telling the others, as after being removed. */
        suspend fun forget() = reset.forget()

        val syncing: StateFlow<Boolean> = sync.syncing

        fun syncNow() = LinkedSyncWorker.syncSoon(context, announce = true)

        /** Shows a QR code and a six-digit code until another device on this network scans or types it, then links the two. */
        fun showCode() =
            start {
                val listening = listen() ?: throw LinkedException.LanUnreachable()
                val advert = advertisePairing(context, listening)
                try {
                    val offer = newOffer(meta().name, listening)
                    phase.value = LinkPhase.Showing(offer.qr, offer.code)
                    val channel = awaitShown(offer)
                    phase.value = LinkPhase.Linking
                    link(channel, shower = true)
                } finally {
                    advert.stop()
                    listening.stop()
                }
            }

        /** Links with the device whose QR code was scanned. */
        fun enterQr(text: String) = start { link(reachScanned(readCode(text)), shower = false) }

        /** Links with the device on this network that shows [typed]. */
        fun enterCode(typed: String) =
            start {
                val code = normalizePairingCode(typed)
                if (!isPairingCode(code)) throw LinkedException.WrongCode()
                link(reachTyped(findShowers(context), code), shower = false)
            }

        fun cancel() {
            task?.cancel()
            phase.value = LinkPhase.Idle
        }

        /** Links the two devices as [linkRole] says; a group started for this link goes again if the link fails. */
        private suspend fun link(
            channel: Channel,
            shower: Boolean,
        ) {
            try {
                val mine = db.groups().group()?.groupId
                when (linkRole(mine, channel.greet(mine), shower)) {
                    LinkRole.ADD -> add(channel)
                    LinkRole.JOIN -> join(channel)
                    LinkRole.START -> startAndAdd(channel)
                }
            } finally {
                (channel.pipe as? LanPipe)?.close()
            }
            linkedNow()
        }

        private suspend fun add(channel: Channel) {
            addDevice(session(), channel, keys.load(), profiles.welcomeLink(), lanPort(context))
        }

        private suspend fun join(channel: Channel) {
            joinGroup(db, local, channel, keys.fresh(), meta(), LOCAL_PROFILE, lanPort(context))
        }

        private suspend fun startAndAdd(channel: Channel) {
            createGroup(db, local, keys.fresh(), meta(), profiles.welcomeLink())
            try {
                add(channel)
            } catch (e: Throwable) {
                withContext(NonCancellable) { reset.forget() }
                throw e
            }
        }

        private fun start(block: suspend () -> Unit) {
            if (task?.isActive == true) return
            phase.value = LinkPhase.Linking
            task =
                scope.launch {
                    phase.value =
                        try {
                            block()
                            LinkPhase.Done
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            LinkPhase.Failed(e.linkedError())
                        }
                }
        }
    }
