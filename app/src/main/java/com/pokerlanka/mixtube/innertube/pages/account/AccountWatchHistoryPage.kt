package com.pokerlanka.mixtube.innertube.pages.account

import com.pokerlanka.mixtube.data.model.Video
import com.pokerlanka.mixtube.innertube.pages.arrayOrNull
import com.pokerlanka.mixtube.innertube.pages.objectOrNull
import com.pokerlanka.mixtube.innertube.pages.renderer.FeedItemOwner
import com.pokerlanka.mixtube.innertube.pages.renderer.forEachObject
import com.pokerlanka.mixtube.innertube.pages.renderer.toFeedItem
import com.pokerlanka.mixtube.innertube.pages.renderer.videoOrNull
import com.pokerlanka.mixtube.innertube.pages.stringOrNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

private val HISTORY_REMOVE_ICONS =
    setOf(
        "REMOVE_FROM_HISTORY",
        "DELETE",
        "TRASH",
        "CLOSE",
    )

/** A watched video entry returned from `FEhistory`, paired with its optional delete token. */
data class AccountWatchHistoryEntry(
    val video: Video,
    val removeFeedbackToken: String? = null,
)

/** One page of the signed-in account's YouTube watch history (`FEhistory`). */
data class AccountWatchHistoryPage(
    val entries: List<AccountWatchHistoryEntry> = emptyList(),
    val continuation: String? = null,
)

internal fun JsonElement.toAccountWatchHistoryPage(): AccountWatchHistoryPage {
    val entries = linkedMapOf<String, AccountWatchHistoryEntry>()
    var continuation: String? = null

    fun visitNode(node: JsonElement?) {
        val obj = node.objectOrNull()
        if (obj != null) {
            obj.extractContinuationToken()?.let { continuation = it }

            val item = unwrapHistoryWrapper(obj)
            val parsedVideo = item.toFeedItem(FeedItemOwner())?.videoOrNull()
            if (parsedVideo != null && parsedVideo.id.isNotBlank()) {
                entries.putIfAbsent(
                    parsedVideo.id,
                    AccountWatchHistoryEntry(
                        video = parsedVideo,
                        removeFeedbackToken = item.extractHistoryRemoveToken(),
                    ),
                )
                return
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

    val root = objectOrNull() ?: return AccountWatchHistoryPage()
    val actions = root["onResponseReceivedActions"].arrayOrNull()
    if (actions != null) {
        actions.forEach { visitNode(it) }
    } else {
        visitNode(root["contents"])
    }

    return AccountWatchHistoryPage(
        entries = entries.values.toList(),
        continuation = continuation,
    )
}

private fun unwrapHistoryWrapper(obj: JsonObject): JsonObject =
    obj["richItemRenderer"]
        .objectOrNull()
        ?.get("content")
        .objectOrNull()
        ?: obj

private fun JsonObject.extractHistoryRemoveToken(): String? {
    var matchedByIcon: String? = null
    var topLevelToken: String? = null

    forEachObject { node ->
        if (matchedByIcon != null) return@forEachObject

        node["topLevelButtons"].arrayOrNull()?.forEach { button ->
            if (topLevelToken == null) {
                topLevelToken =
                    button
                        .objectOrNull()
                        ?.get("buttonRenderer")
                        .objectOrNull()
                        ?.get("serviceEndpoint")
                        .objectOrNull()
                        ?.get("feedbackEndpoint")
                        .objectOrNull()
                        ?.get("feedbackToken")
                        .stringOrNull()
                        ?.takeIf(String::isNotBlank)
            }
        }

        val actionContainer =
            node["listItemViewModel"].objectOrNull()
                ?: node["menuServiceItemRenderer"].objectOrNull()
                ?: node["buttonRenderer"].objectOrNull()
                ?: node["buttonViewModel"].objectOrNull()
        if (actionContainer != null && actionContainer.containsHistoryRemoveIcon()) {
            actionContainer.findFirstFeedbackToken()?.let {
                matchedByIcon = it
                return@forEachObject
            }
        }

        val iconType =
            node["icon"].objectOrNull()?.get("iconType").stringOrNull()
                ?: node["iconName"].stringOrNull()
                ?: node["imageName"].stringOrNull()
        if (iconType != null && iconType in HISTORY_REMOVE_ICONS) {
            node.findFirstFeedbackToken()?.let { matchedByIcon = it }
        }
    }

    return matchedByIcon ?: topLevelToken
}

private fun JsonObject.containsHistoryRemoveIcon(): Boolean {
    var hasRemoveIcon = false
    forEachObject { child ->
        if (hasRemoveIcon) return@forEachObject
        val icon =
            child["icon"].objectOrNull()?.get("iconType").stringOrNull()
                ?: child["iconName"].stringOrNull()
                ?: child["imageName"].stringOrNull()
        if (icon != null && icon in HISTORY_REMOVE_ICONS) {
            hasRemoveIcon = true
        }
    }
    return hasRemoveIcon
}

private fun JsonObject.findFirstFeedbackToken(): String? {
    var token: String? = null
    forEachObject { child ->
        if (token != null) return@forEachObject
        token =
            child["feedbackEndpoint"]
                .objectOrNull()
                ?.get("feedbackToken")
                .stringOrNull()
                ?.takeIf(String::isNotBlank)
    }
    return token
}
