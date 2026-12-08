package com.pokerlanka.mixtube.sync2

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pokerlanka.mixtube.sync.identity.DeviceIdentity
import com.pokerlanka.mixtube.sync.protocol.CollectionWire
import com.pokerlanka.mixtube.sync.protocol.SyncCollection
import com.pokerlanka.mixtube.sync2.changes.PROFILES
import com.pokerlanka.mixtube.sync2.changes.batchContent
import com.pokerlanka.mixtube.sync2.changes.parseBatch
import com.pokerlanka.mixtube.sync2.data.KeptBatchRow
import com.pokerlanka.mixtube.sync2.data.KeptBatches
import com.pokerlanka.mixtube.sync2.data.LOCAL_PROFILE
import com.pokerlanka.mixtube.sync2.data.LinkReadRow
import com.pokerlanka.mixtube.sync2.data.LinkedDatabase
import com.pokerlanka.mixtube.sync2.data.ProfileLinkRow
import com.pokerlanka.mixtube.sync2.engine.Session
import com.pokerlanka.mixtube.sync2.service.LinkedProfiles
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.io.path.createTempDirectory

/** The one link this device syncs under, and the `profiles` collection that names the links (spec/protocol.md, Profiles). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class LinkedProfilesTest {
    private val other = "other-link"

    private fun profiles(db: LinkedDatabase) =
        LinkedProfiles(
            db,
            DeviceIdentity(ApplicationProvider.getApplicationContext()),
            KeptBatches(createTempDirectory("kept").toFile(), db.profiles()),
        )

    private fun watched(id: String) =
        mapOf(SyncCollection.WATCH_HISTORY to CollectionWire(listOf("""{"title":"t","videoId":"$id"}"""), 1, ""))

    private fun names(vararg lines: String) = listOf(parseBatch(batchContent(PROFILES, "", null, lines.toList())))

    @Test
    fun a_linked_device_keeps_its_link() =
        runTest {
            val g = LinkedGroup(this).apply { create() }
            val db = g.deviceDb()
            db.profiles().link(ProfileLinkRow(LOCAL_PROFILE, LINK, caughtUp = true))
            val linked = profiles(db)
            assertEquals(listOf(ProfileLinkRow(LOCAL_PROFILE, LINK, caughtUp = true)), linked.links(Session.open(db, g.store, g.a)))
            assertEquals(LINK, linked.activeLink())
        }

    @Test
    fun of_several_links_an_earlier_build_kept_the_one_the_group_record_names_stays() =
        runTest {
            val g = LinkedGroup(this).apply { create() }
            val db = g.deviceDb()
            db.profiles().link(ProfileLinkRow("kids-profile", other, caughtUp = true))
            db.profiles().link(ProfileLinkRow("default-profile", LINK, caughtUp = true))
            db.profiles().keep(KeptBatchRow(link = other, sender = "sender", collection = "watch_history"))
            val linked = profiles(db)
            assertEquals(listOf(ProfileLinkRow(LOCAL_PROFILE, LINK, caughtUp = true)), linked.links(Session.open(db, g.store, g.a)))
            assertEquals(0, db.profiles().keptCount(other))
        }

    @Test
    fun the_only_link_an_earlier_build_kept_stays() =
        runTest {
            val g = LinkedGroup(this).apply { create() }
            val db = g.deviceDb()
            db.profiles().link(ProfileLinkRow("default-profile", other, caughtUp = true))
            assertEquals(listOf(ProfileLinkRow(LOCAL_PROFILE, other, caughtUp = true)), profiles(db).links(Session.open(db, g.store, g.a)))
        }

    @Test
    fun a_restored_device_starts_its_own_link_when_nothing_was_synced() =
        runTest {
            val g = LinkedGroup(this).apply { create() }
            val (device, db) = restoredDevice(g)
            val row = profiles(db).links(Session.open(db, g.store, device))?.single()
            assertEquals(LOCAL_PROFILE, row?.profile)
            assertTrue(row?.caughtUp == true)
            assertNotEquals(LINK, row?.link)
        }

    @Test
    fun a_restored_device_links_to_the_one_link_synced() =
        runTest {
            val g = LinkedGroup(this).apply { create() }
            Session.open(g.deviceDb(), g.store, g.a).push(watched("aaaaaaaaaaa"), LINK)
            val (device, db) = restoredDevice(g)
            assertEquals(
                listOf(ProfileLinkRow(LOCAL_PROFILE, LINK, caughtUp = true)),
                profiles(db).links(Session.open(db, g.store, device)),
            )
        }

    @Test
    fun a_restored_device_reads_the_lowest_of_several_links_from_its_snapshot() =
        runTest {
            val g = LinkedGroup(this).apply { create() }
            Session.open(g.deviceDb(), g.store, g.a).apply {
                push(watched("aaaaaaaaaaa"), LINK)
                push(watched("bbbbbbbbbbb"), other)
            }
            val (device, db) = restoredDevice(g)
            assertEquals(
                listOf(ProfileLinkRow(LOCAL_PROFILE, minOf(LINK, other), caughtUp = false)),
                profiles(db).links(Session.open(db, g.store, device)),
            )
        }

    @Test
    fun this_device_s_link_goes_out_with_a_blank_name() =
        runTest {
            val db = emptyDb()
            db.profiles().link(ProfileLinkRow(LOCAL_PROFILE, LINK, caughtUp = true))
            val line =
                profiles(db)
                    .export()
                    .getValue(PROFILES)
                    .lines
                    .single()
            assertTrue(line, line.startsWith("""{"deleted":false,"hlc":""") && line.endsWith(""","link":"$LINK","name":""}"""))
        }

    @Test
    fun the_newer_record_wins_and_a_deleted_link_stops_syncing_here() =
        runTest {
            val db = emptyDb()
            db.profiles().link(ProfileLinkRow(LOCAL_PROFILE, LINK, caughtUp = true))
            val linked = profiles(db)
            linked.merge(names("""{"deleted":false,"hlc":"9:0:aaaaaaaa","link":"$LINK","name":"Home"}"""))
            linked.merge(names("""{"deleted":false,"hlc":"3:0:bbbbbbbb","link":"$LINK","name":"Older"}"""))
            assertEquals(
                "Home",
                db
                    .profiles()
                    .names()
                    .single()
                    .name,
            )
            linked.merge(names("""{"deleted":true,"hlc":"20:0:aaaaaaaa","link":"$LINK","name":"Home"}"""))
            assertEquals(emptyList<ProfileLinkRow>(), db.profiles().links())
            assertNotEquals(LINK, linked.welcomeLink())
        }

    @Test
    fun a_new_device_joins_this_device_s_link() =
        runTest {
            val db = emptyDb()
            db.profiles().link(ProfileLinkRow(LOCAL_PROFILE, LINK, caughtUp = true))
            assertEquals(LINK, profiles(db).welcomeLink())
        }

    @Test
    fun this_device_catches_up_while_its_link_is_unread_or_has_batches_or_reads_waiting() =
        runTest {
            val db = emptyDb()
            val linked = profiles(db)
            assertFalse("no link, nothing to catch up", linked.catchingUp())
            db.profiles().link(ProfileLinkRow(LOCAL_PROFILE, other, caughtUp = false))
            assertTrue("its link isn't read yet", linked.catchingUp())
            db.profiles().caughtUp(other)
            assertFalse(linked.catchingUp())
            val kept = db.profiles().keep(KeptBatchRow(link = other, sender = "sender", collection = "watch_history"))
            assertTrue("batches were kept for it", linked.catchingUp())
            db.profiles().applied(kept)
            db.profiles().saveReads(listOf(LinkReadRow(other, "sender", 1, "hash")))
            assertTrue("a read of its link is under way", linked.catchingUp())
        }
}
