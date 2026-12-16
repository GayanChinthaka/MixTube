package com.pokerlanka.mixtube.sync2.linking

import com.pokerlanka.mixtube.sync.crypto.SyncBytes
import com.pokerlanka.mixtube.sync.crypto.SyncCrypto
import com.pokerlanka.mixtube.sync2.crypto.CodeExchange
import com.pokerlanka.mixtube.sync2.crypto.MemberSecrets
import com.pokerlanka.mixtube.sync2.crypto.ProtocolError
import com.pokerlanka.mixtube.sync2.crypto.WrongCodeException
import com.pokerlanka.mixtube.sync2.crypto.agreementPublicKey
import com.pokerlanka.mixtube.sync2.crypto.decodePayload
import com.pokerlanka.mixtube.sync2.crypto.encodePayload
import com.pokerlanka.mixtube.sync2.crypto.memberId
import com.pokerlanka.mixtube.sync2.crypto.open
import com.pokerlanka.mixtube.sync2.crypto.pairingAad
import com.pokerlanka.mixtube.sync2.crypto.pairingCommit
import com.pokerlanka.mixtube.sync2.crypto.pairingKeys
import com.pokerlanka.mixtube.sync2.crypto.pairingProof
import com.pokerlanka.mixtube.sync2.crypto.reject
import com.pokerlanka.mixtube.sync2.crypto.seal
import com.pokerlanka.mixtube.sync2.crypto.sign
import com.pokerlanka.mixtube.sync2.crypto.wrapEpochKey
import com.pokerlanka.mixtube.sync2.data.GroupRecord
import com.pokerlanka.mixtube.sync2.data.LinkedDatabase
import com.pokerlanka.mixtube.sync2.data.addEntries
import com.pokerlanka.mixtube.sync2.engine.LinkedException
import com.pokerlanka.mixtube.sync2.engine.Session
import com.pokerlanka.mixtube.sync2.roster.Draft
import com.pokerlanka.mixtube.sync2.roster.Op
import com.pokerlanka.mixtube.sync2.roster.Subject
import com.pokerlanka.mixtube.sync2.roster.applyEntry
import com.pokerlanka.mixtube.sync2.roster.buildEntry
import com.pokerlanka.mixtube.sync2.roster.memberSubject
import com.pokerlanka.mixtube.sync2.roster.replayRoster
import com.pokerlanka.mixtube.sync2.roster.sealDeviceMeta
import com.pokerlanka.mixtube.sync2.roster.signingBytes
import com.pokerlanka.mixtube.sync2.store.Appended
import com.pokerlanka.mixtube.sync2.store.LocalStore
import com.pokerlanka.mixtube.sync2.store.kcName
import kotlinx.serialization.SerializationException
import java.security.MessageDigest

/** A group links this many devices at most: this one and one other. */
const val MAX_LINKED_DEVICES = 2

/** The first byte of the first message: how the device that dialled read the code. */
private const val BY_QR: Byte = 1
private const val BY_CODE: Byte = 2

