package com.pokerlanka.mixtube.data.account

import com.pokerlanka.mixtube.data.local.ChannelSubscription
import com.pokerlanka.mixtube.data.local.LikedVideoInfo
import com.pokerlanka.mixtube.data.local.LikedVideosRepository
import com.pokerlanka.mixtube.data.local.SubscriptionRepository
import com.pokerlanka.mixtube.data.recommendation.MixTubeNeuroEngine
import com.pokerlanka.mixtube.di.NetworkIoDispatcher
import com.pokerlanka.mixtube.innertube.NotSignedInException
import com.pokerlanka.mixtube.innertube.YouTube
import com.pokerlanka.mixtube.innertube.likedVideos
import com.pokerlanka.mixtube.innertube.subscribedChannels
import com.pokerlanka.mixtube.utils.ThumbnailUrlResolver
import dagger.Lazy
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject

// A page holds about a hundred entries, so these cover libraries far larger than most.
private const val MAX_SUBSCRIPTION_PAGES = 40
private const val MAX_LIKED_PAGES = 50

/**
 * Brings the signed-in account's subscriptions and liked videos into MixTube's own library. It only
 * adds: nothing MixTube already holds is changed, and nothing is removed.
 */
class YouTubeLibraryImport
    @Inject
    constructor(
        private val session: YouTubeAccountSession,
        private val subscriptions: SubscriptionRepository,
        private val likes: LikedVideosRepository,
        private val neuroEngine: Lazy<MixTubeNeuroEngine>,
        @NetworkIoDispatcher private val dispatcher: CoroutineDispatcher,
    ) {
        /** Subscribes to the account's channels MixTube does not follow yet. Returns how many were added. */
        suspend fun importSubscriptions(): Result<Int> =
            withContext(dispatcher) {
                runCatching {
                    session.current() ?: throw NotSignedInException()
                    val channels =
                        collectPages(MAX_SUBSCRIPTION_PAGES) { continuation ->
                            YouTube.subscribedChannels(continuation).getOrThrow().let { it.channels to it.continuation }
                        }.distinctBy { it.id }
                    val known = subscriptions.getAllSubscriptionIds()
                    val now = System.currentTimeMillis()
                    val added =
                        channels
                            .filter { it.id !in known }
                            .mapIndexed { index, channel ->
                                ChannelSubscription(
                                    channelId = channel.id,
                                    channelName = channel.name,
                                    channelThumbnail = channel.thumbnailUrl,
                                    subscribedAt = now - index,
                                )
                            }
                    subscriptions.subscribeAll(added)
                    val names = added.map { it.channelName }.filter(String::isNotBlank)
                    if (names.isNotEmpty()) runCatching { neuroEngine.get().bootstrapFromSubscriptions(names) }
                    added.size
                }
            }

        /** Likes the account's liked videos in MixTube, newest first. Returns how many were new. */
        suspend fun importLikedVideos(): Result<Int> =
            withContext(dispatcher) {
                runCatching {
                    session.current() ?: throw NotSignedInException()
                    val videos =
                        collectPages(MAX_LIKED_PAGES) { continuation ->
                            YouTube.likedVideos(continuation).getOrThrow().let { it.videos to it.continuation }
                        }.distinctBy { it.id }
                    // YouTube lists them newest first but gives no like dates; the order is kept instead.
                    val now = System.currentTimeMillis()
                    likes
                        .importLikes(
                            videos.mapIndexed { index, video ->
                                LikedVideoInfo(
                                    videoId = video.id,
                                    title = video.title,
                                    thumbnail =
                                        video.thumbnailUrl.ifBlank { ThumbnailUrlResolver.buildHighQualityYoutubeThumbnail(video.id) },
                                    channelName = video.channelName,
                                    likedAt = now - index,
                                    channelId = video.channelId.ifBlank { null },
                                    durationSeconds = video.duration,
                                )
                            },
                        ).size
                }
            }
    }

/**
 * Every item of a paged list, one request at a time, stopping at the last page, at a token seen
 * before, or after [maxPages] requests.
 */
internal suspend fun <T> collectPages(
    maxPages: Int,
    fetch: suspend (continuation: String?) -> Pair<List<T>, String?>,
): List<T> {
    val items = mutableListOf<T>()
    val seen = HashSet<String>()
    var continuation: String? = null
    repeat(maxPages) {
        val (page, next) = fetch(continuation)
        items += page
        continuation = next?.takeIf { seen.add(it) } ?: return items
    }
    return items
}
