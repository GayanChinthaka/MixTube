package com.pokerlanka.mixtube.sync2.crypto

import com.pokerlanka.mixtube.sync.crypto.SyncBytes
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.bouncycastle.crypto.CryptoException
import org.bouncycastle.crypto.agreement.jpake.JPAKEParticipant
import org.bouncycastle.crypto.agreement.jpake.JPAKEPrimeOrderGroups
import org.bouncycastle.crypto.agreement.jpake.JPAKERound1Payload
import org.bouncycastle.crypto.agreement.jpake.JPAKERound2Payload
import org.bouncycastle.crypto.agreement.jpake.JPAKERound3Payload
import org.bouncycastle.crypto.digests.SHA256Digest
import java.math.BigInteger
import java.security.SecureRandom

const val PAIRING_CODE_DIGITS = 6
private const val CODE_BOUND = 1_000_000

private const val SHOWER_ID = "shower"
private const val ENTERER_ID = "enterer"
private const val TOKEN_SIZE = 16

private val random = SecureRandom()
private val json = Json { explicitNulls = false }

/** A fresh code for the user to read off this device and type on the other one. */
fun newPairingCode(): String = random.nextInt(CODE_BOUND).toString().padStart(PAIRING_CODE_DIGITS, '0')

/** Whether [code] could be a pairing code, once spaces are taken out. */
fun isPairingCode(code: String): Boolean = code.length == PAIRING_CODE_DIGITS && code.all { it in '0'..'9' }

/** A typed code without the spaces and dashes people add while reading it out. */
fun normalizePairingCode(typed: String): String = typed.filter { it.isDigit() }

/** The code was not the one the other device shows, or someone tried to guess it. */
class WrongCodeException : Exception("The pairing code doesn't match")

@Serializable
private class Round1(
    val i: String,
    val g1: String,
    val g2: String,
    val p1: List<String>,
    val p2: List<String>,
)

@Serializable
private class Round2(
    val i: String,
    val a: String,
    val p: List<String>,
)

@Serializable
private class Round3(
    val i: String,
    val m: String,
)

private fun BigInteger.b64(): String = SyncBytes.b64urlEncode(toByteArray())

private fun String.big(): BigInteger = runCatching { BigInteger(SyncBytes.b64urlDecode(this)) }.getOrNull() ?: throw WrongCodeException()

private inline fun <reified T> decode(bytes: ByteArray): T =
    try {
        json.decodeFromString<T>(bytes.decodeToString())
    } catch (_: SerializationException) {
        throw WrongCodeException()
    } catch (_: IllegalArgumentException) {
        throw WrongCodeException()
    }

/**
 * One side of proving that both devices hold the same short code without sending it (J-PAKE, RFC 8236): a guess
 * that is wrong learns nothing and fails in round 3. Each side sends rounds 1, 2 and 3 in turn and takes the
 * other's; [keys] then seals the pairing channel.
 */
class CodeExchange(
    code: String,
    shower: Boolean,
) {
    private val participant =
        JPAKEParticipant(
            if (shower) SHOWER_ID else ENTERER_ID,
            code.toCharArray(),
            JPAKEPrimeOrderGroups.NIST_2048,
            SHA256Digest(),
            random,
        )
    private var material: BigInteger? = null

    fun round1(): ByteArray {
        val payload = participant.createRound1PayloadToSend()
        val round =
            Round1(
                payload.participantId,
                payload.gx1.b64(),
                payload.gx2.b64(),
                payload.knowledgeProofForX1.map { it.b64() },
                payload.knowledgeProofForX2.map { it.b64() },
            )
        return json.encodeToString(Round1.serializer(), round).toByteArray()
    }

    fun takeRound1(bytes: ByteArray) {
        val round = decode<Round1>(bytes)
        checked {
            participant.validateRound1PayloadReceived(
                JPAKERound1Payload(
                    round.i,
                    round.g1.big(),
                    round.g2.big(),
                    round.p1.map { it.big() }.toTypedArray(),
                    round.p2.map { it.big() }.toTypedArray(),
                ),
            )
        }
    }

    fun round2(): ByteArray {
        val payload = participant.createRound2PayloadToSend()
        val round = Round2(payload.participantId, payload.a.b64(), payload.knowledgeProofForX2s.map { it.b64() })
        return json.encodeToString(Round2.serializer(), round).toByteArray()
    }

    fun takeRound2(bytes: ByteArray) {
        val round = decode<Round2>(bytes)
        checked {
            participant.validateRound2PayloadReceived(
                JPAKERound2Payload(round.i, round.a.big(), round.p.map { it.big() }.toTypedArray()),
            )
        }
        material = participant.calculateKeyingMaterial()
    }

    fun round3(): ByteArray {
        val payload = participant.createRound3PayloadToSend(checkNotNull(material))
        return json.encodeToString(Round3.serializer(), Round3(payload.participantId, payload.macTag.b64())).toByteArray()
    }

    fun takeRound3(bytes: ByteArray) {
        val round = decode<Round3>(bytes)
        checked { participant.validateRound3PayloadReceived(JPAKERound3Payload(round.i, round.m.big()), checkNotNull(material)) }
    }

    /** The channel's token and keys, once round 3 from the other side checked out. */
    fun keys(): Pair<ByteArray, PairingKeys> {
        check(participant.state == JPAKEParticipant.STATE_ROUND_3_VALIDATED)
        val secret = checkNotNull(material).toByteArray()
        val token = derive(secret, ByteArray(0), "pair code token", ByteArray(0), TOKEN_SIZE)
        val keys = PairingKeys(derive(secret, token, "pair a2b", ByteArray(0), 32), derive(secret, token, "pair b2a", ByteArray(0), 32))
        secret.fill(0)
        return token to keys
    }

    private inline fun checked(validate: () -> Unit) {
        try {
            validate()
        } catch (_: CryptoException) {
            throw WrongCodeException()
        } catch (_: IllegalArgumentException) {
            throw WrongCodeException()
        } catch (_: IllegalStateException) {
            throw WrongCodeException()
        }
    }
}
