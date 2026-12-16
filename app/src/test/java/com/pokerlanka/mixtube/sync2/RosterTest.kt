package com.pokerlanka.mixtube.sync2

import com.pokerlanka.mixtube.sync.crypto.SyncBytes
import com.pokerlanka.mixtube.sync.crypto.SyncCrypto
import com.pokerlanka.mixtube.sync2.crypto.MemberSecrets
import com.pokerlanka.mixtube.sync2.crypto.ProtocolError
import com.pokerlanka.mixtube.sync2.crypto.ProtocolException
import com.pokerlanka.mixtube.sync2.crypto.groupId
import com.pokerlanka.mixtube.sync2.roster.Entry
import com.pokerlanka.mixtube.sync2.roster.Op
import com.pokerlanka.mixtube.sync2.roster.RosterState
import com.pokerlanka.mixtube.sync2.roster.applyEntry
import com.pokerlanka.mixtube.sync2.roster.buildEntry
import com.pokerlanka.mixtube.sync2.roster.entryJson
import com.pokerlanka.mixtube.sync2.roster.epochDraft
import com.pokerlanka.mixtube.sync2.roster.forkWinner
import com.pokerlanka.mixtube.sync2.roster.memberSubject
import com.pokerlanka.mixtube.sync2.roster.parseEntry
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The roster rules of a group with devices only (spec/protocol.md, Roster). */
class RosterTest {
    private val a = newMember()
    private val b = newMember()
    private val c = newMember()
    private val group = groupId(a.sigPublic, a.kemPublic)

    private fun hex(member: MemberSecrets) = SyncBytes.toHex(member.did)

    private fun rejection(block: () -> Any): ProtocolError? =
        try {
            block()
            null
        } catch (e: ProtocolException) {
            e.error
        }

    private fun genesis(
        id: ByteArray = group,
        founders: List<MemberSecrets> = listOf(a),
    ): Entry =
        buildEntry(
            id,
            null,
            draft(Op.GENESIS, a).copy(
                add = founders.map { memberSubject(it.sigPublic, it.kemPublic) },
                epoch = epochDraft(SyncCrypto.randomBytes(32), id, 0, founders.map(::hex)),
            ),
            founders,
        )

    private fun add(
        state: RosterState,
        signer: MemberSecrets,
        joiner: MemberSecrets,
        signers: List<MemberSecrets> = listOf(signer, joiner),
    ): Entry =
        buildEntry(group, state, draft(Op.ADD, signer).copy(add = listOf(memberSubject(joiner.sigPublic, joiner.kemPublic))), signers)

    private fun remove(
        state: RosterState,
        signer: MemberSecrets,
        target: MemberSecrets,
    ): Entry {
        val stays = state.members.keys - hex(target)
        val draft =
            draft(Op.REMOVE, signer).copy(
                remove = listOf(hex(target)),
                epoch =
                    epochDraft(
                        SyncCrypto.randomBytes(32),
                        group,
                        state.epoch + 1,
                        stays.toList(),
                    ),
            )
        return buildEntry(group, state, draft, listOf(signer))
    }

    private val withB: RosterState by lazy {
        val start = applyEntry(null, genesis())
        applyEntry(start, add(start, a, b))
    }

    @Test
    fun a_group_starts_with_the_device_that_created_it_alone() {
        val state = applyEntry(null, genesis())
        assertEquals(setOf(hex(a)), state.members.keys)
        assertEquals(0, state.epoch)
    }

    @Test
    fun a_genesis_carries_the_id_its_device_s_keys_commit_to() {
        assertEquals(ProtocolError.ROSTER_GROUP, rejection { applyEntry(null, genesis(id = SyncCrypto.randomBytes(16))) })
    }

    @Test
    fun a_genesis_adds_exactly_one_device() {
        assertEquals(ProtocolError.ROSTER_OP, rejection { applyEntry(null, genesis(founders = listOf(a, b))) })
    }

    @Test
    fun a_role_field_from_an_older_group_is_malformed() {
        val json = entryJson(genesis()).jsonObject
        val subject = JsonObject(json.getValue("add").jsonArray[0].jsonObject + ("role" to JsonPrimitive("device")))
        val old = JsonObject(json + ("add" to JsonArray(listOf(subject))))
        assertEquals(ProtocolError.ROSTER_FORMAT, rejection { parseEntry(old) })
    }

    @Test
    fun an_added_device_signs_its_own_entry_too() {
        val state = applyEntry(null, genesis())
        assertTrue(hex(b) in applyEntry(state, add(state, a, b)).members)
        assertEquals(ProtocolError.ROSTER_SIGNATURE, rejection { applyEntry(state, add(state, a, b, signers = listOf(a))) })
    }

    @Test
    fun only_a_member_signs() {
        val state = applyEntry(null, genesis())
        assertEquals(ProtocolError.ROSTER_SIGNER, rejection { applyEntry(state, add(state, c, b)) })
    }

    @Test
    fun a_removal_starts_an_epoch_the_removed_device_never_holds_and_it_signs_no_more() {
        val removed = applyEntry(withB, remove(withB, a, b))
        assertEquals(1, removed.epoch)
        assertFalse(hex(b) in removed.members)
        assertEquals(0, removed.senders.getValue(hex(b)).until)
        assertEquals(ProtocolError.ROSTER_SIGNER, rejection { applyEntry(removed, add(removed, b, c)) })
    }

    @Test
    fun a_leave_removes_its_signer_alone_and_asks_for_a_rotate() {
        val leave = buildEntry(group, withB, draft(Op.LEAVE, b).copy(remove = listOf(hex(b))), listOf(b))
        val left = applyEntry(withB, leave)
        assertEquals(setOf(hex(a)), left.members.keys)
        assertTrue(left.rotate)
    }

    @Test
    fun the_last_device_can_t_leave() {
        val state = applyEntry(null, genesis())
        val leave = buildEntry(group, state, draft(Op.LEAVE, a).copy(remove = listOf(hex(a))), listOf(a))
        assertEquals(ProtocolError.ROSTER_OP, rejection { applyEntry(state, leave) })
    }

    @Test
    fun a_removal_wins_a_fork_against_an_add() {
        val removal = remove(withB, a, b)
        val addition = add(withB, b, c)
        assertEquals(removal, forkWinner(listOf(addition, removal)))
    }
}
