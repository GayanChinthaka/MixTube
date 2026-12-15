package com.pokerlanka.mixtube.data.account

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.google.common.truth.Truth.assertThat
import com.pokerlanka.mixtube.data.local.ChannelSubscription
import com.pokerlanka.mixtube.data.local.LikedVideoInfo
import com.pokerlanka.mixtube.data.local.LikedVideosRepository
import com.pokerlanka.mixtube.data.local.PlaylistRepository
import com.pokerlanka.mixtube.data.local.PrivacyGate
import com.pokerlanka.mixtube.data.local.SubscriptionRepository
import com.pokerlanka.mixtube.data.local.VideoHistoryEntry
import com.pokerlanka.mixtube.data.local.ViewHistory
import com.pokerlanka.mixtube.data.local.entity.PlaylistEntity
import com.pokerlanka.mixtube.data.localmedia.LocalMediaIds
import com.pokerlanka.mixtube.data.model.Channel
import com.pokerlanka.mixtube.data.model.Video
import com.pokerlanka.mixtube.data.recommendation.MixTubeNeuroEngine
import com.pokerlanka.mixtube.innertube.pages.VideoPlaylistPage
import com.pokerlanka.mixtube.innertube.pages.account.AccountPlaylistsPage
import com.pokerlanka.mixtube.innertube.pages.account.AccountWatchHistoryEntry
import com.pokerlanka.mixtube.innertube.pages.account.AccountWatchHistoryPage
import com.pokerlanka.mixtube.innertube.pages.account.RemoteAccountPlaylist
import com.pokerlanka.mixtube.innertube.pages.account.SubscribedChannelsPage
import dagger.Lazy
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class YouTubeAccountSyncTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun TestScope.createSyncStore(fileName: String = "sync_${System.nanoTime()}.preferences_pb"): YouTubeSyncStore {
        val dataStore =
            PreferenceDataStoreFactory.create(
                scope = backgroundScope,
                produceFile = { File(tempFolder.root, fileName) },
            )
        return YouTubeSyncStore(dataStore)
    }

    private fun TestScope.createLikedRepo(fileName: String = "likes_${System.nanoTime()}.preferences_pb"): LikedVideosRepository {
        val dataStore =
            PreferenceDataStoreFactory.create(
                scope = backgroundScope,
                produceFile = { File(tempFolder.root, fileName) },
            )
        return LikedVideosRepository(dataStore)
    }

    @Test
    fun `queue coalesces rating toggles and cancels offline playlist creation on delete`() =
        runTest {
            val store = createSyncStore()

            store.enqueue(PendingSyncAction(type = SyncActionType.LIKE_VIDEO, itemId = "v1", action = SyncActionValue.ADD, timestamp = 1L))
            store.enqueue(
                PendingSyncAction(type = SyncActionType.DISLIKE_VIDEO, itemId = "v1", action = SyncActionValue.ADD, timestamp = 2L),
            )
            store.enqueue(
                PendingSyncAction(type = SyncActionType.LIKE_VIDEO, itemId = "v1", action = SyncActionValue.REMOVE, timestamp = 3L),
            )

            var state = store.currentState()
            assertThat(state.pendingActions).hasSize(1)
            assertThat(state.pendingActions.single().type).isEqualTo(SyncActionType.LIKE_VIDEO)
            assertThat(state.pendingActions.single().action).isEqualTo(SyncActionValue.REMOVE)

            store.enqueue(PendingSyncAction(type = SyncActionType.CREATE_PLAYLIST, itemId = "local_pl_1", action = SyncActionValue.ADD))
            store.enqueue(
                PendingSyncAction(
                    type = SyncActionType.ADD_TO_PLAYLIST,
                    itemId = "local_pl_1",
                    secondaryId = "v2",
                    action = SyncActionValue.ADD,
                ),
            )
            val cancelledCreate = store.cancelPendingForDeletedPlaylist("local_pl_1", remotePlaylistId = null)

            state = store.currentState()
            assertThat(cancelledCreate).isTrue()
            assertThat(state.pendingActions.map { it.itemId }).doesNotContain("local_pl_1")
        }

    @Test
    fun `policy guards empty remote cleanup and detects account switches`() {
        assertThat(YouTubeSyncPolicy.shouldCleanupMissingLocalItems(remoteCount = 0, localCount = 5)).isFalse()
        assertThat(YouTubeSyncPolicy.shouldCleanupMissingLocalItems(remoteCount = 0, localCount = 1)).isTrue()
        assertThat(YouTubeSyncPolicy.shouldCleanupMissingLocalItems(remoteCount = 2, localCount = 5)).isTrue()

        assertThat(YouTubeSyncPolicy.shouldMergePreLoginLibrary("", "acct1")).isTrue()
        assertThat(YouTubeSyncPolicy.shouldMergePreLoginLibrary("acct1", "acct1")).isFalse()
        assertThat(YouTubeSyncPolicy.isAccountSwitch("acct1", "acct2")).isTrue()
    }

    @Test
    fun `first login merges pre-login library, respects local-only playlists, and pulls remote data`() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val syncStore = createSyncStore()
            val likedRepo = createLikedRepo()
            likedRepo.likeVideo(
                LikedVideoInfo(
                    videoId = "localLike1",
                    title = "Local Like",
                    thumbnail = "",
                    channelName = "Chan L",
                    likedAt = 100L,
                ),
            )

            syncStore.markPlaylistLocalOnly("pl_private_local", localOnly = true)

            val accountFlow =
                MutableStateFlow<YouTubeAccount?>(
                    YouTubeAccount(
                        cookie = "SAPISID=sap1; SID=sid1",
                        visitorData = "v1",
                        dataSyncId = "acct_A",
                        name = "User A",
                        email = "a@example.com",
                        channelHandle = "@usera",
                        avatarUrl = null,
                    ),
                )
            val session = mockk<YouTubeAccountSession>(relaxed = true)
            every { session.account } returns accountFlow
            coEvery { session.current() } coAnswers { accountFlow.value }

            val subscriptions = mockk<SubscriptionRepository>(relaxed = true)
            coEvery { subscriptions.getAllSubscriptionIds() } returns setOf("UC_local")
            coEvery {
                subscriptions.reconcileSubscriptions(any(), any(), any(), any())
            } returns SubscriptionRepository.ReconciledSubscriptions(addedIds = setOf("UC_remote"))

            val playlists = mockk<PlaylistRepository>(relaxed = true)
            coEvery { playlists.getAllPlaylistsSnapshot() } returns
                listOf(
                    PlaylistEntity(
                        id = "pl_sync",
                        name = "Sync Me",
                        description = "",
                        thumbnailUrl = "",
                        isPrivate = true,
                        createdAt = 10L,
                    ),
                    PlaylistEntity(
                        id = "pl_private_local",
                        name = "Local Only",
                        description = "",
                        thumbnailUrl = "",
                        isPrivate = true,
                        createdAt = 20L,
                    ),
                )
            coEvery { playlists.getPlaylistEntity("pl_sync") } returns
                PlaylistEntity(id = "pl_sync", name = "Sync Me", description = "", thumbnailUrl = "", isPrivate = true, createdAt = 10L)
            coEvery { playlists.getPlaylistVideoIdsSnapshot("pl_sync") } returns listOf("vid_in_pl", LocalMediaIds.of(1L))
            coEvery { playlists.getPlaylistVideoIdsSnapshot(PlaylistRepository.WATCH_LATER_ID) } returns listOf("wl_local")

            val viewHistory = mockk<ViewHistory>(relaxed = true)
            coEvery { viewHistory.getEntries(any()) } returns emptyList()

            val gateway = FakeSyncGateway()
            gateway.remoteSubs =
                listOf(Channel(id = "UC_remote", name = "Remote Channel", thumbnailUrl = "https://img/c.jpg", subscriberCount = 0L))
            gateway.remoteLikes = listOf(testVideo("remoteLike1"))
            gateway.remoteWatchLater =
                VideoPlaylistPage(videos = listOf(testVideo("wl_remote")), setVideoIds = mapOf("wl_remote" to "set_wl_r"))
            gateway.remotePlaylists = listOf(RemoteAccountPlaylist("PL_remote_only", "On YouTube", isOwned = true))
            gateway.playlistPages["PL_remote_only"] =
                VideoPlaylistPage(
                    title = "On YouTube",
                    videos = listOf(testVideo("pl_vid_1")),
                    setVideoIds = mapOf("pl_vid_1" to "set_pl_1"),
                    isPrivate = false,
                )
            gateway.remoteHistory =
                listOf(
                    AccountWatchHistoryEntry(video = testVideo("hist_remote_1"), removeFeedbackToken = "fb_tok_1"),
                )

            val network = FakeSyncNetworkState(initialOnline = true)
            val privacyGate = PrivacyGate(incognitoModeActive = { false }, watchHistoryPaused = { false })
            val neuro = Lazy<MixTubeNeuroEngine> { mockk(relaxed = true) }

            val manager =
                YouTubeAccountSyncManager(
                    session = session,
                    syncStore = syncStore,
                    gateway = gateway,
                    networkState = network,
                    privacyGate = privacyGate,
                    subscriptions = subscriptions,
                    likes = likedRepo,
                    playlistRepository = playlists,
                    viewHistory = viewHistory,
                    playlistHelper = YouTubePlaylistSyncHelper(syncStore, gateway, playlists),
                    neuroEngine = neuro,
                    appScope = backgroundScope,
                    ioDispatcher = dispatcher,
                    retryBaseDelayMs = 0L,
                )

            manager.performFullSyncSuspend().getOrThrow()

            // Pre-login items pushed to remote
            assertThat(gateway.subscribedChannelsSent).contains("UC_local" to true)
            assertThat(gateway.likedVideosSent).contains("localLike1" to true)
            assertThat(gateway.watchLaterAddsSent).contains("wl_local")
            // Only pl_sync was created remotely; pl_private_local was skipped; local://file1 excluded
            assertThat(gateway.createdPlaylists).hasSize(1)
            assertThat(gateway.createdPlaylists.single().first).isEqualTo("Sync Me")
            assertThat(gateway.createdPlaylists.single().second).containsExactly("vid_in_pl")

            // Even with read-after-write lag (FakeSyncGateway hasn't indexed localLike1 yet),
            // recently pushed pre-login items are preserved locally and remote items are pulled.
            assertThat(likedRepo.getAllLikedIds()).contains("localLike1")
            assertThat(likedRepo.getAllLikedIds()).contains("remoteLike1")
            coVerify {
                subscriptions.reconcileSubscriptions(
                    match { list ->
                        list.any { it.channelId == "UC_remote" }
                    },
                    any(),
                    any(),
                    any(),
                )
            }
            coVerify { viewHistory.bulkSaveHistoryEntries(match { entries -> entries.any { it.videoId == "hist_remote_1" } }) }

            val savedState = syncStore.currentState()
            assertThat(savedState.lastSyncedAccountId).isEqualTo("acct_A")
            assertThat(savedState.historyFeedbackTokens).containsEntry("hist_remote_1", "fb_tok_1")
            assertThat(savedState.syncedPlaylistIds).contains("PL_remote_only")
            assertThat(savedState.syncedPlaylistIds).doesNotContain("pl_sync")
            assertThat(savedState.syncedLikedVideoIds).contains("remoteLike1")
            assertThat(savedState.syncedLikedVideoIds).doesNotContain("localLike1")

            // Logout with clearSyncedData = true wipes ONLY synced items
            manager.logout(clearSyncedData = true)

            assertThat(likedRepo.getAllLikedIds()).containsExactly("localLike1")
            coVerify { subscriptions.clearSyncedSubscriptions(setOf("UC_remote")) }
            coVerify { playlists.deletePlaylist("PL_remote_only") }
            coVerify(exactly = 0) { playlists.deletePlaylist("pl_sync") }
            coVerify(exactly = 0) { playlists.deletePlaylist("pl_private_local") }
            coVerify { viewHistory.removeUnplayedEntries(setOf("hist_remote_1")) }
            coVerify { session.signOut() }
        }

    @Test
    fun `account switch clears previous account queue instead of pushing it to new account`() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val syncStore = createSyncStore()
            syncStore.updateState {
                it.copy(
                    lastSyncedAccountId = "acct_A",
                    pendingActions = listOf(PendingSyncAction(SyncActionType.LIKE_VIDEO, "old_acct_video", SyncActionValue.ADD)),
                )
            }

            val accountB = YouTubeAccount("SAPISID=sapB", null, "acct_B", "User B", "b@example.com", null, null)
            val session = mockk<YouTubeAccountSession>(relaxed = true)
            coEvery { session.current() } returns accountB

            val gateway = FakeSyncGateway()
            val likedRepo = createLikedRepo()
            val subscriptions = mockk<SubscriptionRepository>(relaxed = true)
            coEvery { subscriptions.reconcileSubscriptions(any(), any(), any(), any()) } returns
                SubscriptionRepository.ReconciledSubscriptions()
            val playlists = mockk<PlaylistRepository>(relaxed = true)
            val viewHistory = mockk<ViewHistory>(relaxed = true)

            val manager =
                YouTubeAccountSyncManager(
                    session = session,
                    syncStore = syncStore,
                    gateway = gateway,
                    networkState = FakeSyncNetworkState(true),
                    privacyGate = PrivacyGate({ false }, { false }),
                    subscriptions = subscriptions,
                    likes = likedRepo,
                    playlistRepository = playlists,
                    viewHistory = viewHistory,
                    playlistHelper = YouTubePlaylistSyncHelper(syncStore, gateway, playlists),
                    neuroEngine = { mockk(relaxed = true) },
                    appScope = backgroundScope,
                    ioDispatcher = dispatcher,
                    retryBaseDelayMs = 0L,
                )

            manager.performFullSyncSuspend().getOrThrow()

            assertThat(gateway.likedVideosSent).isEmpty()
            assertThat(syncStore.currentState().lastSyncedAccountId).isEqualTo("acct_B")
            assertThat(syncStore.currentState().pendingActions).isEmpty()
        }

    @Test
    fun `offline mutations queue and flush when network reconnects`() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val syncStore = createSyncStore()
            val session = mockk<YouTubeAccountSession>(relaxed = true)
            val account = YouTubeAccount("SAPISID=sap1", null, "acct_1", "User", "u@example.com", null, null)
            val accountFlow = MutableStateFlow<YouTubeAccount?>(account)
            every { session.account } returns accountFlow
            coEvery { session.current() } returns account

            val gateway = FakeSyncGateway()
            val network = FakeSyncNetworkState(initialOnline = false)
            val playlists = mockk<PlaylistRepository>(relaxed = true)

            val manager =
                YouTubeAccountSyncManager(
                    session = session,
                    syncStore = syncStore,
                    gateway = gateway,
                    networkState = network,
                    privacyGate = PrivacyGate({ false }, { false }),
                    subscriptions = mockk(relaxed = true),
                    likes = createLikedRepo(),
                    playlistRepository = playlists,
                    viewHistory = mockk(relaxed = true),
                    playlistHelper = YouTubePlaylistSyncHelper(syncStore, gateway, playlists),
                    neuroEngine = { mockk(relaxed = true) },
                    appScope = backgroundScope,
                    ioDispatcher = dispatcher,
                    retryBaseDelayMs = 0L,
                )

            syncStore.updateState { it.copy(lastSyncedAccountId = "acct_1") }
            manager.startObserving()
            advanceUntilIdle()

            manager.onVideoLikeStateChanged("offline_vid", liked = true)
            manager.onHistoryVideoRemoved("watched_vid_without_token")
            syncStore.putHistoryFeedbackTokens(mapOf("watched_with_token" to "tok_remove_me"))
            manager.onHistoryVideoRemoved("watched_with_token")
            awaitCondition { syncStore.currentState().pendingActions.size == 2 }

            // Still offline: actions remain queued
            assertThat(gateway.likedVideosSent).isEmpty()
            assertThat(syncStore.currentState().pendingActions).hasSize(2)

            // Network reconnects: pending queue flushes automatically
            network.onlineFlow.value = true
            awaitCondition { syncStore.currentState().pendingActions.isEmpty() }

            assertThat(gateway.likedVideosSent).containsExactly("offline_vid" to true)
            assertThat(gateway.feedbackTokensSent).containsExactly("tok_remove_me")
            assertThat(syncStore.currentState().pendingActions).isEmpty()
        }

    private suspend fun TestScope.awaitCondition(predicate: suspend () -> Boolean) {
        repeat(100) {
            advanceUntilIdle()
            if (predicate()) return
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                kotlinx.coroutines.delay(20)
            }
        }
        advanceUntilIdle()
    }

    private fun testVideo(id: String): Video =
        Video(
            id = id,
            title = "Video $id",
            channelName = "Chan",
            channelId = "UC_c",
            thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
            duration = 120,
            viewCount = 0L,
            uploadDate = "",
        )

    private class FakeSyncNetworkState(
        initialOnline: Boolean,
    ) : SyncNetworkState {
        val onlineFlow = MutableStateFlow(initialOnline)

        override fun isOnline(): Boolean = onlineFlow.value

        override fun observeOnline(): Flow<Boolean> = onlineFlow
    }

    private class FakeSyncGateway : YouTubeSyncGateway {
        var remoteSubs: List<Channel> = emptyList()
        var remoteLikes: List<Video> = emptyList()
        var remoteWatchLater: VideoPlaylistPage = VideoPlaylistPage()
        var remotePlaylists: List<RemoteAccountPlaylist> = emptyList()
        val playlistPages = mutableMapOf<String, VideoPlaylistPage>()
        var remoteHistory: List<AccountWatchHistoryEntry> = emptyList()

        val subscribedChannelsSent = mutableListOf<Pair<String, Boolean>>()
        val likedVideosSent = mutableListOf<Pair<String, Boolean>>()
        val watchLaterAddsSent = mutableListOf<String>()
        val createdPlaylists = mutableListOf<Pair<String, List<String>?>>()
        val feedbackTokensSent = mutableListOf<String>()

        override suspend fun subscribedChannels(continuation: String?) = Result.success(SubscribedChannelsPage(remoteSubs, null))

        override suspend fun likedVideos(continuation: String?) = Result.success(VideoPlaylistPage(videos = remoteLikes))

        override suspend fun watchLaterVideos(continuation: String?) = Result.success(remoteWatchLater)

        override suspend fun accountPlaylists(continuation: String?) = Result.success(AccountPlaylistsPage(remotePlaylists, null))

        override suspend fun accountPlaylistPage(
            playlistId: String,
            continuation: String?,
        ) = Result.success(playlistPages[playlistId] ?: VideoPlaylistPage())

        override suspend fun accountWatchHistory(continuation: String?) = Result.success(AccountWatchHistoryPage(remoteHistory, null))

        override suspend fun subscribeChannel(
            channelId: String,
            subscribe: Boolean,
        ): Result<Unit> {
            subscribedChannelsSent += channelId to subscribe
            return Result.success(Unit)
        }

        override suspend fun likeVideo(
            videoId: String,
            like: Boolean,
        ): Result<Unit> {
            likedVideosSent += videoId to like
            return Result.success(Unit)
        }

        override suspend fun dislikeVideo(videoId: String) = Result.success(Unit)

        override suspend fun likePlaylist(
            playlistId: String,
            like: Boolean,
        ) = Result.success(Unit)

        override suspend fun createPlaylist(
            title: String,
            isPrivate: Boolean,
            videoIds: List<String>?,
        ): Result<String> {
            createdPlaylists += title to videoIds
            return Result.success("PL_created_${createdPlaylists.size}")
        }

        override suspend fun addToPlaylist(
            playlistId: String,
            videoIds: List<String>,
        ): Result<Unit> {
            if (playlistId == "WL") watchLaterAddsSent += videoIds
            return Result.success(Unit)
        }

        override suspend fun removeFromPlaylist(
            playlistId: String,
            items: List<Pair<String, String>>,
        ) = Result.success(Unit)

        override suspend fun movePlaylistVideo(
            playlistId: String,
            setVideoId: String,
            successorSetVideoId: String?,
        ) = Result.success(Unit)

        override suspend fun updatePlaylistMetadata(
            playlistId: String,
            name: String?,
            description: String?,
            isPrivate: Boolean?,
        ) = Result.success(Unit)

        override suspend fun deletePlaylist(playlistId: String) = Result.success(Unit)

        override suspend fun removeFromWatchHistory(feedbackTokens: List<String>): Result<Unit> {
            feedbackTokensSent += feedbackTokens
            return Result.success(Unit)
        }
    }
}