/** Sealed pairing messages over a pipe, numbered from 0 in each direction. */
internal class Channel(
    val pipe: Pipe,
    private val token: ByteArray,
    private val sealKey: ByteArray,
    private val openKey: ByteArray,
) {
    private var sent = 0L
    private var received = 0L

    suspend fun send(message: Message) {
        val content = canonical(Message.serializer(), message)
        pipe.send(seal(sealKey, pairingAad(token, sent), encodePayload(content.toByteArray())))
        sent++
    }

    suspend fun receive(): Message {
        val content = decodePayload(open(openKey, pairingAad(token, received), pipe.receive()))
        received++
        return try {
            pairingJson.decodeFromString(Message.serializer(), content.toString(Charsets.UTF_8))
        } catch (_: SerializationException) {
            throw LinkedException.Unexpected()
        }
    }

    /** Tells the other side which group this device is in, if any, and returns the other side's. */
    suspend fun greet(group: String?): String? {
        send(Message.Hello(group))
        return (receive() as? Message.Hello ?: throw LinkedException.Unexpected()).group
    }

    companion object {
        /** The side that read the QR code: sends its key first, and takes the shower's only if the code committed to it. */
        suspend fun scanner(
            pipe: Pipe,
            code: ScannedCode,
        ): Channel {
            val secret = SyncCrypto.randomBytes(KEY_SIZE)
            val public = agreementPublicKey(secret)
            val (token, commitment) = code.token to code.commitment
            pipe.send(byteArrayOf(BY_QR) + public + pairingProof(token, public))
            val shower = pipe.receive()
            if (shower.size != KEY_SIZE || !MessageDigest.isEqual(pairingCommit(shower), commitment)) throw LinkedException.Unexpected()
            val keys = pairingKeys(secret, shower, token, shower, public)
            return Channel(pipe, token, keys.scannerKey, keys.showerKey)
        }

        /** The side that typed the code: proves it holds the same code as the shower without sending it. */
        suspend fun enterer(
            pipe: Pipe,
            code: String,
        ): Channel {
            val exchange = CodeExchange(code, shower = false)
            pipe.send(byteArrayOf(BY_CODE) + exchange.round1())
            exchange.takeRound1(pipe.receive())
            pipe.send(exchange.round2())
            exchange.takeRound2(pipe.receive())
            pipe.send(exchange.round3())
            // The shower hangs up on a code that isn't its own.
            val confirmation =
                try {
                    pipe.receive()
                } catch (_: LinkedException.Stopped) {
                    throw WrongCodeException()
                }
            exchange.takeRound3(confirmation)
            val (token, keys) = exchange.keys()
            return Channel(pipe, token, keys.scannerKey, keys.showerKey)
        }

        /**
         * The side that shows [offer], on a connection's [first] message: the QR proof and the key it reveals, or the
         * code exchange. Null when the connection doesn't hold the code; a wrong typed code counts against [offer].
         */
        suspend fun shower(
            pipe: Pipe,
            offer: Offer,
            first: ByteArray,
        ): Channel? {
            if (first.isEmpty()) return null
            val rest = first.copyOfRange(1, first.size)
            return when (first[0]) {
                BY_QR -> {
                    val scanner = scannerKey(rest, offer.token) ?: return null
                    pipe.send(offer.reveal())
                    val keys = pairingKeys(offer.secret, scanner, offer.token, offer.public, scanner)
                    Channel(pipe, offer.token, keys.showerKey, keys.scannerKey)
                }

                BY_CODE -> {
                    try {
                        showCode(pipe, offer.code, rest)
                    } catch (_: WrongCodeException) {
                        offer.wrongCode()
                        null
                    }
                }

                else -> {
                    null
                }
            }
        }

        // Each side makes its own round before it takes the other's, as the exchange requires.
        private suspend fun showCode(
            pipe: Pipe,
            code: String,
            round1: ByteArray,
        ): Channel {
            val exchange = CodeExchange(code, shower = true)
            val own1 = exchange.round1()
            exchange.takeRound1(round1)
            pipe.send(own1)
            val own2 = exchange.round2()
            exchange.takeRound2(pipe.receive())
            pipe.send(own2)
            val own3 = exchange.round3()
            exchange.takeRound3(pipe.receive())
            pipe.send(own3)
            val (token, keys) = exchange.keys()
            return Channel(pipe, token, keys.showerKey, keys.scannerKey)
        }
    }
}

internal fun metaJson(meta: DeviceMeta): ByteArray = canonical(DeviceMeta.serializer(), meta).toByteArray()

/** What this device does once both devices said which group they are in. */
internal enum class LinkRole {
    /** Add the other device to this device's group. */
    ADD,

    /** Join the other device's group. */
    JOIN,

    /** Start a group here, then add the other device to it. */
    START,
}

/**
 * Whichever device is in a group adds the other to it; of two devices in no group, the one that showed the code
 * ([shower]) starts one. Two devices already in groups don't link.
 */
internal fun linkRole(
    mine: String?,
    theirs: String?,
    shower: Boolean,
): LinkRole =
    when {
        mine != null && theirs != null -> throw if (mine == theirs) LinkedException.AlreadyTogether() else LinkedException.LinkedElsewhere()
        mine != null -> LinkRole.ADD
        theirs != null || !shower -> LinkRole.JOIN
        else -> LinkRole.START
    }

/** Waits for a device to scan [offer]'s QR code or type its code, and opens the channel with the first that does. */
internal suspend fun awaitShown(offer: Offer): Channel =
    offer.listening.accept { pipe -> Channel.shower(pipe, offer, pipe.receive()) }.second

/** Reaches the device whose QR code was scanned. */
internal suspend fun reachScanned(code: ScannedCode): Channel {
    val pipe = dial(code.lan) ?: throw LinkedException.LanUnreachable()
    return try {
        Channel.scanner(pipe, code)
    } catch (e: Exception) {
        pipe.close()
        throw e
    }
}

/** Reaches the device among [showers] that shows [code]: a wrong code there only moves on to the next one. */
internal suspend fun reachTyped(
    showers: List<LanEndpoint>,
    code: String,
): Channel {
    if (showers.isEmpty()) throw LinkedException.LanUnreachable()
    var reached = false
    for (shower in showers) {
        val pipe = dial(listOf(shower)) ?: continue
        reached = true
        try {
            return Channel.enterer(pipe, code)
        } catch (_: WrongCodeException) {
            pipe.close()
        } catch (e: Exception) {
            pipe.close()
            throw e
        }
    }
    throw if (reached) LinkedException.WrongCode() else LinkedException.LanUnreachable()
}

