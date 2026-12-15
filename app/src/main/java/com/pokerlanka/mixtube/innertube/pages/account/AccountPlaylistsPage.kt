package com.pokerlanka.mixtube.innertube.pages.account

import com.pokerlanka.mixtube.innertube.pages.arrayOrNull
import com.pokerlanka.mixtube.innertube.pages.objectOrNull
import com.pokerlanka.mixtube.innertube.pages.renderer.FeedItem
import com.pokerlanka.mixtube.innertube.pages.renderer.FeedItemOwner
import com.pokerlanka.mixtube.innertube.pages.renderer.forEachObject
import com.pokerlanka.mixtube.innertube.pages.renderer.toFeedItem
import com.pokerlanka.mixtube.innertube.pages.stringOrNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

private val IGNORED_PLAYLIST_IDS = setOf("LL", "WL", "HL", "LM", "SE")

/** A playlist entry returned from the signed-in account's `FEplaylist_aggregation` browse feed. */
data class RemoteAccountPlaylist(
    val id: String,
    val title: String,
    val thumbnailUrl: String = "",
    val videoCount: Int? = null,
    val isOwned: Boolean = true,
)

/** One page of the signed-in account's library playlists. */
data class AccountPlaylistsPage(
    val playlists: List<RemoteAccountPlaylist> = emptyList(),
    val continuation: String? = null,
)

internal fun JsonElement.toAccountPlaylistsPage(): AccountPlaylistsPage {
    val playlists = linkedMapOf<String, RemoteAccountPlaylist>()
    var continuation: String? = null

    fun visitNode(node: JsonElement?) {
        val obj = node.objectOrNull()
        if (obj != null) {
            obj.extractContinuationToken()?.let { continuation = it }

            val item = unwrapPlaylistWrapper(obj)
            val rendererKey =
                when {
                    item.containsKey("lockupViewModel") -> "lockupViewModel"
                    item.containsKey("gridPlaylistRenderer") -> "gridPlaylistRenderer"
                    item.containsKey("playlistRenderer") -> "playlistRenderer"
                    else -> null
                }
            if (rendererKey != null) {
                val parsed = item.toFeedItem(FeedItemOwner()) as? FeedItem.PlaylistItem
                val playlist = parsed?.playlist
                val rawId =
                    playlist
                        ?.id
                        ?.removePrefix("VL")
                        ?.trim()
                        .orEmpty()
                if (rawId.isNotBlank() && rawId !in IGNORED_PLAYLIST_IDS && playlist != null) {
                    val rendererObj = item[rendererKey].objectOrNull() ?: item
                    playlists.putIfAbsent(
                        rawId,
                        RemoteAccountPlaylist(
                            id = rawId,
                            title = playlist.name,
                            thumbnailUrl = playlist.thumbnailUrl,
                            videoCount = playlist.videoCount.takeIf { it > 0 },
                            isOwned = rendererObj.isLikelyOwnedPlaylist(rendererKey),
                        ),
                    )
                    return
                }
            }

            for (child in obj.values) {
                visitNode(child)
            }
            return
        }

        val arr = node.arrayOrNull() ?: return
        for (child in arr) {
            visitNode(child)
        }
    }

    val root = objectOrNull() ?: return AccountPlaylistsPage()
    val actions = root["onResponseReceivedActions"].arrayOrNull()
    if (actions != null) {
        actions.forEach { visitNode(it) }
    } else {
        visitNode(root["contents"])
    }

    return AccountPlaylistsPage(
        playlists = playlists.values.toList(),
        continuation = continuation,
    )
}

private fun unwrapPlaylistWrapper(obj: JsonObject): JsonObject =
    obj["richItemRenderer"]
        .objectOrNull()
        ?.get("content")
        .objectOrNull()
        ?: obj

private fun JsonObject.isLikelyOwnedPlaylist(rendererKey: String): Boolean {
    var hasDeleteAction = false
    var hasExternalAuthor = false

    forEachObject { node ->
        if (
            node.containsKey("deletePlaylistServiceEndpoint") ||
            node.containsKey("playlistDeleteEndpoint") ||
            node.containsKey("playlistEditEndpoint")
        ) {
            hasDeleteAction = true
        }
        val browseId = node["browseEndpoint"].objectOrNull()?.get("browseId").stringOrNull()
        if (browseId != null && browseId.startsWith("UC")) {
            hasExternalAuthor = true
        }
    }

    if (hasDeleteAction) return true
    if (hasExternalAuthor) return false

    if (rendererKey == "gridPlaylistRenderer" || rendererKey == "playlistRenderer") {
        val hasByline =
            containsKey("shortBylineText") ||
                containsKey("longBylineText") ||
                containsKey("ownerText")
        if (hasByline) return false
    }

    return true
}

internal fun JsonObject.extractContinuationToken(): String? {
    val command =
        this["continuationItemRenderer"].objectOrNull()?.get("continuationEndpoint")
            ?: this["continuationItemViewModel"]
                .objectOrNull()
                ?.get("continuationCommand")
                .objectOrNull()
                ?.get("innertubeCommand")
    return command
        .objectOrNull()
        ?.get("continuationCommand")
        .objectOrNull()
        ?.get("token")
        .stringOrNull()
        ?.takeIf(String::isNotBlank)
}
