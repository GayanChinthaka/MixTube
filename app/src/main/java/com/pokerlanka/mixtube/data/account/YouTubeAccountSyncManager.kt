package com.pokerlanka.mixtube.data.account

import android.util.Log
import com.pokerlanka.mixtube.data.local.ChannelSubscription
import com.pokerlanka.mixtube.data.local.LikedVideoInfo
import com.pokerlanka.mixtube.data.local.LikedVideosRepository
import com.pokerlanka.mixtube.data.local.PlaylistRepository
import com.pokerlanka.mixtube.data.local.PrivacyGate
import com.pokerlanka.mixtube.data.local.SubscriptionRepository
import com.pokerlanka.mixtube.data.local.VideoHistoryEntry
import com.pokerlanka.mixtube.data.local.ViewHistory
import com.pokerlanka.mixtube.data.localmedia.LocalMediaIds
import com.pokerlanka.mixtube.data.recommendation.MixTubeNeuroEngine
import com.pokerlanka.mixtube.di.ApplicationScope
import com.pokerlanka.mixtube.di.NetworkIoDispatcher
import com.pokerlanka.mixtube.innertube.NotSignedInException
import com.pokerlanka.mixtube.utils.ThumbnailUrlResolver
import dagger.Lazy
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "YouTubeAccountSync"
private const val MAX_SUBSCRIPTION_PAGES = 40
private const val MAX_LIKED_PAGES = 50
private const val MAX_HISTORY_PAGES = 10
private const val MAX_ACTION_RETRIES = 3
private const val DEFAULT_RETRY_DELAY_MS = 1_000L
private const val WATCH_LATER_REMOTE_ID = "WL"
private const val PLAYLIST_OWNERSHIP_OWNED = "OWNED"
private const val PLAYLIST_OWNERSHIP_SAVED = "SAVED"

sealed interface YouTubeSyncStatus {
    data object Idle : YouTubeSyncStatus

    data object Syncing : YouTubeSyncStatus

    data class Success(
        val timestampEpochSec: Long,
    ) : YouTubeSyncStatus

    data class Error(
        val message: String?,
    ) : YouTubeSyncStatus
}

private enum class SyncCategory {
    SUBSCRIPTIONS,
    LIKED_VIDEOS,
    PLAYLISTS,
    WATCH_LATER,
    WATCH_HISTORY,
}

private data class PushedMutations(
    val subscribedIds: Set<String> = emptySet(),
    val likedVideoIds: Set<String> = emptySet(),
    val watchLaterVideoIds: Set<String> = emptySet(),
    val playlistVideoAdds: Map<String, Set<String>> = emptyMap(),
)

private sealed interface SyncOperation {
    val key: String

    data object FlushPendingQueue : SyncOperation {
        override val key: String = "flush"
    }

    data class FullSync(
        val force: Boolean,
    ) : SyncOperation {
        override val key: String = "full:$force"
    }

    data class CategorySync(
        val category: SyncCategory,
        val force: Boolean,
    ) : SyncOperation {
        override val key: String = "cat:${category.name}:$force"
    }

    data class SinglePlaylistSync(
        val localPlaylistId: String,
    ) : SyncOperation {
        override val key: String = "pl:$localPlaylistId"
    }
}

/**
 * Orchestrates MixTube's two-way YouTube account sync across subscriptions, liked videos, library
 * playlists, Watch Later, and watch history. All sync work runs serially off the main thread with
 * offline queueing, coalesced mutations, cooldown gating, and safe sign-out cleanup.
 */
