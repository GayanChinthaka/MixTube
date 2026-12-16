package com.pokerlanka.mixtube.sync2

import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pokerlanka.mixtube.sync.crypto.SyncBytes
import com.pokerlanka.mixtube.sync.transport.SyncConnection
import com.pokerlanka.mixtube.sync2.crypto.MemberSecrets
import com.pokerlanka.mixtube.sync2.data.LinkedDatabase
import com.pokerlanka.mixtube.sync2.engine.LinkedException
import com.pokerlanka.mixtube.sync2.engine.Session
import com.pokerlanka.mixtube.sync2.linking.Channel
import com.pokerlanka.mixtube.sync2.linking.DeviceMeta
import com.pokerlanka.mixtube.sync2.linking.LanPipe
import com.pokerlanka.mixtube.sync2.linking.Offer
import com.pokerlanka.mixtube.sync2.linking.addDevice
import com.pokerlanka.mixtube.sync2.linking.awaitShown
import com.pokerlanka.mixtube.sync2.linking.createGroup
import com.pokerlanka.mixtube.sync2.linking.dial
import com.pokerlanka.mixtube.sync2.linking.joinGroup
import com.pokerlanka.mixtube.sync2.linking.listenOn
import com.pokerlanka.mixtube.sync2.linking.newOffer
import com.pokerlanka.mixtube.sync2.linking.reachScanned
import com.pokerlanka.mixtube.sync2.linking.reachTyped
import com.pokerlanka.mixtube.sync2.linking.readCode
import com.pokerlanka.mixtube.sync2.store.LocalStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Linking over a loopback WebSocket (spec/protocol.md, Channel), on real time: sockets don't follow a test clock. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class LanPairingTest {
    private val meta = DeviceMeta("app", "Phone", "android")

    private class Device(
        val keys: MemberSecrets,
        val db: LinkedDatabase,
        val local: LocalStore,
    ) {
        suspend fun session() = Session.open(db, local, keys)

        suspend fun group(): String? = db.groups().group()?.groupId
    }

    private fun TestScope.device(): Device = emptyDb().let { Device(newMember(), it, heldStore(it)) }

    private suspend fun TestScope.linked(): Device = device().also { createGroup(it.db, it.local, it.keys, meta, LINK) }

    private suspend fun offer(): Offer = newOffer("Phone", listenOn(listOf("127.0.0.1")))

    /** The member's side once the channel is open: says its group, then adds the other device. */
    private suspend fun add(
        member: Device,
        channel: Channel,
    ) = try {
        assertEquals(null, channel.greet(member.group()))
        addDevice(member.session(), channel, member.keys, LINK, null)
    } finally {
        (channel.pipe as LanPipe).close()
    }

    /** The new device's side once the channel is open: hears the member's group, then joins it. */
    private suspend fun join(
        joiner: Device,
        channel: Channel,
    ) = try {
        channel.greet(null)
        joinGroup(joiner.db, joiner.local, channel, joiner.keys, meta, JOINER, null)
    } finally {
        (channel.pipe as LanPipe).close()
    }

    private suspend fun assertLinked(
        member: Device,
        joiner: Device,
    ) {
        assertEquals(member.group(), joiner.group())
        assertTrue(SyncBytes.toHex(joiner.keys.did) in joiner.session().state.members)
        assertEquals(member.session().state.head, joiner.session().state.head)
    }

    @Test
    fun a_new_device_scans_a_member_s_code_and_joins() =
        runTest {
            val member = linked()
            val joiner = device()
            val offer = offer()
            withContext(Dispatchers.Default) {
                coroutineScope {
                    val added = async { add(member, awaitShown(offer)) }
                    join(joiner, reachScanned(readCode(offer.qr)))
                    added.await()
                }
            }
            offer.listening.stop()
            assertLinked(member, joiner)
        }

    @Test
    fun a_tv_shows_its_code_and_a_member_scans_it() =
        runTest {
            val member = linked()
            val tv = device()
            val offer = offer()
            withContext(Dispatchers.Default) {
                coroutineScope {
                    val joined = async { join(tv, awaitShown(offer)) }
                    add(member, reachScanned(readCode(offer.qr)))
                    joined.await()
                }
            }
            offer.listening.stop()
            assertLinked(member, tv)
        }

    @Test
    fun a_device_types_the_code_a_member_shows() =
        runTest {
            val member = linked()
            val joiner = device()
            val offer = offer()
            withContext(Dispatchers.Default) {
                coroutineScope {
                    val added = async { add(member, awaitShown(offer)) }
                    join(joiner, reachTyped(readCode(offer.qr).lan, offer.code))
                    added.await()
                }
            }
            offer.listening.stop()
            assertLinked(member, joiner)
        }

    @Test
    fun a_wrong_typed_code_links_nothing_and_the_right_one_still_does() =
        runTest {
            val member = linked()
            val joiner = device()
            val offer = offer()
            val wrong = ((offer.code.toInt() + 1) % 1_000_000).toString().padStart(6, '0')
            withContext(Dispatchers.Default) {
                coroutineScope {
                    val added = async { add(member, awaitShown(offer)) }
                    val refused = runCatching { reachTyped(readCode(offer.qr).lan, wrong) }.exceptionOrNull()
                    assertTrue("$refused", refused is LinkedException.WrongCode)
                    assertEquals(null, joiner.group())
                    join(joiner, reachTyped(readCode(offer.qr).lan, offer.code))
                    added.await()
                }
            }
            offer.listening.stop()
            assertLinked(member, joiner)
        }

    @Test
    fun a_silent_connection_does_not_hold_up_the_real_device() =
        runTest {
            val member = linked()
            val joiner = device()
            val offer = offer()
            withContext(Dispatchers.Default) {
                coroutineScope {
                    val silent = checkNotNull(dial(readCode(offer.qr).lan))
                    val added = async { add(member, awaitShown(offer)) }
                    join(joiner, reachScanned(readCode(offer.qr)))
                    added.await()
                    silent.close()
                }
            }
            offer.listening.stop()
            assertLinked(member, joiner)
        }

    @Test
    fun a_device_already_linked_to_another_adds_no_third() =
        runTest {
            val member = linked()
            val second = device()
            val third = device()
            val first = offer()
            withContext(Dispatchers.Default) {
                coroutineScope {
                    val added = async { add(member, awaitShown(first)) }
                    join(second, reachScanned(readCode(first.qr)))
                    added.await()
                }
            }
            first.listening.stop()
            val again = offer()
            val refused =
                withContext(Dispatchers.Default) {
                    coroutineScope {
                        val added = async { runCatching { add(member, awaitShown(again)) }.exceptionOrNull() }
                        runCatching { join(third, reachScanned(readCode(again.qr))) }
                        added.await()
                    }
                }
            again.listening.stop()
            assertTrue("$refused", refused is LinkedException.GroupFull)
            assertEquals(null, third.group())
            assertEquals(
                2,
                member
                    .session()
                    .state.members.size,
            )
        }

    @Test
    fun nobody_to_reach_on_the_network_says_so() =
        runTest {
            val error = runCatching { reachTyped(emptyList(), "123456") }.exceptionOrNull()
            assertTrue("$error", error is LinkedException.LanUnreachable)
        }

    @Test
    fun a_peer_that_closes_the_connection_stopped_rather_than_sent_something_wrong() =
        runTest {
            val closed =
                object : SyncConnection {
                    override suspend fun send(bytes: ByteArray) = Unit

                    override suspend fun receive(): ByteArray? = null

                    override fun close() = Unit
                }
            val error = runCatching { LanPipe(closed, null).receive() }.exceptionOrNull()
            assertTrue("$error", error is LinkedException.Stopped)
        }
}
