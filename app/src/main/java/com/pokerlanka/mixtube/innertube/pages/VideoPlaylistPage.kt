package com.pokerlanka.mixtube.innertube.pages

import com.pokerlanka.mixtube.data.model.Video
import com.pokerlanka.mixtube.innertube.pages.renderer.FeedItem
import com.pokerlanka.mixtube.innertube.pages.renderer.FeedItemOwner
import com.pokerlanka.mixtube.innertube.pages.renderer.browseHandle
import com.pokerlanka.mixtube.innertube.pages.renderer.findRenderers
import com.pokerlanka.mixtube.innertube.pages.renderer.forEachObject
import com.pokerlanka.mixtube.innertube.pages.renderer.largestImageUrl
import com.pokerlanka.mixtube.innertube.pages.renderer.parseDurationText
import com.pokerlanka.mixtube.innertube.pages.renderer.toFeedItem
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** One page of a YouTube playlist from the WEB `VL<id>` browse, and the token for the next. */
data class VideoPlaylistPage(
    val title: String? = null,
    val ownerName: String? = null,
    val ownerId: String? = null,
    val description: String? = null,
    val thumbnailUrl: String? = null,
    val videos: List<Video> = emptyList(),
    val continuation: String? = null,
    val isCourse: Boolean = false,
    /** Shorts-only playlists arrive as a grid of 100 that YouTube sends no next page for. */
    val isShortsGrid: Boolean = false,
    /** The count in the header, unavailable videos included. */
    val videoCount: Int? = null,
    /** Maps `videoId -> setVideoId` for `browse/edit_playlist` remove and reorder actions. */
    val setVideoIds: Map<String, String> = emptyMap(),
    val isEditable: Boolean = false,
    val isPrivate: Boolean = false,
)

/**
 * Reads the first page (header plus items) or a continuation (items only). Items arrive as video
 * lockups carrying their own channel; unavailable entries are simply absent from the response.
 */
internal fun JsonElement.toVideoPlaylistPage(): VideoPlaylistPage {
    val parsedList = playlistItems()
    val items = parsedList.items
    val header =
        findRenderers(
            "pageHeaderRenderer",
            "pageHeaderViewModel",
            "playlistHeaderRenderer",
            "playlistSidebarPrimaryInfoRenderer",
            "courseProgressViewModel",
        )
    val pageHeader = header["pageHeaderViewModel"]
    // Courses and signed-in editable playlists arrive with playlistHeaderRenderer.
    val legacyHeader = header["playlistHeaderRenderer"]
    val sidebar = header["playlistSidebarPrimaryInfoRenderer"]
    val owner = pageHeader?.headerOwner() ?: legacyHeader?.legacyOwner()
    val setVideoIds = linkedMapOf<String, String>()
    val videos =
        items
            .mapNotNull { item ->
                val obj = item.objectOrNull()
                val legacyVideo = obj?.get("playlistVideoRenderer").objectOrNull()?.toPlaylistRendererVideo(setVideoIds)
                if (legacyVideo != null) return@mapNotNull legacyVideo
                when (val feedItem = item.toFeedItem(FeedItemOwner())) {
                    is FeedItem.VideoItem -> {
                        obj?.extractSetVideoId(feedItem.video.id)?.let { setVideoIds[feedItem.video.id] = it }
                        feedItem.video
                    }

                    is FeedItem.ShortItem -> {
                        obj?.extractSetVideoId(feedItem.video.id)?.let { setVideoIds[feedItem.video.id] = it }
                        feedItem.video
                    }

                    else -> {
                        null
                    }
                }
            }.distinctBy { it.id }
    val legacyPrivacy = legacyHeader?.get("privacy").stringOrNull()
    val isEditable =
        parsedList.isEditable ||
            legacyHeader?.get("isEditable").booleanOrNull() == true
    val isPrivate =
        legacyPrivacy.equals("PRIVATE", ignoreCase = true) ||
            (legacyPrivacy == null && pageHeader?.hasPrivateMetadata() == true)
    return VideoPlaylistPage(
        title =
            (
                header["pageHeaderRenderer"]?.get("pageTitle").stringOrNull()
                    ?: pageHeader
                        ?.get("title")
                        .objectOrNull()
                        ?.get("dynamicTextViewModel")
                        .objectOrNull()
                        ?.get("text")
                        .youtubeText()
                    ?: legacyHeader?.get("title").youtubeText()
            )?.takeIf(String::isNotBlank),
        ownerName = owner?.name,
        ownerId = owner?.id,
        description =
            pageHeader
                ?.get("description")
                .objectOrNull()
                ?.get("descriptionPreviewViewModel")
                .objectOrNull()
                ?.get("description")
                .youtubeText()
                ?: sidebar?.get("description").youtubeText(),
        thumbnailUrl =
            sidebar
                ?.get("thumbnailRenderer")
                .objectOrNull()
                ?.get("playlistVideoThumbnailRenderer")
                .objectOrNull()
                ?.get("thumbnail")
                .largestImageUrl(),
        videos = videos,
        continuation = items.lastOrNull().continuationToken(),
        isCourse = header["courseProgressViewModel"] != null,
        isShortsGrid = parsedList.isShortsGrid,
        videoCount =
            sidebar
                ?.get("stats")
                .arrayOrNull()
                ?.firstOrNull()
                .youtubeText()
                ?.filter(Char::isDigit)
                ?.toIntOrNull()
                ?: legacyHeader
                    ?.get("numVideosText")
                    .youtubeText()
                    ?.filter(Char::isDigit)
                    ?.toIntOrNull(),
        setVideoIds = setVideoIds,
        isEditable = isEditable,
        isPrivate = isPrivate,
    )
}

