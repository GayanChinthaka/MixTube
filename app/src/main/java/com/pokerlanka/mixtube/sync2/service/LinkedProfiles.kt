package com.pokerlanka.mixtube.sync2.service

import com.pokerlanka.mixtube.sync.identity.DeviceIdentity
import com.pokerlanka.mixtube.sync.identity.Hlc
import com.pokerlanka.mixtube.sync.protocol.CollectionWire
import com.pokerlanka.mixtube.sync.protocol.SyncSerialization
import com.pokerlanka.mixtube.sync2.changes.IncomingBatch
import com.pokerlanka.mixtube.sync2.changes.PROFILES
import com.pokerlanka.mixtube.sync2.data.KeptBatches
import com.pokerlanka.mixtube.sync2.data.LOCAL_PROFILE
import com.pokerlanka.mixtube.sync2.data.LinkedDatabase
import com.pokerlanka.mixtube.sync2.data.ProfileLinkRow
import com.pokerlanka.mixtube.sync2.data.ProfileNameRow
import com.pokerlanka.mixtube.sync2.engine.Session
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** A record of the `profiles` collection (spec/protocol.md, Profiles). */
@Serializable
private data class ProfileRecord(
    val deleted: Boolean,
    val hlc: String,
    val link: String,
    val name: String,
)

private val records = Json { ignoreUnknownKeys = true }

/**
 * The one link this device's data syncs under, as [LOCAL_PROFILE], and the `profiles` records that name the links
 * of the group (spec/protocol.md, Profiles).
 */
@Singleton
class LinkedProfiles
    @Inject
    constructor(
        private val db: LinkedDatabase,
        private val identity: DeviceIdentity,
        private val kept: KeptBatches,
    ) {
        private val dao get() = db.profiles()

        /** The link this device syncs under, or null while it has none. */
        suspend fun activeLink(): String? = dao.linkOf(LOCAL_PROFILE)

        /** Whether this device has a link still to read or batches kept for it: its data isn't all here. */
        suspend fun catchingUp(): Boolean {
            val row = dao.links().firstOrNull { it.profile == LOCAL_PROFILE } ?: return false
            return !row.caughtUp || kept.count(row.link) > 0 || dao.reads().any { it.link == row.link }
        }

        /**
         * This device's link, or null while it can't tell yet. Of several links an earlier build kept here, the one the
         * group record names stays. A restored device, whose group record names no link, links to the one link the logs
         * name, or the lowest of several, read from its snapshot (spec/protocol.md, Recovery); a device with no link
         * otherwise starts a new one.
         */
        suspend fun links(session: Session): List<ProfileLinkRow>? {
            keepOneLink(session.record.link)
            dao.links().takeIf { it.isNotEmpty() }?.let { return it }
            val named = if (session.record.link.isEmpty()) session.namedLinks() ?: return null else emptySet()
            // The restore already read every log, so a link that is the only one it found needs no catching up.
            dao.choose(LOCAL_PROFILE, named.minOrNull() ?: UUID.randomUUID().toString(), caughtUp = named.size <= 1)
            return dao.links()
        }

        private suspend fun keepOneLink(groupLink: String) {
            val rows = dao.links()
            if (rows.none { it.profile == LOCAL_PROFILE }) {
                (rows.firstOrNull { it.link == groupLink } ?: rows.singleOrNull())?.let { dao.moveProfile(it.profile, LOCAL_PROFILE) }
            }
            dao.links().filter { it.profile != LOCAL_PROFILE }.forEach { unlink(it.profile, it.link) }
        }

        private suspend fun unlink(
            profile: String,
            link: String,
        ) {
            dao.unlink(profile)
            kept.drop(link)
            dao.dropReads(link)
        }

        /** The link a new device joins: this device's when it syncs, otherwise a new one. */
        suspend fun welcomeLink(): String = activeLink() ?: UUID.randomUUID().toString()

        /** This device's `profiles` records, after naming its link when no record does; a blank name is a default profile never renamed. */
        suspend fun export(): Map<String, CollectionWire> {
            val names = dao.names().associateBy { it.link }
            for (row in dao.links()) {
                if (names[row.link] == null) record(row.link, "", deleted = false)
            }
            val lines =
                dao.names().map {
                    SyncSerialization.canonicalJson(
                        records.encodeToJsonElement(ProfileRecord.serializer(), ProfileRecord(it.deleted, it.hlc, it.link, it.name)),
                    )
                }
            return mapOf(PROFILES to CollectionWire(lines, lines.size, ""))
        }

        /** Merges other devices' `profiles` records, last writer wins: a deleted link stops syncing here, even the only one. */
        suspend fun merge(batches: List<IncomingBatch>) {
            for (line in batches.flatMap { it.lines }) {
                val record = runCatching { records.decodeFromString(ProfileRecord.serializer(), line) }.getOrNull() ?: continue
                val current = dao.names().firstOrNull { it.link == record.link }
                if (current != null && Hlc.compareEncoded(record.hlc, current.hlc) <= 0) continue
                identity.observe(Hlc.decode(record.hlc).physicalMs)
                dao.saveNames(listOf(ProfileNameRow(record.link, record.name, record.hlc, record.deleted)))
                val profile = dao.links().firstOrNull { it.link == record.link }?.profile ?: continue
                if (record.deleted) unlink(profile, record.link)
            }
        }

        private suspend fun record(
            link: String,
            name: String,
            deleted: Boolean,
        ) = dao.saveNames(listOf(ProfileNameRow(link, name, Hlc(identity.editTime(), 0, identity.hlcNode()).encode(), deleted)))
    }
