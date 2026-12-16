package com.pokerlanka.mixtube.sync2

import com.pokerlanka.mixtube.sync.crypto.SyncBytes
import com.pokerlanka.mixtube.sync2.crypto.CodeExchange
import com.pokerlanka.mixtube.sync2.crypto.ProtocolException
import com.pokerlanka.mixtube.sync2.crypto.WrongCodeException
import com.pokerlanka.mixtube.sync2.crypto.encodePayload
import com.pokerlanka.mixtube.sync2.crypto.pairingAad
import com.pokerlanka.mixtube.sync2.crypto.pairingCommit
import com.pokerlanka.mixtube.sync2.crypto.seal
import com.pokerlanka.mixtube.sync2.engine.LinkedException
import com.pokerlanka.mixtube.sync2.linking.Channel
import com.pokerlanka.mixtube.sync2.linking.LanEndpoint
import com.pokerlanka.mixtube.sync2.linking.Pipe
import com.pokerlanka.mixtube.sync2.linking.QrCode
import com.pokerlanka.mixtube.sync2.linking.canonical
import com.pokerlanka.mixtube.sync2.linking.listenOn
import com.pokerlanka.mixtube.sync2.linking.newOffer
import com.pokerlanka.mixtube.sync2.linking.readCode
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

/** What pairing reads from another device: its QR code, its code exchange, and its sealed messages (spec/protocol.md, Pairing). */
class PairingFuzzTest {
    private fun Random.base64OrText(): String = if (nextBoolean()) SyncBytes.b64urlEncode(bytes(40)) else text()

    private fun Random.code(): QrCode =
        QrCode(
            v = if (nextBoolean()) 3 else nextInt(),
            t = base64OrText(),
            c = base64OrText(),
            d = text(),
            l = List(nextInt(3)) { LanEndpoint(text(), nextInt()) },
        )

    @Test
    fun arbitrary_text_is_read_cleanly() = forAll(generate = { text(64) }) { refusedCleanly<LinkedException.Unexpected> { readCode(it) } }

    @Test
    fun a_code_read_is_the_code_written() =
        forAll(generate = { code() }) { qr ->
            val code = runCatching { readCode(canonical(QrCode.serializer(), qr)) }.getOrNull() ?: return@forAll
            assertEquals(qr, code.qr)
            val token = runCatching { code.token }.getOrNull()
            assertArrayEquals(runCatching { SyncBytes.b64urlDecode(qr.t) }.getOrNull()?.takeIf { it.size == 16 }, token)
            val commitment = runCatching { code.commitment }.getOrNull()
            assertArrayEquals(runCatching { SyncBytes.b64urlDecode(qr.c) }.getOrNull()?.takeIf { it.size == 32 }, commitment)
        }

    @Test
    fun a_changed_code_is_read_cleanly() {
        val listening = runBlocking { listenOn(listOf("127.0.0.1")) }
        val valid = newOffer("Desk", listening).qr.toByteArray()
        listening.stop()
        forAll(generate = { mutation(valid).decodeToString() }) { text ->
            refusedCleanly<LinkedException.Unexpected> {
                val code = readCode(text)
                refusedCleanly<LinkedException.Unexpected> { code.token }
                refusedCleanly<LinkedException.Unexpected> { code.commitment }
            }
        }
    }

    @Test
    fun a_code_reads_back() {
        val listening = runBlocking { listenOn(listOf("127.0.0.1")) }
        val offer = newOffer("Desk", listening)
        listening.stop()
        val code = readCode(offer.qr)
        assertArrayEquals(offer.token, code.token)
        assertArrayEquals(pairingCommit(offer.public), code.commitment)
        assertEquals(listening.addresses, code.lan)
    }

    @Test
    fun any_round_of_a_code_exchange_from_the_other_device_is_refused_cleanly() {
        val valid = CodeExchange("123456", shower = false).round1()
        forAll(cases = 20, generate = { if (nextBoolean()) mutation(valid) else text(200).toByteArray() }) { bytes ->
            refusedCleanly<WrongCodeException> {
                val exchange = CodeExchange("123456", shower = true)
                exchange.round1()
                exchange.takeRound1(bytes)
            }
        }
    }

    private class OnePipe(
        private val bytes: ByteArray,
    ) : Pipe {
        override suspend fun send(bytes: ByteArray) = Unit

        override suspend fun receive() = bytes
    }

    private val token = ByteArray(16) { 4 }
    private val key = ByteArray(32) { 5 }

    private suspend fun receive(bytes: ByteArray) = Channel(OnePipe(bytes), token, key, key).receive()

    @Test
    fun any_change_to_a_pairing_message_is_refused() =
        runTest {
            val valid = seal(key, pairingAad(token, 0), encodePayload("""{"type":"done"}""".toByteArray()))
            forAll(generate = { mutation(valid) }) { refused<ProtocolException> { receive(it) } }
        }

    @Test
    fun arbitrary_messages_from_the_other_device_are_refused_cleanly() =
        runTest {
            val fields = listOf("type", "sig", "kem", "meta", "p", "entry", "group", "head", "seq", "link", "entries", "wrap")
            val types = listOf("hello", "join", "entry", "accept", "welcome", "done")
            forAll(generate = { shaped(fields, types) }) { content ->
                val sealed = seal(key, pairingAad(token, 0), encodePayload(content.toByteArray()))
                refusedCleanly<LinkedException.Unexpected> { receive(sealed) }
            }
        }
}