private data class PlaylistItemsExtraction(
    val items: List<JsonElement> = emptyList(),
    val isShortsGrid: Boolean = false,
    val isEditable: Boolean = false,
)

/**
 * Items of the first page's list, or of a continuation's append action, plus grid/editable flags.
 */
private fun JsonElement.playlistItems(): PlaylistItemsExtraction {
    val root = objectOrNull() ?: return PlaylistItemsExtraction()
    root["onResponseReceivedActions"].arrayOrNull()?.let { actions ->
        val items =
            actions.flatMap { action ->
                action
                    .objectOrNull()
                    ?.get("appendContinuationItemsAction")
                    .objectOrNull()
                    ?.get("continuationItems")
                    .arrayOrNull()
                    .orEmpty()
            }
        return PlaylistItemsExtraction(items = items)
    }
    var result = PlaylistItemsExtraction()
    root["contents"].forEachObject { node ->
        if (result.items.isNotEmpty()) return@forEachObject
        node["playlistVideoListRenderer"].objectOrNull()?.let { renderer ->
            val rendererContents = renderer["contents"].arrayOrNull().orEmpty()
            if (rendererContents.isNotEmpty() || renderer["isEditable"].booleanOrNull() == true) {
                result =
                    PlaylistItemsExtraction(
                        items = rendererContents,
                        isEditable = renderer["isEditable"].booleanOrNull() == true,
                    )
                return@forEachObject
            }
        }
        val contents = node["itemSectionRenderer"].objectOrNull()?.get("contents").arrayOrNull() ?: return@forEachObject
        contents
            .firstNotNullOfOrNull { it.objectOrNull()?.get("playlistVideoListRenderer").objectOrNull() }
            ?.let { renderer ->
                val rendererContents = renderer["contents"].arrayOrNull().orEmpty()
                if (rendererContents.isNotEmpty() || renderer["isEditable"].booleanOrNull() == true) {
                    result =
                        PlaylistItemsExtraction(
                            items = rendererContents,
                            isEditable = renderer["isEditable"].booleanOrNull() == true,
                        )
                    return@forEachObject
                }
            }
        if (contents.any { it.objectOrNull()?.containsKey("lockupViewModel") == true }) {
            result = PlaylistItemsExtraction(items = contents)
            return@forEachObject
        }
        contents
            .firstNotNullOfOrNull {
                it
                    .objectOrNull()
                    ?.get("richGridRenderer")
                    .objectOrNull()
                    ?.get("contents")
                    .arrayOrNull()
            }?.takeIf { it.isNotEmpty() }
            ?.let {
                result = PlaylistItemsExtraction(items = it, isShortsGrid = true)
            }
    }
    return result
}

