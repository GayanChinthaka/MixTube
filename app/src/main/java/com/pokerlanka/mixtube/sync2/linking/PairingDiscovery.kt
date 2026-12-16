package com.pokerlanka.mixtube.sync2.linking

import android.content.Context
import com.pokerlanka.mixtube.sync.crypto.SyncBytes
import com.pokerlanka.mixtube.sync.crypto.SyncCrypto
import com.pokerlanka.mixtube.sync2.lan.LanDiscovery
import com.pokerlanka.mixtube.sync2.lan.PAIRING_SERVICE
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/** How long to look for a device showing a code before saying none is on this network. */
private const val FIND_MS = 6_000L

/** After the first device answers, how long others that answer about as fast are still taken. */
private const val SETTLE_MS = 750L

/** Advertises [listening] while this device shows a code, so a device that types the code finds it. Stop it when done. */
fun advertisePairing(
    context: Context,
    listening: Listening,
): LanDiscovery =
    LanDiscovery(context, PAIRING_SERVICE).apply {
        advertise("mixtube-${SyncBytes.toHex(SyncCrypto.randomBytes(4))}", listening.port, tag = null)
    }

/** The devices on this network that show a pairing code now. */
suspend fun findShowers(context: Context): List<LanEndpoint> {
    val found = Channel<LanEndpoint>(Channel.UNLIMITED)
    val discovery = LanDiscovery(context, PAIRING_SERVICE)
    try {
        discovery.discover(own = emptySet()) { host, port, _ -> found.trySend(LanEndpoint(host, port)) }
        val first = withTimeoutOrNull(FIND_MS) { found.receive() } ?: return emptyList()
        delay(SETTLE_MS)
        return (listOf(first) + generateSequence { found.tryReceive().getOrNull() }).distinct()
    } finally {
        discovery.stop()
    }
}