/**
 * The member's side: adds the device on the other end of [channel] to this device's group, whose Default joins [link].
 * [port]: where this device's LAN service listens, which the welcome names. Returns the new device's id.
 */
internal suspend fun addDevice(
    session: Session,
    channel: Channel,
    device: MemberSecrets,
    link: String,
    port: Int?,
): String {
    if (session.state.members.size >= MAX_LINKED_DEVICES) throw LinkedException.GroupFull()
    val join = channel.receive() as? Message.Join ?: throw LinkedException.Unexpected()
    val sigPublic = key(join.sig)
    val kemPublic = key(join.kem)
    val did = memberId(sigPublic, kemPublic)
    val didHex = SyncBytes.toHex(did)
    val state = session.state
    val sealedMeta = sealDeviceMeta(session.currentKey(), session.group, state.epoch, state.seq + 1, did, metaJson(join.meta))
    val draft =
        Draft(
            Op.ADD,
            SyncBytes.toHex(device.did),
            add = listOf(memberSubject(sigPublic, kemPublic)),
            meta =
                mapOf(didHex to SyncBytes.b64urlEncode(sealedMeta)),
        )
    val unsigned = buildEntry(session.group, state, draft, listOf(device))
    channel.send(Message.EntryMessage(unsigned))

    val accept = channel.receive() as? Message.Accept ?: throw LinkedException.Unexpected()
    val entry = unsigned.copy(sigs = unsigned.sigs + (didHex to accept.sig))
    val after = applyEntry(state, entry)
    val wrap = wrapEpochKey(kemPublic, session.group, state.epoch, did, session.currentKey())
    if (session.store.appendRoster(state.head, entry, mapOf(didHex to SyncBytes.b64urlEncode(wrap)), null) != Appended.Done) {
        reject(ProtocolError.ROSTER_CHAIN)
    }
    val record = session.record
    channel.send(
        Message.Welcome(record.groupId, after.head, after.seq, link, session.store.rosterAfter(-1), SyncBytes.b64urlEncode(wrap), port),
    )
    if (channel.receive() != Message.Done) throw LinkedException.Unexpected()
    (channel.pipe as? LanPipe)?.remember(session.db, didHex, join.p)
    return didHex
}

/**
 * The new device's side: asks the member on the other end of [channel] to add it, and saves the group once the
 * roster the welcome carries verifies up to the head the member named. [profile] joins the welcome's link.
 */
internal suspend fun joinGroup(
    db: LinkedDatabase,
    local: LocalStore,
    channel: Channel,
    device: MemberSecrets,
    meta: DeviceMeta,
    profile: String,
    port: Int?,
): String {
    channel.send(Message.Join(SyncBytes.b64urlEncode(device.sigPublic), SyncBytes.b64urlEncode(device.kemPublic), meta, port))
    val entry = (channel.receive() as? Message.EntryMessage)?.entry ?: throw LinkedException.Unexpected()
    val me = memberSubject(device.sigPublic, device.kemPublic)
    if (entry.op != Op.ADD || entry.add != listOf(me)) throw LinkedException.Unexpected()
    channel.send(Message.Accept(SyncBytes.b64urlEncode(sign(device.sigSeed, signingBytes(entry)))))

    val welcome = channel.receive() as? Message.Welcome ?: throw LinkedException.Unexpected()
    if (welcome.group != entry.group) throw LinkedException.Unexpected()
    save(db, local, welcome, me, profile)
    (channel.pipe as? LanPipe)?.remember(db, entry.signer, welcome.p)
    channel.send(Message.Done)
    (channel.pipe as? LanPipe)?.awaitClosed()
    return welcome.group
}

private suspend fun save(
    db: LinkedDatabase,
    local: LocalStore,
    welcome: Message.Welcome,
    me: Subject,
    profile: String,
) {
    val roster = welcome.entries
    val end = roster.indexOfFirst { it.seq == welcome.seq }
    if (end < 0 || replayRoster(roster.take(end + 1)).head != welcome.head || me.did !in replayRoster(roster).members) {
        reject(ProtocolError.ROSTER_CHAIN)
    }
    local.addEntries(roster)
    val state = replayRoster(roster)
    local.putKey(state.epoch, kcName(SyncBytes.b64urlDecode(state.kc)), me.did, SyncBytes.b64urlDecode(welcome.wrap))
    db.groups().addEntries(roster)
    db.profiles().saveGroup(GroupRecord(welcome.group, welcome.link), profile)
}