private fun JsonObject.toPlaylistRendererVideo(setVideoIds: MutableMap<String, String>): Video? {
    if (this["isPlayable"].booleanOrNull() == false) return null
    val videoId = this["videoId"].stringOrNull()?.takeIf(String::isNotBlank) ?: return null
    val title = this["title"].youtubeText()?.takeIf(String::isNotBlank) ?: return null
    this["setVideoId"].stringOrNull()?.takeIf(String::isNotBlank)?.let { setVideoIds[videoId] = it }

    val bylineRun =
        this["shortBylineText"]
            .objectOrNull()
            ?.get("runs")
            .arrayOrNull()
            ?.firstOrNull()
            .objectOrNull()
    val bylineNavEndpoint = bylineRun?.get("navigationEndpoint").objectOrNull()
    val browseEndpoint = bylineNavEndpoint?.get("browseEndpoint").objectOrNull()
    val channelName = bylineRun?.get("text").stringOrNull().orEmpty()
    val channelId = browseEndpoint?.get("browseId").stringOrNull().orEmpty()
    val channelHandle = bylineNavEndpoint?.browseHandle()

    val lengthSeconds =
        this["lengthSeconds"].stringOrNull()?.toIntOrNull()
            ?: parseDurationText(this["lengthText"].youtubeText())
            ?: 0
    val navEndpoint = this["navigationEndpoint"].objectOrNull()
    val isShort =
        navEndpoint?.containsKey("reelWatchEndpoint") == true ||
            navEndpoint
                ?.get("commandMetadata")
                .objectOrNull()
                ?.get("webCommandMetadata")
                .objectOrNull()
                ?.get("url")
                .stringOrNull()
                ?.startsWith("/shorts/") == true
    val isLive =
        this["thumbnailOverlays"]
            .arrayOrNull()
            ?.any { overlay ->
                overlay
                    .objectOrNull()
                    ?.get("thumbnailOverlayTimeStatusRenderer")
                    .objectOrNull()
                    ?.get("style")
                    .stringOrNull() == "LIVE"
            } == true

    return Video(
        id = videoId,
        title = title,
        channelName = channelName,
        channelId = channelId,
        thumbnailUrl = this["thumbnail"].largestImageUrl().orEmpty(),
        duration = lengthSeconds,
        viewCount = 0L,
        uploadDate = "",
        isLive = isLive,
        isShort = isShort,
        channelHandle = channelHandle,
    )
}

private fun JsonObject.extractSetVideoId(videoId: String): String? {
    var found: String? = null
    forEachObject { node ->
        if (found != null) return@forEachObject
        val editEndpoint = node["playlistEditEndpoint"].objectOrNull() ?: return@forEachObject
        editEndpoint["actions"].arrayOrNull()?.forEach { action ->
            val actionObj = action.objectOrNull() ?: return@forEach
            val actionType = actionObj["action"].stringOrNull()
            val removedId = actionObj["removedVideoId"].stringOrNull()
            val setId = actionObj["setVideoId"].stringOrNull()?.takeIf(String::isNotBlank)
            if (setId != null && (actionType == "ACTION_REMOVE_VIDEO" || removedId == videoId)) {
                found = setId
            }
        }
    }
    return found
}

private fun JsonObject.hasPrivateMetadata(): Boolean {
    var isPrivate = false
    this["metadata"].forEachObject { node ->
        if (isPrivate) return@forEachObject
        val text =
            node["text"]
                .objectOrNull()
                ?.get("content")
                .stringOrNull()
                ?.trim()
        if (text.equals("Private", ignoreCase = true)) {
            isPrivate = true
            return@forEachObject
        }
        val iconName = node["iconName"].stringOrNull()
        if (iconName == "LOCK" || iconName == "PRIVACY_PRIVATE") {
            isPrivate = true
        }
    }
    return isPrivate
}

/** The next-page token, from the older `continuationItemRenderer` or the `continuationItemViewModel` that replaced it. */
private fun JsonElement?.continuationToken(): String? {
    val item = objectOrNull() ?: return null
    val command =
        item["continuationItemRenderer"].objectOrNull()?.get("continuationEndpoint")
            ?: item["continuationItemViewModel"]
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

private fun JsonObject.legacyOwner(): FeedItemOwner? {
    val run =
        this["ownerText"]
            .objectOrNull()
            ?.get("runs")
            .arrayOrNull()
            ?.firstOrNull()
            .objectOrNull() ?: return null
    val name = run["text"].stringOrNull()?.takeIf(String::isNotBlank) ?: return null
    val channelId =
        run["navigationEndpoint"]
            .objectOrNull()
            ?.get("browseEndpoint")
            .objectOrNull()
            ?.get("browseId")
            .stringOrNull()
            .orEmpty()
    return FeedItemOwner(id = channelId, name = name)
}

/** "by Name" in the header's avatar stack, linked to the owner's channel. */
private fun JsonObject.headerOwner(): FeedItemOwner? {
    var owner: FeedItemOwner? = null
    this["metadata"].forEachObject { node ->
        if (owner != null) return@forEachObject
        val text = node["avatarStackViewModel"].objectOrNull()?.get("text").objectOrNull() ?: return@forEachObject
        val name =
            text
                .youtubeText()
                ?.removePrefix("by ")
                ?.trim()
                ?.takeIf(String::isNotBlank) ?: return@forEachObject
        var channelId = ""
        text.forEachObject { run ->
            if (channelId.isEmpty()) {
                run["browseEndpoint"]
                    .objectOrNull()
                    ?.get("browseId")
                    .stringOrNull()
                    ?.let { channelId = it }
            }
        }
        owner = FeedItemOwner(id = channelId, name = name)
    }
    return owner
}
