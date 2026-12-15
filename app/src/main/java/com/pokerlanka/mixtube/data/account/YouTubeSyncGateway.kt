package com.pokerlanka.mixtube.data.account

import android.content.Context
import com.pokerlanka.mixtube.innertube.YouTube
import com.pokerlanka.mixtube.innertube.accountAddToPlaylist
import com.pokerlanka.mixtube.innertube.accountCreatePlaylist
import com.pokerlanka.mixtube.innertube.accountDeletePlaylist
import com.pokerlanka.mixtube.innertube.accountDislikeVideo
import com.pokerlanka.mixtube.innertube.accountLikePlaylist
import com.pokerlanka.mixtube.innertube.accountLikeVideo
import com.pokerlanka.mixtube.innertube.accountMovePlaylistVideo
import com.pokerlanka.mixtube.innertube.accountPlaylistPage
import com.pokerlanka.mixtube.innertube.accountPlaylists
import com.pokerlanka.mixtube.innertube.accountRemoveFromPlaylist
import com.pokerlanka.mixtube.innertube.accountRemoveFromWatchHistory
import com.pokerlanka.mixtube.innertube.accountSubscribeChannel
import com.pokerlanka.mixtube.innertube.accountUpdatePlaylistMetadata
import com.pokerlanka.mixtube.innertube.accountWatchHistory
import com.pokerlanka.mixtube.innertube.likedVideos
import com.pokerlanka.mixtube.innertube.models.body.CreatePlaylistBody
import com.pokerlanka.mixtube.innertube.pages.VideoPlaylistPage
import com.pokerlanka.mixtube.innertube.pages.account.AccountPlaylistsPage
import com.pokerlanka.mixtube.innertube.pages.account.AccountWatchHistoryPage
import com.pokerlanka.mixtube.innertube.pages.account.SubscribedChannelsPage
import com.pokerlanka.mixtube.innertube.subscribedChannels
import com.pokerlanka.mixtube.innertube.watchLaterVideos
import com.pokerlanka.mixtube.utils.NetworkConnectivityObserver
import com.pokerlanka.mixtube.utils.NetworkState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

/** Network and InnerTube transport boundary used by [YouTubeAccountSyncManager]. */
interface YouTubeSyncGateway {
    suspend fun subscribedChannels(continuation: String? = null): Result<SubscribedChannelsPage>

    suspend fun likedVideos(continuation: String? = null): Result<VideoPlaylistPage>

    suspend fun watchLaterVideos(continuation: String? = null): Result<VideoPlaylistPage>

    suspend fun accountPlaylists(continuation: String? = null): Result<AccountPlaylistsPage>

    suspend fun accountPlaylistPage(
        playlistId: String,
        continuation: String? = null,
    ): Result<VideoPlaylistPage>

    suspend fun accountWatchHistory(continuation: String? = null): Result<AccountWatchHistoryPage>

    suspend fun subscribeChannel(
        channelId: String,
        subscribe: Boolean,
    ): Result<Unit>

    suspend fun likeVideo(
        videoId: String,
        like: Boolean,
    ): Result<Unit>

    suspend fun dislikeVideo(videoId: String): Result<Unit>

    suspend fun likePlaylist(
        playlistId: String,
        like: Boolean,
    ): Result<Unit>

    suspend fun createPlaylist(
        title: String,
        isPrivate: Boolean,
        videoIds: List<String>?,
    ): Result<String>

    suspend fun addToPlaylist(
        playlistId: String,
        videoIds: List<String>,
    ): Result<Unit>

    suspend fun removeFromPlaylist(
        playlistId: String,
        items: List<Pair<String, String>>,
    ): Result<Unit>

    suspend fun movePlaylistVideo(
        playlistId: String,
        setVideoId: String,
        successorSetVideoId: String?,
    ): Result<Unit>

    suspend fun updatePlaylistMetadata(
        playlistId: String,
        name: String?,
        description: String?,
        isPrivate: Boolean?,
    ): Result<Unit>

