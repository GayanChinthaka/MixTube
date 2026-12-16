package com.pokerlanka.mixtube.sync2.linking

import com.pokerlanka.mixtube.sync.qr.LocalNetworkAddress
import com.pokerlanka.mixtube.sync.transport.SyncConnection
import com.pokerlanka.mixtube.sync.transport.WsClient
import com.pokerlanka.mixtube.sync.transport.WsServer
import com.pokerlanka.mixtube.sync2.crypto.pairingProof
import com.pokerlanka.mixtube.sync2.data.LanAddressRow
import com.pokerlanka.mixtube.sync2.data.LinkedDatabase
import com.pokerlanka.mixtube.sync2.engine.LinkedException
import com.pokerlanka.mixtube.sync2.lan.MAX_LAN_FRAME
import com.pokerlanka.mixtube.utils.LanAddress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import okhttp3.OkHttpClient
import java.security.MessageDigest

private const val PAIR_PATH = "/flow-sync/3/pair"
private const val CONNECT_TIMEOUT_MS = 3_000L
private const val CLOSE_WAIT_MS = 5_000L

/** How long a code stays up, and how long the other device has to answer each pairing message. */
internal const val PAIRING_MS = 180_000L

/** How long a connection has to prove it holds the code before it is dropped. */
private const val HANDSHAKE_MS = 15_000L

/** Connections waited on at once, and as many more left unserved until one ends; any further ones are closed. */
private const val WAITING_CONNECTIONS = 8
private const val PROOF_SIZE = 16

/** Addresses a code lists, best first. */
private const val LAN_ADDRESSES = 3
internal const val KEY_SIZE = 32

/** One entry of a code's `l`: where the device showing it listens. */
@Serializable
data class LanEndpoint(
    val a: String,
    val p: Int,
)

/** How pairing messages travel (spec/protocol.md, Channel): the scanner's first message goes first, in the clear. */
internal interface Pipe {
    suspend fun send(bytes: ByteArray)

    suspend fun receive(): ByteArray
}

/** The scanner's key from its QR proof, or null when it doesn't prove it read the code. */
internal fun scannerKey(
    proof: ByteArray,
    token: ByteArray,
): ByteArray? {
    if (proof.size != KEY_SIZE + PROOF_SIZE) return null
    val key = proof.copyOfRange(0, KEY_SIZE)
    return key.takeIf { MessageDigest.isEqual(proof.copyOfRange(KEY_SIZE, proof.size), pairingProof(token, it)) }
}

/** A WebSocket to the other device on the same network, at [host]: one frame per message. */
internal class LanPipe(
    private val connection: SyncConnection,
    val host: String?,
) : Pipe {
    override suspend fun send(bytes: ByteArray) = connection.send(bytes)

    override suspend fun receive(): ByteArray =
        try {
            // A closed connection: the other device gave up, often on an error of its own.
            withTimeout(PAIRING_MS) { connection.receive() } ?: throw LinkedException.Stopped()
        } catch (_: TimeoutCancellationException) {
            throw LinkedException.TimedOut()
        }

    fun close() = connection.close()

    /** Waits for the other side to close, so a last message isn't lost when this side stops serving. */
    suspend fun awaitClosed() {
        withTimeoutOrNull(CLOSE_WAIT_MS) { while (connection.receive() != null) Unit }
    }
}

/** Where this device listens while it shows a code. */
class Listening internal constructor(
    private val server: WsServer,
    private val connections: ReceiveChannel<SyncConnection>,
    val addresses: List<LanEndpoint>,
) {
    val port: Int get() = addresses.first().p

    /**
     * Waits on connections at once, each with a few seconds to prove it holds the code through [authenticate], so a
     * silent or wrong one can't hold up the real device. The first to prove it wins and every other is dropped. An
     * [authenticate] that throws [LinkedException.TooManyTries] ends the wait.
     */
    internal suspend fun <T> accept(authenticate: suspend (LanPipe) -> T?): Pair<LanPipe, T> =
        try {
            withTimeout(PAIRING_MS) {
                coroutineScope {
                    val winner = CompletableDeferred<Pair<LanPipe, T>>()
                    val waiting = Semaphore(WAITING_CONNECTIONS)
                    val serving =
                        launch {
                            for (connection in connections) {
                                waiting.acquire()
                                launch {
                                    val pipe = LanPipe(connection, connection.remoteHost?.let(LocalNetworkAddress::urlHost))
                                    var won = false
                                    try {
                                        val proven = withTimeoutOrNull(HANDSHAKE_MS) { attempt(pipe, authenticate) }
                                        won = proven != null && winner.complete(pipe to proven)
                                    } catch (e: LinkedException.TooManyTries) {
                                        winner.completeExceptionally(e)
                                    } finally {
                                        if (!won) pipe.close()
                                        waiting.release()
                                    }
                                }
                            }
                        }
                    val won = winner.await()
                    serving.cancel()
                    won
                }
            }
        } catch (_: TimeoutCancellationException) {
            throw LinkedException.TimedOut()
        } finally {
            connections.cancel()
        }

    fun stop() = server.stop()
}

/** One connection's try at the code: a failure of its own only drops it. */
private suspend fun <T> attempt(
    pipe: LanPipe,
    authenticate: suspend (LanPipe) -> T?,
): T? =
    try {
        authenticate(pipe)
    } catch (e: CancellationException) {
        throw e
    } catch (e: LinkedException.TooManyTries) {
        throw e
    } catch (_: Exception) {
        null
    }

/** Listens on every interface and lists the local addresses another device may reach; null without any. */
suspend fun listen(): Listening? {
    val addresses =
        LanAddress
            .candidates()
            .map { it.ip }
            .filter(LocalNetworkAddress::isLocal)
            .take(LAN_ADDRESSES)
    return if (addresses.isEmpty()) null else listenOn(addresses)
}

/** Listens on every interface and lists [addresses] as where to reach this device. */
internal suspend fun listenOn(addresses: List<String>): Listening {
    val connections = Channel<SyncConnection>(WAITING_CONNECTIONS, onUndeliveredElement = { it.close() })
    val server =
        WsServer(PAIR_PATH, MAX_LAN_FRAME) { connection ->
            if (connections.trySend(connection).isFailure) connection.close()
        }
    val port = server.start()
    return Listening(server, connections, addresses.map { LanEndpoint(it, port) })
}

/** Dials [addresses] in order, each for a few seconds. */
internal suspend fun dial(addresses: List<LanEndpoint>): LanPipe? {
    val client = WsClient(OkHttpClient(), MAX_LAN_FRAME)
    for (address in addresses.filter { LocalNetworkAddress.isLocal(it.a) }) {
        val host = LocalNetworkAddress.urlHost(address.a)
        withTimeoutOrNull(CONNECT_TIMEOUT_MS) { runCatching { client.connect("ws://$host:${address.p}$PAIR_PATH") }.getOrNull() }
            ?.let { return LanPipe(it, host) }
    }
    return null
}

/** Remembers [did] at this pipe's host and the LAN port [p] it named, so the two meet without mDNS (spec/protocol.md, Messages). */
internal suspend fun LanPipe.remember(
    db: LinkedDatabase,
    did: String,
    p: Int?,
) {
    if (host != null && p != null) db.lan().save(LanAddressRow(did, host, p))
}
