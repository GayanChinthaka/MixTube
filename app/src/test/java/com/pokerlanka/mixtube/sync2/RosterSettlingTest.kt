package com.pokerlanka.mixtube.sync2

import android.app.Application
import com.pokerlanka.mixtube.sync.crypto.SyncBytes
import com.pokerlanka.mixtube.sync.crypto.SyncCrypto
import com.pokerlanka.mixtube.sync2.crypto.MemberSecrets
import com.pokerlanka.mixtube.sync2.crypto.ProtocolException
import com.pokerlanka.mixtube.sync2.crypto.epochCommitment
import com.pokerlanka.mixtube.sync2.crypto.wrapEpochKey
import com.pokerlanka.mixtube.sync2.data.LinkedDatabase
import com.pokerlanka.mixtube.sync2.data.RosterPinRow
import com.pokerlanka.mixtube.sync2.data.toEntries
import com.pokerlanka.mixtube.sync2.engine.LinkedException
import com.pokerlanka.mixtube.sync2.engine.Session
import com.pokerlanka.mixtube.sync2.roster.Entry
import com.pokerlanka.mixtube.sync2.roster.Op
import com.pokerlanka.mixtube.sync2.roster.RosterState
import com.pokerlanka.mixtube.sync2.roster.applyEntry
import com.pokerlanka.mixtube.sync2.roster.buildEntry
import com.pokerlanka.mixtube.sync2.roster.entryHash
import com.pokerlanka.mixtube.sync2.roster.epochDraft
import com.pokerlanka.mixtube.sync2.roster.memberSubject
import com.pokerlanka.mixtube.sync2.store.LocalStore
import com.pokerlanka.mixtube.sync2.store.kcName
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Settling the roster through a session (spec/protocol.md, Forks). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RosterSettlingTest {
    private fun hex(member: MemberSecrets) = SyncBytes.toHex(member.did)

    private class Holding(
        val c: MemberSecrets,
        val state: RosterState,
        val db: LinkedDatabase,
        val local: LocalStore,
    )

    /** A group where C joined last, and B holding all of it. */
    private suspend fun holding(g: LinkedGroup): Holding {
        val c = newMember()
        val before = g.store.head()
        val add =
            buildEntry(
                g.group,
                before,
                draft(Op.ADD, g.a).copy(add = listOf(memberSubject(c.sigPublic, c.kemPublic))),
                listOf(g.a, c),
            )
        g.store.roster += add
        val db = g.deviceDb()
        val local = heldStore(db)
        local.addEntries(g.store.roster)
        val did = hex(g.b)
        g.store.holdKeys(local, 0, did)
        Session.open(db, local, g.b)
        return Holding(c, applyEntry(before, add), db, local)
    }

    private fun removal(
        g: LinkedGroup,
        state: RosterState,
        signer: MemberSecrets,
        target: MemberSecrets,
        stays: List<MemberSecrets>,
        key: ByteArray,
    ): Entry =
        buildEntry(
            g.group,
            state,
            draft(
                Op.REMOVE,
                signer,
            ).copy(remove = listOf(hex(target)), epoch = epochDraft(key, g.group, state.epoch + 1, stays.map(::hex))),
            listOf(signer),
        )

    private suspend fun Holding.holdWrap(
        g: LinkedGroup,
        epoch: Int,
        key: ByteArray,
    ) = local.putKey(
        epoch,
        kcName(epochCommitment(key, g.group, epoch)),
        hex(g.b),
        wrapEpochKey(g.b.kemPublic, g.group, epoch, g.b.did, key),
    )

    @Test
    fun two_devices_that_removed_each_other_pause_sync_until_the_user_keeps_one() =
        runTest {
            val g = LinkedGroup(this).apply { create() }
            val h = holding(g)
            val key = SyncCrypto.randomBytes(32)
            val keep = removal(g, h.state, g.a, h.c, listOf(g.a, g.b), key)
            val other = removal(g, h.state, h.c, g.a, listOf(g.b, h.c), SyncCrypto.randomBytes(32))
            h.holdWrap(g, 1, key)
            h.local.addEntries(listOf(keep, other))
            val before =
                h.db
                    .groups()
                    .roster()
                    .toEntries()

            val paused = runCatching { Session.open(h.db, h.local, g.b) }
            assertTrue(paused.exceptionOrNull() is LinkedException.Contested)
            assertEquals(
                "nothing was adopted",
                before,
                h.db
                    .groups()
                    .roster()
                    .toEntries(),
            )

            h.db.groups().addRosterPin(RosterPinRow(entryHash(keep)))
            val session = Session.open(h.db, h.local, g.b)
            assertEquals(entryHash(keep), session.state.head)
            assertFalse(hex(h.c) in session.state.members)
        }

    @Test
    fun a_removed_signer_is_ignored_with_no_question() =
        runTest {
            val g = LinkedGroup(this).apply { create() }
            val h = holding(g)
            val key = SyncCrypto.randomBytes(32)
            val honest = removal(g, h.state, g.a, h.c, listOf(g.a, g.b), key)
            val joiner = newMember()
            val other =
                buildEntry(
                    g.group,
                    h.state,
                    draft(Op.ADD, h.c).copy(add = listOf(memberSubject(joiner.sigPublic, joiner.kemPublic))),
                    listOf(h.c, joiner),
                )
            h.holdWrap(g, 1, key)
            h.local.addEntries(listOf(honest, other))
            assertEquals(entryHash(honest), Session.open(h.db, h.local, g.b).state.head)
        }

    @Test
    fun a_removal_that_extends_what_was_applied_says_removed() =
        runTest {
            val g = LinkedGroup(this).apply { create() }
            val h = holding(g)
            h.local.addEntries(listOf(removal(g, h.state, g.a, g.b, listOf(g.a, h.c), SyncCrypto.randomBytes(32))))
            assertTrue(runCatching { Session.open(h.db, h.local, g.b) }.exceptionOrNull() is LinkedException.Removed)
        }

    @Test
    fun a_changed_roster_that_leaves_this_device_out_deletes_nothing_by_itself() =
        runTest {
            val g = LinkedGroup(this).apply { create() }
            val h = holding(g)
            val rename = buildEntry(g.group, h.state, draft(Op.RENAME, g.b).copy(meta = mapOf(hex(g.b) to "x")), listOf(g.b))
            h.local.addEntries(listOf(rename))
            Session.open(h.db, h.local, g.b)
            h.local.addEntries(listOf(removal(g, h.state, g.a, g.b, listOf(g.a, h.c), SyncCrypto.randomBytes(32))))
            val opened = runCatching { Session.open(h.db, h.local, g.b) }
            assertTrue(opened.exceptionOrNull() is LinkedException.RemovalUnconfirmed)
            assertEquals(
                entryHash(rename),
                entryHash(
                    h.db
                        .groups()
                        .roster()
                        .toEntries()
                        .last(),
                ),
            )
        }

    @Test
    fun a_group_from_before_group_ids_committed_to_their_keys_is_refused() =
        runTest {
            val member = newMember()
            val group = SyncCrypto.randomBytes(16)
            val genesis =
                buildEntry(
                    group,
                    null,
                    draft(Op.GENESIS, member).copy(
                        add = listOf(memberSubject(member.sigPublic, member.kemPublic)),
                        epoch = epochDraft(SyncCrypto.randomBytes(32), group, 0, listOf(hex(member))),
                    ),
                    listOf(member),
                )
            assertThrows(ProtocolException::class.java) { applyEntry(null, genesis) }
        }
}