@Singleton
class YouTubeAccountSyncManager internal constructor(
    private val session: YouTubeAccountSession,
    private val syncStore: YouTubeSyncStore,
    private val gateway: YouTubeSyncGateway,
    private val networkState: SyncNetworkState,
    private val privacyGate: PrivacyGate,
    private val subscriptions: SubscriptionRepository,
    private val likes: LikedVideosRepository,
    private val playlistRepository: PlaylistRepository,
    private val viewHistory: ViewHistory,
    private val playlistHelper: YouTubePlaylistSyncHelper,
    private val neuroEngine: Lazy<MixTubeNeuroEngine>,
    @ApplicationScope private val appScope: CoroutineScope,
    @NetworkIoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val retryBaseDelayMs: Long,
) {
    @Inject
    constructor(
        session: YouTubeAccountSession,
        syncStore: YouTubeSyncStore,
        gateway: YouTubeSyncGateway,
        networkState: SyncNetworkState,
        privacyGate: PrivacyGate,
        subscriptions: SubscriptionRepository,
        likes: LikedVideosRepository,
        playlistRepository: PlaylistRepository,
        viewHistory: ViewHistory,
        playlistHelper: YouTubePlaylistSyncHelper,
        neuroEngine: Lazy<MixTubeNeuroEngine>,
        @ApplicationScope appScope: CoroutineScope,
        @NetworkIoDispatcher ioDispatcher: CoroutineDispatcher,
    ) : this(
        session = session,
        syncStore = syncStore,
        gateway = gateway,
        networkState = networkState,
        privacyGate = privacyGate,
        subscriptions = subscriptions,
        likes = likes,
        playlistRepository = playlistRepository,
        viewHistory = viewHistory,
        playlistHelper = playlistHelper,
        neuroEngine = neuroEngine,
        appScope = appScope,
        ioDispatcher = ioDispatcher,
        retryBaseDelayMs = DEFAULT_RETRY_DELAY_MS,
    )

    private val started = AtomicBoolean(false)
    private val syncMutex = Mutex()
    private val syncChannel = Channel<SyncOperation>(Channel.UNLIMITED)
    private val queueLock = Any()
    private val queuedKeys = HashSet<String>()
    private val lastCategorySyncMs = ConcurrentHashMap<SyncCategory, Long>()
    private val playlistsBeingModified = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var accountGeneration: Long = 0L

    @Volatile
    private var currentSyncJob: Job? = null

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _syncStatus = MutableStateFlow<YouTubeSyncStatus>(YouTubeSyncStatus.Idle)
    val syncStatus: StateFlow<YouTubeSyncStatus> = _syncStatus.asStateFlow()

    val autoSyncEnabled: StateFlow<Boolean> =
        syncStore.autoSyncEnabled.stateIn(appScope, SharingStarted.WhileSubscribed(5_000), true)

    val lastFullSyncEpochSec: StateFlow<Long> =
        syncStore.lastFullSyncEpochSec.stateIn(appScope, SharingStarted.WhileSubscribed(5_000), 0L)

    val pendingCount: StateFlow<Int> =
        syncStore.pendingCount.stateIn(appScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Starts the serial sync worker plus sign-in and reconnect observers once per process. */
    fun startObserving() {
        if (!started.compareAndSet(false, true)) return

        appScope.launch(ioDispatcher) {
            for (op in syncChannel) {
                synchronized(queueLock) { queuedKeys.remove(op.key) }
                val job =
                    appScope.launch(ioDispatcher) {
                        executeOperation(op)
                    }
                currentSyncJob = job
                job.join()
                if (currentSyncJob === job) currentSyncJob = null
            }
        }

        appScope.launch(ioDispatcher) {
            var initialized = false
            var wasSignedIn = false
            session.account
                .map { it?.let(YouTubeSyncPolicy::accountIdentityKey) }
                .distinctUntilChanged()
                .collect { accountKey ->
                    val isSignedIn = accountKey != null
                    if (initialized && !wasSignedIn && isSignedIn) {
                        tryAutoSync(forceAfterLogin = true)
                    }
                    initialized = true
                    wasSignedIn = isSignedIn
                }
        }

        appScope.launch(ioDispatcher) {
            networkState
                .observeOnline()
                .drop(1)
                .filter { it }
                .collect {
                    if (isActiveAndEnabled() && syncStore.currentState().pendingActions.isNotEmpty()) {
                        enqueueOp(SyncOperation.FlushPendingQueue)
                    }
                }
        }
    }

    suspend fun setAutoSyncEnabled(enabled: Boolean) {
        syncStore.setAutoSyncEnabled(enabled)
        if (enabled && isSignedIn()) {
            tryAutoSync(forceAfterLogin = false)
        }
    }

    fun tryAutoSync(forceAfterLogin: Boolean = false) {
        enqueueOp(SyncOperation.FullSync(force = forceAfterLogin))
    }

    fun performFullSync() {
        enqueueOp(SyncOperation.FullSync(force = true))
    }

    suspend fun performFullSyncSuspend(): Result<Unit> =
        withContext(ioDispatcher) {
            runCatching {
                val job =
                    appScope.launch(ioDispatcher) {
                        executeFullSync(force = true)
                    }
                currentSyncJob = job
                job.join()
                if (currentSyncJob === job) currentSyncJob = null
                val status = _syncStatus.value
                if (status is YouTubeSyncStatus.Error) {
                    throw IllegalStateException(status.message ?: "Sync failed")
                }
            }
        }

    fun trySyncSubscriptions(force: Boolean = false) = enqueueOp(SyncOperation.CategorySync(SyncCategory.SUBSCRIPTIONS, force))

    fun trySyncLikedVideos(force: Boolean = false) = enqueueOp(SyncOperation.CategorySync(SyncCategory.LIKED_VIDEOS, force))

    fun trySyncPlaylists(force: Boolean = false) = enqueueOp(SyncOperation.CategorySync(SyncCategory.PLAYLISTS, force))

    fun syncSinglePlaylist(localPlaylistId: String) {
        if (localPlaylistId == PlaylistRepository.WATCH_LATER_ID) {
            trySyncWatchLater(force = true)
            return
        }
        if (localPlaylistId == PlaylistRepository.SAVED_SHORTS_ID) return
        enqueueOp(SyncOperation.SinglePlaylistSync(localPlaylistId))
    }

    fun trySyncWatchLater(force: Boolean = false) = enqueueOp(SyncOperation.CategorySync(SyncCategory.WATCH_LATER, force))

    fun trySyncWatchHistory(force: Boolean = false) = enqueueOp(SyncOperation.CategorySync(SyncCategory.WATCH_HISTORY, force))

    fun onSubscriptionChanged(
        channelId: String,
        subscribed: Boolean,
    ) {
        if (channelId.isBlank()) return
        queueMutation {
            syncStore.enqueue(
                PendingSyncAction(
                    type = SyncActionType.SUBSCRIBE,
                    itemId = channelId,
                    action = if (subscribed) SyncActionValue.ADD else SyncActionValue.REMOVE,
                ),
            )
        }
    }

    fun onVideoLikeStateChanged(
        videoId: String,
        liked: Boolean,
    ) {
        if (videoId.isBlank() || LocalMediaIds.isLocal(videoId)) return
        queueMutation {
            syncStore.enqueue(
                PendingSyncAction(
                    type = SyncActionType.LIKE_VIDEO,
                    itemId = videoId,
                    action = if (liked) SyncActionValue.ADD else SyncActionValue.REMOVE,
                ),
            )
        }
    }

    fun onVideoDislikeStateChanged(
        videoId: String,
        disliked: Boolean,
    ) {
        if (videoId.isBlank() || LocalMediaIds.isLocal(videoId)) return
        queueMutation {
            syncStore.enqueue(
                PendingSyncAction(
                    type = if (disliked) SyncActionType.DISLIKE_VIDEO else SyncActionType.LIKE_VIDEO,
                    itemId = videoId,
                    action = if (disliked) SyncActionValue.ADD else SyncActionValue.REMOVE,
                ),
            )
        }
    }

    fun onWatchLaterChanged(
        videoId: String,
        added: Boolean,
    ) {
        if (videoId.isBlank() || LocalMediaIds.isLocal(videoId)) return
        queueMutation {
            val cachedSetId = if (added) null else syncStore.currentState().setVideoIds[WATCH_LATER_REMOTE_ID]?.get(videoId)
            syncStore.enqueue(
                PendingSyncAction(
                    type = SyncActionType.ADD_TO_WATCH_LATER,
                    itemId = videoId,
                    action = if (added) SyncActionValue.ADD else SyncActionValue.REMOVE,
                    setVideoId = cachedSetId,
                ),
            )
        }
    }

    fun onPlaylistCreated(
        localPlaylistId: String,
        name: String,
        isPrivate: Boolean,
        syncWithYouTube: Boolean,
    ) {
        appScope.launch(ioDispatcher) {
            if (!syncWithYouTube) {
                syncStore.markPlaylistLocalOnly(localPlaylistId, localOnly = true)
                return@launch
            }
            syncStore.markPlaylistLocalOnly(localPlaylistId, localOnly = false)
            if (!isActiveAndEnabled()) return@launch
            syncStore.enqueue(
                PendingSyncAction(
                    type = SyncActionType.CREATE_PLAYLIST,
                    itemId = localPlaylistId,
                    action = SyncActionValue.ADD,
                    name = name,
                    isPrivate = isPrivate,
                ),
            )
            if (networkState.isOnline()) enqueueOp(SyncOperation.FlushPendingQueue)
        }
    }

    fun onPlaylistMetadataUpdated(
        localPlaylistId: String,
        name: String,
        description: String?,
        isPrivate: Boolean?,
    ) {
        if (isFixedLocalPlaylist(localPlaylistId)) return
        queueMutation { state ->
            if (localPlaylistId in state.localOnlyPlaylistIds) return@queueMutation
            syncStore.enqueue(
                PendingSyncAction(
                    type = SyncActionType.UPDATE_PLAYLIST_METADATA,
                    itemId = localPlaylistId,
                    action = SyncActionValue.ADD,
                    name = name,
                    description = description,
                    isPrivate = isPrivate,
                ),
            )
        }
    }

    fun onPlaylistDeleted(
        localPlaylistId: String,
        isUserCreated: Boolean,
    ) {
        if (isFixedLocalPlaylist(localPlaylistId)) return
        appScope.launch(ioDispatcher) {
            val state = syncStore.currentState()
            val remoteId = state.playlistRemoteIds[localPlaylistId] ?: localPlaylistId.takeIf { it.startsWith("PL") }
            val wasLocalOnly = localPlaylistId in state.localOnlyPlaylistIds
            val cancelledCreate = syncStore.cancelPendingForDeletedPlaylist(localPlaylistId, remoteId)
            syncStore.updateState { it.copy(syncedPlaylistIds = it.syncedPlaylistIds - localPlaylistId) }

            if (wasLocalOnly || cancelledCreate || remoteId == null || !isActiveAndEnabled()) return@launch
            syncStore.enqueue(
                PendingSyncAction(
                    type = SyncActionType.DELETE_PLAYLIST,
                    itemId = localPlaylistId,
                    action = SyncActionValue.REMOVE,
                    secondaryId = remoteId,
                    name = if (isUserCreated) PLAYLIST_OWNERSHIP_OWNED else PLAYLIST_OWNERSHIP_SAVED,
                ),
            )
            if (networkState.isOnline()) enqueueOp(SyncOperation.FlushPendingQueue)
        }
    }

    fun onPlaylistVideosAdded(
        localPlaylistId: String,
        videoIds: List<String>,
    ) {
        val remoteCapableIds = videoIds.filter { it.isNotBlank() && !LocalMediaIds.isLocal(it) }.distinct()
        if (remoteCapableIds.isEmpty()) return
        if (localPlaylistId == PlaylistRepository.WATCH_LATER_ID) {
            remoteCapableIds.forEach { onWatchLaterChanged(it, added = true) }
            return
        }
        if (localPlaylistId == PlaylistRepository.SAVED_SHORTS_ID) return

        playlistsBeingModified.add(localPlaylistId)
        queueMutation { state ->
            try {
                if (localPlaylistId in state.localOnlyPlaylistIds) return@queueMutation
                remoteCapableIds.forEach { videoId ->
                    syncStore.enqueue(
                        PendingSyncAction(
                            type = SyncActionType.ADD_TO_PLAYLIST,
                            itemId = localPlaylistId,
                            secondaryId = videoId,
                            action = SyncActionValue.ADD,
                        ),
                    )
                }
            } finally {
                playlistsBeingModified.remove(localPlaylistId)
            }
        }
    }

    fun onPlaylistVideosRemoved(
        localPlaylistId: String,
        videoIds: List<String>,
    ) {
        val remoteCapableIds = videoIds.filter { it.isNotBlank() && !LocalMediaIds.isLocal(it) }.distinct()
        if (remoteCapableIds.isEmpty()) return
        if (localPlaylistId == PlaylistRepository.WATCH_LATER_ID) {
            remoteCapableIds.forEach { onWatchLaterChanged(it, added = false) }
            return
        }
        if (localPlaylistId == PlaylistRepository.SAVED_SHORTS_ID) return

        playlistsBeingModified.add(localPlaylistId)
        queueMutation { state ->
            try {
                if (localPlaylistId in state.localOnlyPlaylistIds) return@queueMutation
                val targetRemoteId = state.playlistRemoteIds[localPlaylistId] ?: localPlaylistId
                val setIds = state.setVideoIds[targetRemoteId].orEmpty()
                remoteCapableIds.forEach { videoId ->
                    syncStore.enqueue(
                        PendingSyncAction(
                            type = SyncActionType.ADD_TO_PLAYLIST,
                            itemId = localPlaylistId,
                            secondaryId = videoId,
                            action = SyncActionValue.REMOVE,
                            setVideoId = setIds[videoId],
                        ),
                    )
                }
            } finally {
                playlistsBeingModified.remove(localPlaylistId)
            }
        }
    }

    fun onPlaylistVideoMoved(
        localPlaylistId: String,
        movedVideoId: String,
        successorVideoId: String?,
    ) {
        if (LocalMediaIds.isLocal(movedVideoId) || localPlaylistId == PlaylistRepository.SAVED_SHORTS_ID) return
        playlistsBeingModified.add(localPlaylistId)
        queueMutation { state ->
            try {
                if (localPlaylistId in state.localOnlyPlaylistIds) return@queueMutation
                val targetRemoteId =
                    when (localPlaylistId) {
                        PlaylistRepository.WATCH_LATER_ID -> WATCH_LATER_REMOTE_ID
                        else -> state.playlistRemoteIds[localPlaylistId] ?: localPlaylistId
                    }
                val setIds = state.setVideoIds[targetRemoteId].orEmpty()
                val movedSetId = setIds[movedVideoId]
                val successorSetId = successorVideoId?.let { setIds[it] }
                syncStore.enqueue(
                    PendingSyncAction(
                        type = SyncActionType.MOVE_PLAYLIST_VIDEO,
                        itemId = localPlaylistId,
                        secondaryId = movedVideoId,
                        action = SyncActionValue.ADD,
                        setVideoId = movedSetId,
                        successorSetVideoId = successorSetId,
                    ),
                )
            } finally {
                playlistsBeingModified.remove(localPlaylistId)
            }
        }
    }

    fun onExternalPlaylistSaved(
        remotePlaylistId: String,
        saved: Boolean,
    ) {
        val rawId = remotePlaylistId.removePrefix("VL").trim()
        if (rawId.isBlank() || isFixedLocalPlaylist(rawId)) return
        queueMutation {
            syncStore.updateState { latest ->
                latest.copy(
                    playlistRemoteIds =
                        if (saved) {
                            latest.playlistRemoteIds + (rawId to rawId)
                        } else {
                            latest.playlistRemoteIds - rawId
                        },
                    syncedPlaylistIds =
                        if (saved) latest.syncedPlaylistIds + rawId else latest.syncedPlaylistIds - rawId,
                )
            }
            syncStore.enqueue(
                PendingSyncAction(
                    type = SyncActionType.LIKE_PLAYLIST,
                    itemId = rawId,
                    action = if (saved) SyncActionValue.ADD else SyncActionValue.REMOVE,
                ),
            )
        }
    }

    fun onHistoryVideoRemoved(videoId: String) {
        if (videoId.isBlank() || LocalMediaIds.isLocal(videoId)) return
        queueMutation { state ->
            val token = state.historyFeedbackTokens[videoId] ?: return@queueMutation
            syncStore.enqueue(
                PendingSyncAction(
                    type = SyncActionType.REMOVE_HISTORY_VIDEO,
                    itemId = videoId,
                    action = SyncActionValue.REMOVE,
                    feedbackToken = token,
                ),
            )
        }
    }

    suspend fun logout(clearSyncedData: Boolean) {
        withContext(ioDispatcher) {
            accountGeneration++
            currentSyncJob?.cancelAndJoin()
            currentSyncJob = null

            syncMutex.withLock {
                lastCategorySyncMs.clear()
                playlistsBeingModified.clear()
                val state = syncStore.currentState()

                if (clearSyncedData) {
                    subscriptions.clearSyncedSubscriptions(state.syncedSubscriptionIds)
                    likes.clearLikes(state.syncedLikedVideoIds)
                    playlistRepository.removeVideosFromPlaylist(
                        PlaylistRepository.WATCH_LATER_ID,
                        state.syncedWatchLaterVideoIds.filterNot(LocalMediaIds::isLocal),
                    )
                    state.syncedPlaylistIds.forEach { playlistId ->
                        if (
                            playlistId !in state.localOnlyPlaylistIds &&
                            !isFixedLocalPlaylist(playlistId)
                        ) {
                            val videos = playlistRepository.getPlaylistVideoIdsSnapshot(playlistId)
                            if (videos.none(LocalMediaIds::isLocal)) {
                                playlistRepository.deletePlaylist(playlistId)
                            }
                        }
                    }
                    if (state.syncedHistoryVideoIds.isNotEmpty()) {
                        viewHistory.removeUnplayedEntries(state.syncedHistoryVideoIds)
                    }
                }

                syncStore.clearAccountSyncState(keepAutoSyncSetting = true)
                session.signOut()
                _isSyncing.value = false
                _syncStatus.value = YouTubeSyncStatus.Idle
            }
        }
    }

    private fun queueMutation(block: suspend (YouTubeSyncPersistedState) -> Unit) {
        appScope.launch(ioDispatcher) {
            if (!isActiveAndEnabled()) return@launch
            val state = syncStore.currentState()
            block(state)
            if (networkState.isOnline()) {
                enqueueOp(SyncOperation.FlushPendingQueue)
            }
        }
    }

    private fun enqueueOp(op: SyncOperation) {
        val added = synchronized(queueLock) { queuedKeys.add(op.key) }
        if (added) {
            syncChannel.trySend(op)
        }
    }

    private suspend fun executeOperation(op: SyncOperation) {
        when (op) {
            is SyncOperation.FlushPendingQueue -> {
                syncMutex.withLock {
                    if (!canSync()) return@withLock
                    val account = session.current() ?: return@withLock
                    val generation = accountGeneration
                    prepareAccountSessionLocked(account)
                    if (!isStale(generation)) {
                        processPendingQueueLocked(generation)
                    }
                }
            }

            is SyncOperation.FullSync -> {
                executeFullSync(op.force)
            }

            is SyncOperation.CategorySync -> {
                executeCategorySync(op.category, op.force)
            }

            is SyncOperation.SinglePlaylistSync -> {
                syncMutex.withLock {
                    if (!canSync()) return@withLock
                    val account = session.current() ?: return@withLock
                    val generation = accountGeneration
                    prepareAccountSessionLocked(account)
                    if (!isStale(generation)) {
                        processPendingQueueLocked(generation)
                        playlistHelper.syncSinglePlaylist(op.localPlaylistId) { isStale(generation) }
                    }
                }
            }
        }
    }

    private suspend fun executeFullSync(force: Boolean) {
        syncMutex.withLock {
            if (!canSync(requireOnline = true)) return@withLock
            val account = session.current() ?: return@withLock
            val generation = accountGeneration
            prepareAccountSessionLocked(account)

            val state = syncStore.currentState()
            val nowSec = System.currentTimeMillis() / 1_000L
            if (!force && !YouTubeSyncPolicy.hasCooldownElapsed(state.lastFullSyncEpochSec, nowSec)) {
                if (state.pendingActions.isNotEmpty() && !isStale(generation)) {
                    processPendingQueueLocked(generation)
                }
                return@withLock
            }

            _isSyncing.value = true
            _syncStatus.value = YouTubeSyncStatus.Syncing
            try {
                val pushed = processPendingQueueLocked(generation)
                if (!isStale(generation)) syncSubscriptionsLocked(generation, pushed.subscribedIds)
                if (!isStale(generation)) syncLikedVideosLocked(generation, pushed.likedVideoIds)
                if (!isStale(generation)) {
                    playlistHelper.syncAllPlaylists(
                        playlistsBeingModified = playlistsBeingModified,
                        recentlyAddedByPlaylist = pushed.playlistVideoAdds,
                    ) { isStale(generation) }
                }
                if (!isStale(generation)) {
                    playlistHelper.syncWatchLater(recentlyAddedIds = pushed.watchLaterVideoIds) {
                        isStale(generation)
                    }
                }
                if (!isStale(generation)) syncWatchHistoryLocked(generation)

                if (!isStale(generation)) {
                    val doneSec = System.currentTimeMillis() / 1_000L
                    syncStore.updateState { it.copy(lastFullSyncEpochSec = doneSec) }
                    val nowMs = System.currentTimeMillis()
                    SyncCategory.entries.forEach { lastCategorySyncMs[it] = nowMs }
                    _syncStatus.value = YouTubeSyncStatus.Success(doneSec)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Full sync failed: ${e::class.simpleName}")
                if (!isStale(generation)) {
                    _syncStatus.value = YouTubeSyncStatus.Error(e.message)
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }

    private suspend fun executeCategorySync(
        category: SyncCategory,
        force: Boolean,
    ) {
        syncMutex.withLock {
            if (!canSync(requireOnline = true)) return@withLock
            val account = session.current() ?: return@withLock
            val generation = accountGeneration
            prepareAccountSessionLocked(account)

            val nowMs = System.currentTimeMillis()
            val lastMs = lastCategorySyncMs[category] ?: 0L
            if (!force && nowMs - lastMs < YouTubeSyncPolicy.CATEGORY_SYNC_COOLDOWN_MS) {
                if (syncStore.currentState().pendingActions.isNotEmpty()) {
                    processPendingQueueLocked(generation)
                }
                return@withLock
            }

            _isSyncing.value = true
            try {
                val pushed = processPendingQueueLocked(generation)
                if (!isStale(generation)) {
                    when (category) {
                        SyncCategory.SUBSCRIPTIONS -> {
                            syncSubscriptionsLocked(generation, pushed.subscribedIds)
                        }

                        SyncCategory.LIKED_VIDEOS -> {
                            syncLikedVideosLocked(generation, pushed.likedVideoIds)
                        }

                        SyncCategory.PLAYLISTS -> {
                            playlistHelper.syncAllPlaylists(
                                playlistsBeingModified = playlistsBeingModified,
                                recentlyAddedByPlaylist = pushed.playlistVideoAdds,
                            ) { isStale(generation) }
                        }

                        SyncCategory.WATCH_LATER -> {
                            playlistHelper.syncWatchLater(recentlyAddedIds = pushed.watchLaterVideoIds) {
                                isStale(generation)
                            }
                        }

                        SyncCategory.WATCH_HISTORY -> {
                            syncWatchHistoryLocked(generation)
                        }
                    }
                    if (!isStale(generation)) {
                        lastCategorySyncMs[category] = System.currentTimeMillis()
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Category sync ${category.name} failed: ${e::class.simpleName}")
            } finally {
                _isSyncing.value = false
            }
        }
    }

    private suspend fun prepareAccountSessionLocked(account: YouTubeAccount) {
        val accountKey = YouTubeSyncPolicy.accountIdentityKey(account)
        val state = syncStore.currentState()
        when {
            YouTubeSyncPolicy.isAccountSwitch(state.lastSyncedAccountId, accountKey) -> {
                lastCategorySyncMs.clear()
                syncStore.updateState { current ->
                    current.copy(
                        lastSyncedAccountId = accountKey,
                        lastFullSyncEpochSec = 0L,
                        pendingActions = emptyList(),
                        playlistRemoteIds = emptyMap(),
                        setVideoIds = emptyMap(),
                        syncedSubscriptionIds = emptySet(),
                        syncedLikedVideoIds = emptySet(),
                        syncedWatchLaterVideoIds = emptySet(),
                        syncedPlaylistIds = emptySet(),
                        syncedHistoryVideoIds = emptySet(),
                        historyFeedbackTokens = emptyMap(),
                    )
                }
            }

            YouTubeSyncPolicy.shouldMergePreLoginLibrary(state.lastSyncedAccountId, accountKey) -> {
                seedPreLoginLibraryLocked(state, accountKey)
            }
        }
    }

    private suspend fun seedPreLoginLibraryLocked(
        state: YouTubeSyncPersistedState,
        accountKey: String,
    ) {
        val actions = mutableListOf<PendingSyncAction>()
        val now = System.currentTimeMillis()

        subscriptions.getAllSubscriptionIds().forEach { channelId ->
            actions += PendingSyncAction(type = SyncActionType.SUBSCRIBE, itemId = channelId, action = SyncActionValue.ADD, timestamp = now)
        }
        likes.getAllLikedIds().filterNot(LocalMediaIds::isLocal).forEach { videoId ->
            actions += PendingSyncAction(type = SyncActionType.LIKE_VIDEO, itemId = videoId, action = SyncActionValue.ADD, timestamp = now)
        }
        playlistRepository
            .getPlaylistVideoIdsSnapshot(PlaylistRepository.WATCH_LATER_ID)
            .filterNot(LocalMediaIds::isLocal)
            .forEach { videoId ->
                actions +=
                    PendingSyncAction(
                        type = SyncActionType.ADD_TO_WATCH_LATER,
                        itemId = videoId,
                        action = SyncActionValue.ADD,
                        timestamp = now,
                    )
            }

        val existingRemoteNames =
            runCatching {
                collectPages(10) { cont -> gateway.accountPlaylists(cont).getOrThrow().let { it.playlists to it.continuation } }
            }.getOrDefault(emptyList())
                .filter { it.isOwned }
                .associateBy { it.title }

        val linkedMappings = linkedMapOf<String, String>()
        playlistRepository
            .getAllPlaylistsSnapshot()
            .filter {
                it.isUserCreated &&
                    !isFixedLocalPlaylist(it.id) &&
                    it.id !in state.localOnlyPlaylistIds &&
                    it.id !in state.playlistRemoteIds
            }.forEach { playlist ->
                val matchedRemote = existingRemoteNames[playlist.name]
                if (matchedRemote != null) {
                    linkedMappings[playlist.id] = matchedRemote.id
                    playlistRepository
                        .getPlaylistVideoIdsSnapshot(playlist.id)
                        .filterNot(LocalMediaIds::isLocal)
                        .forEach { videoId ->
                            actions +=
                                PendingSyncAction(
                                    type = SyncActionType.ADD_TO_PLAYLIST,
                                    itemId = playlist.id,
                                    secondaryId = videoId,
                                    action = SyncActionValue.ADD,
                                    timestamp = now,
                                )
                        }
                } else {
                    actions +=
                        PendingSyncAction(
                            type = SyncActionType.CREATE_PLAYLIST,
                            itemId = playlist.id,
                            action = SyncActionValue.ADD,
                            name = playlist.name,
                            isPrivate = playlist.isPrivate,
                            timestamp = now,
                        )
                }
            }

        syncStore.enqueueAllIfAbsent(actions)
        syncStore.updateState { current ->
            current.copy(
                lastSyncedAccountId = accountKey,
                lastFullSyncEpochSec = 0L,
                playlistRemoteIds = current.playlistRemoteIds + linkedMappings,
            )
        }
    }

    private suspend fun processPendingQueueLocked(generation: Long): PushedMutations {
        val snapshot = YouTubeSyncPolicy.sortPendingForExecution(syncStore.currentState().pendingActions)
        if (snapshot.isEmpty() || !networkState.isOnline()) return PushedMutations()

        val pushedSubs = linkedSetOf<String>()
        val pushedLikes = linkedSetOf<String>()
        val pushedWatchLater = linkedSetOf<String>()
        val pushedPlaylistVideos = linkedMapOf<String, MutableSet<String>>()

        for (action in snapshot) {
            if (isStale(generation) || !isActiveAndEnabled() || !networkState.isOnline()) break
            val result =
                executeWithRetry {
                    executePendingAction(action)
                }
            if (result.isSuccess) {
                syncStore.removeIfMatching(action)
                if (action.action == SyncActionValue.ADD) {
                    when (action.type) {
                        SyncActionType.SUBSCRIBE -> {
                            pushedSubs += action.itemId
                        }

                        SyncActionType.LIKE_VIDEO -> {
                            pushedLikes += action.itemId
                        }

                        SyncActionType.ADD_TO_WATCH_LATER -> {
                            pushedWatchLater += action.itemId
                        }

                        SyncActionType.ADD_TO_PLAYLIST -> {
                            action.secondaryId?.let { videoId ->
                                pushedPlaylistVideos.getOrPut(action.itemId) { linkedSetOf() }.add(videoId)
                            }
                        }

                        else -> {
                            Unit
                        }
                    }
                }
            } else {
                val err = result.exceptionOrNull()
                if (err is NotSignedInException) break
                Log.w(TAG, "Pending action ${action.type} failed for ${action.itemId}: ${err?.message}")
                syncStore.incrementRetry(action, MAX_ACTION_RETRIES)
            }
        }
        return PushedMutations(
            subscribedIds = pushedSubs,
            likedVideoIds = pushedLikes,
            watchLaterVideoIds = pushedWatchLater,
            playlistVideoAdds = pushedPlaylistVideos,
        )
    }

    private suspend fun executePendingAction(action: PendingSyncAction): Result<Unit> =
        when (action.type) {
            SyncActionType.SUBSCRIBE -> {
                gateway.subscribeChannel(action.itemId, action.action == SyncActionValue.ADD)
            }

            SyncActionType.LIKE_VIDEO -> {
                gateway.likeVideo(action.itemId, action.action == SyncActionValue.ADD)
            }

            SyncActionType.DISLIKE_VIDEO -> {
                gateway.dislikeVideo(action.itemId)
            }

            SyncActionType.LIKE_PLAYLIST -> {
                gateway.likePlaylist(action.itemId, action.action == SyncActionValue.ADD)
            }

            SyncActionType.ADD_TO_WATCH_LATER -> {
                executePlaylistItemAction(WATCH_LATER_REMOTE_ID, action.itemId, action)
            }

            SyncActionType.CREATE_PLAYLIST -> {
                executeCreatePlaylistAction(action)
            }

            SyncActionType.RENAME_PLAYLIST,
            SyncActionType.UPDATE_PLAYLIST_METADATA,
            -> {
                val remoteId = resolveRemotePlaylistId(action.itemId) ?: return Result.success(Unit)
                gateway.updatePlaylistMetadata(remoteId, action.name, action.description, action.isPrivate)
            }

            SyncActionType.DELETE_PLAYLIST -> {
                val remoteId = action.secondaryId ?: resolveRemotePlaylistId(action.itemId) ?: return Result.success(Unit)
                if (action.name == PLAYLIST_OWNERSHIP_SAVED) {
                    gateway.likePlaylist(remoteId, like = false)
                } else {
                    gateway.deletePlaylist(remoteId)
                }
            }

            SyncActionType.ADD_TO_PLAYLIST -> {
                val videoId = action.secondaryId ?: return Result.success(Unit)
                val remoteId = resolveRemotePlaylistId(action.itemId) ?: return Result.success(Unit)
                executePlaylistItemAction(remoteId, videoId, action)
            }

            SyncActionType.MOVE_PLAYLIST_VIDEO -> {
                val videoId = action.secondaryId ?: return Result.success(Unit)
                val remoteId =
                    when (action.itemId) {
                        PlaylistRepository.WATCH_LATER_ID -> WATCH_LATER_REMOTE_ID
                        else -> resolveRemotePlaylistId(action.itemId) ?: return Result.success(Unit)
                    }
                val movedSetId =
                    action.setVideoId
                        ?: syncStore.currentState().setVideoIds[remoteId]?.get(videoId)
                        ?: playlistHelper.findRemoteSetVideoId(remoteId, videoId)
                        ?: return Result.success(Unit)
                gateway.movePlaylistVideo(remoteId, movedSetId, action.successorSetVideoId)
            }

            SyncActionType.REMOVE_HISTORY_VIDEO -> {
                val token =
                    action.feedbackToken
                        ?: syncStore.currentState().historyFeedbackTokens[action.itemId]
                        ?: return Result.success(Unit)
                gateway.removeFromWatchHistory(listOf(token))
            }
        }

    private suspend fun executeCreatePlaylistAction(action: PendingSyncAction): Result<Unit> {
        val state = syncStore.currentState()
        val existingRemote = state.playlistRemoteIds[action.itemId]
        if (existingRemote != null) return Result.success(Unit)
        val playlist = playlistRepository.getPlaylistEntity(action.itemId) ?: return Result.success(Unit)
        val removedIds =
            state.pendingActions
                .filter {
                    it.type == SyncActionType.ADD_TO_PLAYLIST &&
                        it.itemId == action.itemId &&
                        it.action == SyncActionValue.REMOVE &&
                        it.timestamp >= action.timestamp
                }.mapNotNullTo(HashSet()) { it.secondaryId }
        val initialVideoIds =
            playlistRepository
                .getPlaylistVideoIdsSnapshot(action.itemId)
                .filter { !LocalMediaIds.isLocal(it) && it !in removedIds }

        val createResult =
            gateway.createPlaylist(
                title = action.name ?: playlist.name,
                isPrivate = action.isPrivate ?: playlist.isPrivate,
                videoIds = initialVideoIds.takeIf { it.isNotEmpty() },
            )
        val createdRemoteId = createResult.getOrNull() ?: return Result.failure(createResult.exceptionOrNull()!!)

        if (playlist.description.isNotBlank()) {
            gateway.updatePlaylistMetadata(createdRemoteId, name = null, description = playlist.description, isPrivate = null)
        }

        val initialSet = initialVideoIds.toSet()
        syncStore.updateState { current ->
            val prunedActions =
                current.pendingActions.filterNot { pending ->
                    pending.type == SyncActionType.ADD_TO_PLAYLIST &&
                        pending.itemId == action.itemId &&
                        pending.action == SyncActionValue.ADD &&
                        pending.secondaryId in initialSet &&
                        pending.timestamp <= action.timestamp
                }
            current.copy(
                pendingActions = prunedActions,
                playlistRemoteIds = current.playlistRemoteIds + (action.itemId to createdRemoteId),
            )
        }
        return Result.success(Unit)
    }

    private suspend fun executePlaylistItemAction(
        remotePlaylistId: String,
        videoId: String,
        action: PendingSyncAction,
    ): Result<Unit> =
        if (action.action == SyncActionValue.ADD) {
            gateway.addToPlaylist(remotePlaylistId, listOf(videoId))
        } else {
            val setId =
                action.setVideoId
                    ?: syncStore.currentState().setVideoIds[remotePlaylistId]?.get(videoId)
                    ?: playlistHelper.findRemoteSetVideoId(remotePlaylistId, videoId)
            if (setId == null) {
                Result.success(Unit)
            } else {
                gateway.removeFromPlaylist(remotePlaylistId, listOf(videoId to setId)).also { res ->
                    if (res.isSuccess) syncStore.removeSetVideoId(remotePlaylistId, videoId)
                }
            }
        }

    private suspend fun syncSubscriptionsLocked(
        generation: Long,
        recentlySubscribedIds: Set<String> = emptySet(),
    ) {
        val remoteChannels =
            collectPages(MAX_SUBSCRIPTION_PAGES) { continuation ->
                gateway.subscribedChannels(continuation).getOrThrow().let { it.channels to it.continuation }
            }.distinctBy { it.id }
        if (isStale(generation)) return

        val state = syncStore.currentState()
        val pendingAddIds =
            state.pendingActions
                .filter { it.type == SyncActionType.SUBSCRIBE && it.action == SyncActionValue.ADD }
                .mapTo(HashSet()) { it.itemId } + recentlySubscribedIds
        val pendingRemoveIds =
            state.pendingActions
                .filter { it.type == SyncActionType.SUBSCRIBE && it.action == SyncActionValue.REMOVE }
                .mapTo(HashSet()) { it.itemId }

        val localIds = subscriptions.getAllSubscriptionIds()
        val allowCleanup = YouTubeSyncPolicy.shouldCleanupMissingLocalItems(remoteChannels.size, localIds.size)
        val now = System.currentTimeMillis()
        val remoteSubs =
            remoteChannels.mapIndexed { index, ch ->
                ChannelSubscription(
                    channelId = ch.id,
                    channelName = ch.name,
                    channelThumbnail = ch.thumbnailUrl,
                    subscribedAt = now - index,
                )
            }

        val reconciled =
            subscriptions.reconcileSubscriptions(
                remoteChannels = remoteSubs,
                skipAddIds = pendingRemoveIds,
                skipRemoveIds = pendingAddIds,
                allowRemoveMissing = allowCleanup,
            )

        syncStore.updateState { latest ->
            latest.copy(
                syncedSubscriptionIds = (latest.syncedSubscriptionIds + reconciled.addedIds) - reconciled.removedIds,
            )
        }

        if (reconciled.addedIds.isNotEmpty()) {
            val addedNames =
                remoteChannels
                    .filter { it.id in reconciled.addedIds && it.name.isNotBlank() }
                    .map { it.name }
            if (addedNames.isNotEmpty()) {
                runCatching { neuroEngine.get().bootstrapFromSubscriptions(addedNames) }
            }
        }
    }

    private suspend fun syncLikedVideosLocked(
        generation: Long,
        recentlyLikedIds: Set<String> = emptySet(),
    ) {
        val remoteVideos =
            collectPages(MAX_LIKED_PAGES) { continuation ->
                gateway.likedVideos(continuation).getOrThrow().let { it.videos to it.continuation }
            }.distinctBy { it.id }
        if (isStale(generation)) return

        val state = syncStore.currentState()
        val pendingAddIds =
            state.pendingActions
                .filter { it.type == SyncActionType.LIKE_VIDEO && it.action == SyncActionValue.ADD }
                .mapTo(HashSet()) { it.itemId } + recentlyLikedIds
        val pendingRemoveOrDislikeIds =
            state.pendingActions
                .filter {
                    (it.type == SyncActionType.LIKE_VIDEO && it.action == SyncActionValue.REMOVE) ||
                        (it.type == SyncActionType.DISLIKE_VIDEO && it.action == SyncActionValue.ADD)
                }.mapTo(HashSet()) { it.itemId }

        val localLikedIds = likes.getAllLikedIds()
        val allowCleanup = YouTubeSyncPolicy.shouldCleanupMissingLocalItems(remoteVideos.size, localLikedIds.size)
        val now = System.currentTimeMillis()
        val remoteLikes =
            remoteVideos.mapIndexed { index, video ->
                LikedVideoInfo(
                    videoId = video.id,
                    title = video.title,
                    thumbnail = video.thumbnailUrl.ifBlank { ThumbnailUrlResolver.buildHighQualityYoutubeThumbnail(video.id) },
                    channelName = video.channelName,
                    likedAt = now - index,
                    channelId = video.channelId.ifBlank { null },
                    durationSeconds = video.duration,
                )
            }

        val reconciled =
            likes.reconcileSyncedLikes(
                remoteLikes = remoteLikes,
                skipAddIds = pendingRemoveOrDislikeIds,
                skipRemoveIds = pendingAddIds,
                allowRemoveMissing = allowCleanup,
            )

        syncStore.updateState { latest ->
            latest.copy(
                syncedLikedVideoIds = (latest.syncedLikedVideoIds + reconciled.addedIds) - reconciled.removedIds,
            )
        }
    }

    private suspend fun syncWatchHistoryLocked(generation: Long) {
        if (privacyGate.isIncognitoModeActive() || privacyGate.isWatchHistoryPaused()) return

        val entries =
            collectPages(MAX_HISTORY_PAGES) { continuation ->
                gateway.accountWatchHistory(continuation).getOrThrow().let { it.entries to it.continuation }
            }.distinctBy { it.video.id }
        if (isStale(generation) || entries.isEmpty()) return

        val tokenMap =
            entries
                .mapNotNull { entry ->
                    entry.removeFeedbackToken?.takeIf(String::isNotBlank)?.let { entry.video.id to it }
                }.toMap()
        if (tokenMap.isNotEmpty()) {
            syncStore.putHistoryFeedbackTokens(tokenMap)
        }

        val pendingRemoveIds =
            syncStore
                .currentState()
                .pendingActions
                .filter { it.type == SyncActionType.REMOVE_HISTORY_VIDEO }
                .mapTo(HashSet()) { it.itemId }
        val filteredEntries = entries.filterNot { it.video.id in pendingRemoveIds }
        if (filteredEntries.isEmpty()) return

        val existingIds = viewHistory.getEntries(filteredEntries.map { it.video.id }).mapTo(HashSet()) { it.videoId }
        val now = System.currentTimeMillis()
        val historyEntries =
            filteredEntries.mapIndexed { index, entry ->
                val v = entry.video
                VideoHistoryEntry(
                    videoId = v.id,
                    position = 0L,
                    duration = 0L,
                    timestamp = now - index * 1_000L,
                    title = v.title,
                    thumbnailUrl = v.thumbnailUrl.ifBlank { ThumbnailUrlResolver.buildHighQualityYoutubeThumbnail(v.id) },
                    channelName = v.channelName,
                    channelId = v.channelId,
                    isMusic = v.isMusic,
                    isShort = v.isShort,
                )
            }

        viewHistory.bulkSaveHistoryEntries(historyEntries)
        val newlyImported = filteredEntries.map { it.video.id }.filter { it !in existingIds }.toSet()
        if (newlyImported.isNotEmpty()) {
            syncStore.updateState { latest ->
                latest.copy(syncedHistoryVideoIds = latest.syncedHistoryVideoIds + newlyImported)
            }
        }
    }

    private suspend fun resolveRemotePlaylistId(localPlaylistId: String): String? {
        val state = syncStore.currentState()
        return state.playlistRemoteIds[localPlaylistId]
            ?: localPlaylistId.takeIf { it.startsWith("PL") }
    }

    private suspend fun executeWithRetry(block: suspend () -> Result<Unit>): Result<Unit> {
        var lastResult = Result.failure<Unit>(IllegalStateException("Not run"))
        var currentDelay = retryBaseDelayMs
        repeat(MAX_ACTION_RETRIES) { attempt ->
            lastResult = block()
            if (lastResult.isSuccess || lastResult.exceptionOrNull() is NotSignedInException) {
                return lastResult
            }
            if (attempt < MAX_ACTION_RETRIES - 1 && currentDelay > 0L) {
                delay(currentDelay)
                currentDelay *= 2
            }
        }
        return lastResult
    }

    private suspend fun canSync(requireOnline: Boolean = false): Boolean {
        if (!isSignedIn()) return false
        if (!syncStore.currentState().autoSyncEnabled) return false
        if (requireOnline && !networkState.isOnline()) return false
        return true
    }

    private suspend fun isActiveAndEnabled(): Boolean = isSignedIn() && syncStore.currentState().autoSyncEnabled

    private suspend fun isSignedIn(): Boolean = session.current()?.toInnerTubeAccount()?.isSignedIn == true

    private fun isStale(generation: Long): Boolean = generation != accountGeneration

    private fun isFixedLocalPlaylist(playlistId: String): Boolean =
        playlistId == PlaylistRepository.WATCH_LATER_ID || playlistId == PlaylistRepository.SAVED_SHORTS_ID
}
