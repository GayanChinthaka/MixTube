package com.pokerlanka.mixtube.innertube.pages.account

import com.pokerlanka.mixtube.data.model.Video
import com.pokerlanka.mixtube.innertube.pages.arrayOrNull
import com.pokerlanka.mixtube.innertube.pages.objectOrNull
import com.pokerlanka.mixtube.innertube.pages.renderer.FeedItem
import com.pokerlanka.mixtube.innertube.pages.renderer.FeedItemOwner
import com.pokerlanka.mixtube.innertube.pages.renderer.findRenderers
import com.pokerlanka.mixtube.innertube.pages.renderer.toFeedItem
import com.pokerlanka.mixtube.innertube.pages.renderer.toFeedShelf
import com.pokerlanka.mixtube.innertube.pages.stringOrNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** One page of the signed-in YouTube home feed (`FEwhat_to_watch`). */
data class WebHomeFeedPage(
    val videos: List<Video>,
    val shorts: List<Video>,
    val continuation: String?,
)

/**
 * Reads a home feed page. The first page is a `richGridRenderer`; a continuation returns the same
 * entries flat under `appendContinuationItemsAction`. Grid items go to [WebHomeFeedPage.videos],
 * reels from the grid and from its shelves to [WebHomeFeedPage.shorts]. Ads, playlists, mixes and
 * nudges have no parser of their own here and are skipped, so a signed-out response, which holds
 * only a sign-in nudge, reads as empty.
 */
internal fun JsonElement.toWebHomeFeedPage(): WebHomeFeedPage {
    val videos = LinkedHashMap<String, Video>()
    val shorts = LinkedHashMap<String, Video>()
    var continuation: String? = null
    var shelfIndex = 0

    fun take(item: FeedItem?) {
        val video =
            when (item) {
                is FeedItem.VideoItem -> item.video
                is FeedItem.ShortItem -> item.video.copy(isShort = true)
                else -> return
            }
        (if (video.isShort) shorts else videos).putIfAbsent(video.id, video)
    }

    homeFeedEntries().forEach { entry ->
        entry["continuationItemRenderer"].objectOrNull()?.let {
            continuation = it.continuationToken() ?: continuation
            return@forEach
        }
        entry["richSectionRenderer"].objectOrNull()?.get("content").objectOrNull()?.let { section ->
            section.toFeedShelf(FeedItemOwner(), shelfIndex++)?.items?.forEach(::take)
            return@forEach
        }
        take(entry.toFeedItem(FeedItemOwner()))
    }
    return WebHomeFeedPage(videos.values.toList(), shorts.values.toList(), continuation)
}

private fun JsonElement.homeFeedEntries(): List<JsonObject> {
    val grid = findRenderers("richGridRenderer")["richGridRenderer"]
    val first = grid?.get("contents").arrayOrNull().orEmpty()
    val appended =
        objectOrNull()
            ?.get("onResponseReceivedActions")
            .arrayOrNull()
            .orEmpty()
            .mapNotNull { action ->
                action
                    .objectOrNull()
                    ?.let { it["appendContinuationItemsAction"] ?: it["reloadContinuationItemsCommand"] }
                    .objectOrNull()
                    ?.get("continuationItems")
                    .arrayOrNull()
            }.flatten()
    return (first + appended).mapNotNull { it.objectOrNull() }
}

/** The token a `continuationItemRenderer` carries, directly or inside a command executor. */
internal fun JsonObject.continuationToken(): String? =
    findRenderers("continuationCommand")["continuationCommand"]
        ?.get("token")
        .stringOrNull()
        ?.takeIf(String::isNotBlank)
