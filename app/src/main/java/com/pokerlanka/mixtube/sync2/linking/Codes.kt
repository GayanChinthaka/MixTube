package com.pokerlanka.mixtube.sync2.linking

import com.pokerlanka.mixtube.sync.crypto.SyncBytes
import com.pokerlanka.mixtube.sync.crypto.SyncCrypto
import com.pokerlanka.mixtube.sync2.crypto.agreementPublicKey
import com.pokerlanka.mixtube.sync2.crypto.newPairingCode
import com.pokerlanka.mixtube.sync2.crypto.pairingCommit
import com.pokerlanka.mixtube.sync2.engine.LinkedException
import kotlinx.serialization.SerializationException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

private const val NAME_LIMIT = 64
private const val QR_VERSION = 3

/** Wrong codes typed against one offer before it stops taking any, so a guess at six digits can't go on. */
private const val CODE_TRIES = 5

internal fun key(value: String): ByteArray =
    runCatching { SyncBytes.b64urlDecode(value) }.getOrNull()?.takeIf { it.size == KEY_SIZE } ?: throw LinkedException.Unexpected()

/** A QR code read off another device's screen (spec/protocol.md, QR code). */
class ScannedCode internal constructor(
    val qr: QrCode,
) {
    val lan: List<LanEndpoint> get() = qr.l

    internal val token: ByteArray
        get() = runCatching { SyncBytes.b64urlDecode(qr.t) }.getOrNull()?.takeIf { it.size == 16 } ?: throw LinkedException.Unexpected()

    /** The hash of the shower's key, which the shower reveals on the channel. */
    internal val commitment: ByteArray get() = key(qr.c)
}

/** Reads a QR code of this version; anything else is refused. */
fun readCode(text: String): ScannedCode {
    val qr =
        try {
            pairingJson.decodeFromString(QrCode.serializer(), text.trim())
        } catch (_: SerializationException) {
            throw LinkedException.Unexpected()
        } catch (_: IllegalArgumentException) {
            throw LinkedException.Unexpected()
        }
    if (qr.v != QR_VERSION || qr.l.isEmpty()) throw LinkedException.Unexpected()
    return ScannedCode(qr)
}

/** The QR code and the six-digit [code] this device shows, valid until it stops listening. */
class Offer internal constructor(
    val qr: String,
    val code: String,
    internal val token: ByteArray,
    internal val secret: ByteArray,
    internal val public: ByteArray,
    internal val listening: Listening,
) {
    private val revealed = AtomicBoolean(false)
    private val wrongCodes = AtomicInteger(0)

    /** The shower's key, given out at most once per code (spec/protocol.md, Channel). */
    internal fun reveal(): ByteArray {
        if (!revealed.compareAndSet(false, true)) throw LinkedException.Unexpected()
        return public
    }

    /** Counts a wrong code typed against this offer; past the limit the whole offer stops. */
    internal fun wrongCode() {
        if (wrongCodes.incrementAndGet() >= CODE_TRIES) throw LinkedException.TooManyTries()
    }
}

fun newOffer(
    deviceName: String,
    listening: Listening,
): Offer {
    val token = SyncCrypto.randomBytes(16)
    val secret = SyncCrypto.randomBytes(KEY_SIZE)
    val public = agreementPublicKey(secret)
    val code =
        QrCode(
            v = QR_VERSION,
            t = SyncBytes.b64urlEncode(token),
            c = SyncBytes.b64urlEncode(pairingCommit(public)),
            d = deviceName.take(NAME_LIMIT),
            l = listening.addresses,
        )
    return Offer(canonical(QrCode.serializer(), code), newPairingCode(), token, secret, public, listening)
}
