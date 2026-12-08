package com.pokerlanka.mixtube.innertube.pages.account

import com.pokerlanka.mixtube.innertube.pages.objectOrNull
import com.pokerlanka.mixtube.innertube.pages.stringOrNull
import kotlinx.serialization.json.JsonElement
import java.net.URLEncoder
import kotlin.random.Random

private const val CPN_ALPHABET = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-_"
private const val CPN_LENGTH = 16

/** The `videostatsPlaybackUrl` a player response carries, the url that files a watch in history. */
internal fun JsonElement.videostatsPlaybackUrl(): String? =
    objectOrNull()
        ?.get("playbackTracking")
        .objectOrNull()
        ?.get("videostatsPlaybackUrl")
        .objectOrNull()
        ?.get("baseUrl")
        .stringOrNull()
        ?.takeIf { it.startsWith("https://") }

/** A client playback nonce: 16 characters of the web player's own alphabet. */
internal fun newClientPlaybackNonce(random: Random = Random.Default): String =
    buildString(CPN_LENGTH) { repeat(CPN_LENGTH) { append(CPN_ALPHABET[random.nextInt(CPN_ALPHABET.length)]) } }

/** [baseUrl] with the parameters the web player adds when it reports a playback start. */
internal fun playbackPingUrl(
    baseUrl: String,
    cpn: String,
    clientVersion: String,
): String {
    val extra =
        listOf("ver" to "2", "cpn" to cpn, "c" to "WEB", "cver" to clientVersion)
            .joinToString("&") { (name, value) -> "$name=${URLEncoder.encode(value, Charsets.UTF_8.name())}" }
    val separator = if ('?' in baseUrl) "&" else "?"
    return baseUrl + separator + extra
}
