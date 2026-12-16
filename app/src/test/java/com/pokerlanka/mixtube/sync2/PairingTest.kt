package com.pokerlanka.mixtube.sync2

import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pokerlanka.mixtube.sync2.crypto.WrongCodeException
import com.pokerlanka.mixtube.sync2.crypto.isPairingCode
import com.pokerlanka.mixtube.sync2.crypto.normalizePairingCode
import com.pokerlanka.mixtube.sync2.engine.LinkedException
import com.pokerlanka.mixtube.sync2.linking.Channel
import com.pokerlanka.mixtube.sync2.linking.LinkRole
import com.pokerlanka.mixtube.sync2.linking.Message
import com.pokerlanka.mixtube.sync2.linking.Offer
import com.pokerlanka.mixtube.sync2.linking.Pipe
import com.pokerlanka.mixtube.sync2.linking.linkRole
import com.pokerlanka.mixtube.sync2.linking.listenOn
import com.pokerlanka.mixtube.sync2.linking.newOffer
import com.pokerlanka.mixtube.sync2.linking.readCode
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlinx.coroutines.channels.Channel as Queue

/** Two ends of a pipe in memory; closing one end stops the other's receive, as a closed socket does. */
private class MemoryPipe(
    private val inbox: Queue<ByteArray>,
    private val outbox: Queue<ByteArray>,
) : Pipe {
    override suspend fun send(bytes: ByteArray) = outbox.send(bytes)

    override suspend fun receive(): ByteArray = inbox.receiveCatching().getOrNull() ?: throw LinkedException.Stopped()

    fun close() {
        outbox.close()
    }
}

private fun pipes(): Pair<MemoryPipe, MemoryPipe> {
    val forth = Queue<ByteArray>(Queue.UNLIMITED)
    val back = Queue<ByteArray>(Queue.UNLIMITED)
    return MemoryPipe(back, forth) to MemoryPipe(forth, back)
}

/** The sealed channel a device opens by scanning the QR code or typing the six digits (spec/protocol.md, Channel). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class PairingTest {
    private val offer: Offer = runBlocking { newOffer("Living room TV", listenOn(listOf("127.0.0.1"))) }

    @After
    fun stop() = offer.listening.stop()

    /** The shower's side of one connection, closing its end when the connection doesn't hold the code. */
    private suspend fun show(end: MemoryPipe): Channel? = Channel.shower(end, offer, end.receive()).also { if (it == null) end.close() }

    private suspend fun assertTalk(
        a: Channel,
        b: Channel,
    ) {
        a.send(Message.Hello("group"))
        assertEquals(Message.Hello("group"), b.receive())
        b.send(Message.Done)
        assertEquals(Message.Done, a.receive())
    }

    @Test
    fun a_scanned_qr_code_opens_the_same_channel_on_both_sides() =
        runTest {
            val (scanner, shower) = pipes()
            coroutineScope {
                val shown = async { show(shower) }
                val scanned = Channel.scanner(scanner, readCode(offer.qr))
                assertTalk(scanned, checkNotNull(shown.await()))
            }
        }

    @Test
    fun a_typed_code_opens_the_same_channel_on_both_sides() =
        runTest {
            val (enterer, shower) = pipes()
            coroutineScope {
                val shown = async { show(shower) }
                val typed = Channel.enterer(enterer, offer.code)
                assertTalk(typed, checkNotNull(shown.await()))
            }
        }

    @Test
    fun a_wrong_code_links_nothing_on_either_side() =
        runTest {
            val wrong = ((offer.code.toInt() + 1) % 1_000_000).toString().padStart(6, '0')
            val (enterer, shower) = pipes()
            coroutineScope {
                val shown = async { show(shower) }
                assertTrue(runCatching { Channel.enterer(enterer, wrong) }.exceptionOrNull() is WrongCodeException)
                assertNull(shown.await())
            }
        }

    @Test
    fun five_wrong_codes_end_the_code_so_six_digits_can_t_be_guessed() =
        runTest {
            val wrong = ((offer.code.toInt() + 1) % 1_000_000).toString().padStart(6, '0')
            repeat(4) {
                val (enterer, shower) = pipes()
                coroutineScope {
                    val shown = async { show(shower) }
                    runCatching { Channel.enterer(enterer, wrong) }
                    assertNull(shown.await())
                }
            }
            val (enterer, shower) = pipes()
            coroutineScope {
                val shown = async { runCatching { show(shower) }.also { shower.close() } }
                runCatching { Channel.enterer(enterer, wrong) }
                assertTrue(shown.await().exceptionOrNull() is LinkedException.TooManyTries)
            }
        }

    @Test
    fun a_shower_key_that_does_not_match_the_code_stops_the_scanner_before_any_box() =
        runTest {
            val (scanner, shower) = pipes()
            coroutineScope {
                val impostor =
                    async {
                        shower.receive()
                        shower.send(ByteArray(32) { 7 })
                    }
                assertTrue(runCatching { Channel.scanner(scanner, readCode(offer.qr)) }.exceptionOrNull() is LinkedException.Unexpected)
                impostor.await()
            }
        }

    @Test
    fun a_code_reveals_its_key_once() =
        runTest {
            val (scanner, shower) = pipes()
            coroutineScope {
                val shown = async { show(shower) }
                Channel.scanner(scanner, readCode(offer.qr))
                assertNotNull(shown.await())
            }
            val (again, shower2) = pipes()
            coroutineScope {
                val shown = async { runCatching { show(shower2) }.also { shower2.close() } }
                runCatching { Channel.scanner(again, readCode(offer.qr)) }
                assertTrue(shown.await().exceptionOrNull() is LinkedException.Unexpected)
            }
        }

    @Test
    fun a_first_message_without_the_proof_proves_nothing() =
        runTest {
            val (_, shower) = pipes()
            for (first in listOf(
                ByteArray(0),
                byteArrayOf(1) + ByteArray(48),
                byteArrayOf(1) + ByteArray(10),
                byteArrayOf(9) + ByteArray(48),
            )) {
                assertNull(Channel.shower(shower, offer, first))
            }
        }

    @Test
    fun a_typed_code_is_six_digits_with_any_spacing() {
        assertTrue(isPairingCode(normalizePairingCode(" 482 913 ")))
        assertTrue(isPairingCode(normalizePairingCode("482-913")))
        assertFalse(isPairingCode(normalizePairingCode("48291")))
        assertFalse(isPairingCode(normalizePairingCode("4829134")))
        assertTrue(isPairingCode(offer.code))
    }

    @Test
    fun whichever_device_is_in_a_group_adds_the_other() {
        assertEquals(LinkRole.ADD, linkRole("g", null, shower = false))
        assertEquals(LinkRole.ADD, linkRole("g", null, shower = true))
        assertEquals(LinkRole.JOIN, linkRole(null, "g", shower = true))
        assertEquals(LinkRole.JOIN, linkRole(null, "g", shower = false))
    }

    @Test
    fun of_two_devices_in_no_group_the_one_showing_the_code_starts_one() {
        assertEquals(LinkRole.START, linkRole(null, null, shower = true))
        assertEquals(LinkRole.JOIN, linkRole(null, null, shower = false))
    }

    @Test
    fun two_devices_already_in_groups_do_not_link() {
        assertThrows(LinkedException.AlreadyTogether::class.java) { linkRole("g", "g", shower = true) }
        assertThrows(LinkedException.LinkedElsewhere::class.java) { linkRole("g", "h", shower = true) }
    }
}
