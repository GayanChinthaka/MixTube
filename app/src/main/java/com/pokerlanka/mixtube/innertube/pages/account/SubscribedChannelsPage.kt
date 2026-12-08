package com.pokerlanka.mixtube.innertube.pages.account

import com.pokerlanka.mixtube.data.model.Channel
import com.pokerlanka.mixtube.innertube.pages.objectOrNull
import com.pokerlanka.mixtube.innertube.pages.renderer.FeedItem
import com.pokerlanka.mixtube.innertube.pages.renderer.FeedItemOwner
import com.pokerlanka.mixtube.innertube.pages.renderer.forEachObject
import com.pokerlanka.mixtube.innertube.pages.renderer.toFeedItem
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

private const val CHANNEL_ID_PREFIX = "UC"

/** One page of the channels the signed-in account subscribes to (`FEchannels`). */
data class SubscribedChannelsPage(
    val channels: List<Channel>,
    val continuation: String?,
)

/**
 * Reads the subscriptions list. The first page nests its `channelRenderer`s in shelves under
 * `contents`; a continuation appends them under `onResponseReceivedActions`. Only those two subtrees
 * are walked, so the guide or header cannot contribute a channel.
 */
internal fun JsonElement.toSubscribedChannelsPage(): SubscribedChannelsPage {
    val root = objectOrNull() ?: return SubscribedChannelsPage(emptyList(), null)
    val channels = LinkedHashMap<String, Channel>()
    var continuation: String? = null
    listOfNotNull(root["contents"], root["onResponseReceivedActions"]).forEach { subtree ->
        subtree.forEachObject { node ->
            node["continuationItemRenderer"].objectOrNull()?.continuationToken()?.let { continuation = it }
            if (node.isChannelEntry()) {
                (node.toFeedItem(FeedItemOwner()) as? FeedItem.RelatedChannelItem)
                    ?.channel
                    ?.takeIf { it.id.startsWith(CHANNEL_ID_PREFIX) }
                    ?.let { channels.putIfAbsent(it.id, it) }
            }
        }
    }
    return SubscribedChannelsPage(channels.values.toList(), continuation)
}

private fun JsonObject.isChannelEntry(): Boolean = "channelRenderer" in this || "gridChannelRenderer" in this