    suspend fun deletePlaylist(playlistId: String): Result<Unit>

    suspend fun removeFromWatchHistory(feedbackTokens: List<String>): Result<Unit>
}

interface SyncNetworkState {
    fun isOnline(): Boolean

    fun observeOnline(): Flow<Boolean>
}

@Singleton
class DefaultYouTubeSyncGateway
    @Inject
    constructor() : YouTubeSyncGateway {
        override suspend fun subscribedChannels(continuation: String?): Result<SubscribedChannelsPage> =
            YouTube.subscribedChannels(continuation)

        override suspend fun likedVideos(continuation: String?): Result<VideoPlaylistPage> = YouTube.likedVideos(continuation)

        override suspend fun watchLaterVideos(continuation: String?): Result<VideoPlaylistPage> = YouTube.watchLaterVideos(continuation)

        override suspend fun accountPlaylists(continuation: String?): Result<AccountPlaylistsPage> = YouTube.accountPlaylists(continuation)

        override suspend fun accountPlaylistPage(
            playlistId: String,
            continuation: String?,
        ): Result<VideoPlaylistPage> = YouTube.accountPlaylistPage(playlistId, continuation)

        override suspend fun accountWatchHistory(continuation: String?): Result<AccountWatchHistoryPage> =
            YouTube.accountWatchHistory(continuation)

        override suspend fun subscribeChannel(
            channelId: String,
            subscribe: Boolean,
        ): Result<Unit> = YouTube.accountSubscribeChannel(channelId, subscribe)

        override suspend fun likeVideo(
            videoId: String,
            like: Boolean,
        ): Result<Unit> = YouTube.accountLikeVideo(videoId, like)

        override suspend fun dislikeVideo(videoId: String): Result<Unit> = YouTube.accountDislikeVideo(videoId)

        override suspend fun likePlaylist(
            playlistId: String,
            like: Boolean,
        ): Result<Unit> = YouTube.accountLikePlaylist(playlistId, like)

        override suspend fun createPlaylist(
            title: String,
            isPrivate: Boolean,
            videoIds: List<String>?,
        ): Result<String> =
            YouTube.accountCreatePlaylist(
                title = title,
                privacyStatus =
                    if (isPrivate) {
                        CreatePlaylistBody.PrivacyStatus.PRIVATE
                    } else {
                        CreatePlaylistBody.PrivacyStatus.PUBLIC
                    },
                videoIds = videoIds,
            )

        override suspend fun addToPlaylist(
            playlistId: String,
            videoIds: List<String>,
        ): Result<Unit> = YouTube.accountAddToPlaylist(playlistId, videoIds)

        override suspend fun removeFromPlaylist(
            playlistId: String,
            items: List<Pair<String, String>>,
        ): Result<Unit> = YouTube.accountRemoveFromPlaylist(playlistId, items)

        override suspend fun movePlaylistVideo(
            playlistId: String,
            setVideoId: String,
            successorSetVideoId: String?,
        ): Result<Unit> = YouTube.accountMovePlaylistVideo(playlistId, setVideoId, successorSetVideoId)

        override suspend fun updatePlaylistMetadata(
            playlistId: String,
            name: String?,
            description: String?,
            isPrivate: Boolean?,
        ): Result<Unit> = YouTube.accountUpdatePlaylistMetadata(playlistId, name, description, isPrivate)

        override suspend fun deletePlaylist(playlistId: String): Result<Unit> = YouTube.accountDeletePlaylist(playlistId)

        override suspend fun removeFromWatchHistory(feedbackTokens: List<String>): Result<Unit> =
            YouTube.accountRemoveFromWatchHistory(feedbackTokens)
    }

@Singleton
class AndroidSyncNetworkState
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : SyncNetworkState {
        private val observer by lazy { NetworkConnectivityObserver(context) }

        override fun isOnline(): Boolean = NetworkState.isOnline(context)

        override fun observeOnline(): Flow<Boolean> = observer.observeConnectivity()
    }
