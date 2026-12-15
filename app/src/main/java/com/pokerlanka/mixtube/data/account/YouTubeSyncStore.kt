package com.pokerlanka.mixtube.data.account

import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.pokerlanka.mixtube.data.local.safePreferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private const val MAX_HISTORY_FEEDBACK_TOKENS = 500

private val Context.youTubeSyncDataStore by safePreferencesDataStore(name = "youtube_sync")

@Serializable
enum class SyncActionType {
    SUBSCRIBE,
    LIKE_VIDEO,
    DISLIKE_VIDEO,
    LIKE_PLAYLIST,
    ADD_TO_WATCH_LATER,
    ADD_TO_PLAYLIST,
    CREATE_PLAYLIST,
    RENAME_PLAYLIST,
    UPDATE_PLAYLIST_METADATA,
    DELETE_PLAYLIST,
    MOVE_PLAYLIST_VIDEO,
    REMOVE_HISTORY_VIDEO,
}

@Serializable
enum class SyncActionValue {
    ADD,
    REMOVE,
}

@Serializable
data class PendingSyncAction(
    val type: SyncActionType,
    val itemId: String,
    val action: SyncActionValue,
    val secondaryId: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val setVideoId: String? = null,
    val name: String? = null,
    val description: String? = null,
    val isPrivate: Boolean? = null,
    val successorSetVideoId: String? = null,
    val feedbackToken: String? = null,
    val retryCount: Int = 0,
) {
    /** Key identifying one logical mutation target so rapid toggles coalesce to the newest intent. */
    val coalesceKey: String
        get() =
            when (type) {
                SyncActionType.LIKE_VIDEO,
                SyncActionType.DISLIKE_VIDEO,
                -> "VIDEO_RATING:$itemId"

                SyncActionType.ADD_TO_PLAYLIST,
                SyncActionType.MOVE_PLAYLIST_VIDEO,
                -> "${type.name}:$itemId:${secondaryId.orEmpty()}"

                else -> "${type.name}:$itemId"
            }

    /** Execution ordering so container creations finish before child item edits run. */
    val executionPriority: Int
        get() =
            when (type) {
                SyncActionType.CREATE_PLAYLIST -> 0

                SyncActionType.RENAME_PLAYLIST,
                SyncActionType.UPDATE_PLAYLIST_METADATA,
                -> 1

                SyncActionType.ADD_TO_WATCH_LATER,
                SyncActionType.ADD_TO_PLAYLIST,
                -> 2

                SyncActionType.MOVE_PLAYLIST_VIDEO -> 3

                SyncActionType.DELETE_PLAYLIST,
                SyncActionType.LIKE_PLAYLIST,
                -> 4

                SyncActionType.SUBSCRIBE,
                SyncActionType.LIKE_VIDEO,
                SyncActionType.DISLIKE_VIDEO,
                SyncActionType.REMOVE_HISTORY_VIDEO,
                -> 5
            }
}

@Serializable
data class YouTubeSyncPersistedState(
    val autoSyncEnabled: Boolean = true,
    val lastFullSyncEpochSec: Long = 0L,
    val lastSyncedAccountId: String = "",
    val pendingActions: List<PendingSyncAction> = emptyList(),
    /** Maps local MixTube playlist ID -> remote YouTube playlist ID (without `VL`). */
    val playlistRemoteIds: Map<String, String> = emptyMap(),
    /** Playlists created locally with "Sync with YouTube" explicitly disabled. */
    val localOnlyPlaylistIds: Set<String> = emptySet(),
    /** Maps target playlist ID (`"WL"` or remote `PL...`) -> (`videoId -> setVideoId`). */
    val setVideoIds: Map<String, Map<String, String>> = emptyMap(),
    val syncedSubscriptionIds: Set<String> = emptySet(),
    val syncedLikedVideoIds: Set<String> = emptySet(),
    val syncedWatchLaterVideoIds: Set<String> = emptySet(),
    val syncedPlaylistIds: Set<String> = emptySet(),
    val syncedHistoryVideoIds: Set<String> = emptySet(),
    val historyFeedbackTokens: Map<String, String> = emptyMap(),
)

/**
 * Persistent state store for YouTube two-way sync: offline pending mutations, playlist mappings,
 * `setVideoId` caches, local-only opt-outs, and ownership sets for clean sign-out cleanup.
 */
@Singleton
class YouTubeSyncStore
    @VisibleForTesting
    internal constructor(
        private val dataStore: DataStore<Preferences>,
    ) {
        @Inject
        constructor(
            @ApplicationContext context: Context,
        ) : this(context.youTubeSyncDataStore)

        private val stateKey = stringPreferencesKey("sync_state_json")
        private val json =
            Json {
                ignoreUnknownKeys = true
                encodeDefaults = false
            }

        val state: Flow<YouTubeSyncPersistedState> =
            dataStore.data.map { preferences -> decode(preferences[stateKey]) }

        val autoSyncEnabled: Flow<Boolean> = state.map { it.autoSyncEnabled }

        val lastFullSyncEpochSec: Flow<Long> = state.map { it.lastFullSyncEpochSec }

        val pendingCount: Flow<Int> = state.map { it.pendingActions.size }

        suspend fun currentState(): YouTubeSyncPersistedState = state.first()

        suspend fun updateState(transform: (YouTubeSyncPersistedState) -> YouTubeSyncPersistedState): YouTubeSyncPersistedState {
            var updated = YouTubeSyncPersistedState()
            dataStore.edit { preferences ->
                val current = decode(preferences[stateKey])
                updated = transform(current)
                preferences[stateKey] = json.encodeToString(updated)
            }
            return updated
        }

        suspend fun setAutoSyncEnabled(enabled: Boolean) {
            updateState { it.copy(autoSyncEnabled = enabled) }
        }

        suspend fun markPlaylistLocalOnly(
            playlistId: String,
            localOnly: Boolean,
        ) {
            updateState { current ->
                current.copy(
                    localOnlyPlaylistIds =
                        if (localOnly) {
                            current.localOnlyPlaylistIds + playlistId
                        } else {
                            current.localOnlyPlaylistIds - playlistId
                        },
                )
            }
        }

        suspend fun enqueue(action: PendingSyncAction) {
            updateState { current ->
                val filtered = current.pendingActions.filterNot { it.coalesceKey == action.coalesceKey }
                current.copy(pendingActions = filtered + action)
            }
        }

        suspend fun enqueueAllIfAbsent(actions: List<PendingSyncAction>) {
            if (actions.isEmpty()) return
            updateState { current ->
                val existingKeys = current.pendingActions.mapTo(HashSet()) { it.coalesceKey }
                val toAdd = mutableListOf<PendingSyncAction>()
                for (action in actions) {
                    if (existingKeys.add(action.coalesceKey)) {
                        toAdd += action
                    }
                }
                if (toAdd.isEmpty()) current else current.copy(pendingActions = current.pendingActions + toAdd)
            }
        }

        /**
         * Removes [expected] only if its `action`, `type`, and `timestamp` still match the queued entry,
         * so a newer user toggle while a push is in flight is never discarded.
         */
        suspend fun removeIfMatching(expected: PendingSyncAction) {
            updateState { current ->
                val next =
                    current.pendingActions.filterNot {
                        it.coalesceKey == expected.coalesceKey &&
                            it.type == expected.type &&
                            it.action == expected.action &&
                            it.timestamp == expected.timestamp
                    }
                current.copy(pendingActions = next)
            }
        }

        suspend fun incrementRetry(
            expected: PendingSyncAction,
            maxRetries: Int,
        ) {
            updateState { current ->
                val next =
                    current.pendingActions.mapNotNull { entry ->
                        if (
                            entry.coalesceKey == expected.coalesceKey &&
                            entry.type == expected.type &&
                            entry.action == expected.action &&
                            entry.timestamp == expected.timestamp
                        ) {
                            val nextRetries = entry.retryCount + 1
                            if (nextRetries >= maxRetries) null else entry.copy(retryCount = nextRetries)
                        } else {
                            entry
                        }
                    }
                current.copy(pendingActions = next)
            }
        }

        /**
         * Cancels any queued creation/edits for an unsynced local playlist when deleted offline.
         * Returns `true` if a pending [SyncActionType.CREATE_PLAYLIST] existed (meaning no remote
         * delete call is needed).
         */
        suspend fun cancelPendingForDeletedPlaylist(
            localPlaylistId: String,
            remotePlaylistId: String?,
        ): Boolean {
            var cancelledCreate = false
            updateState { current ->
                cancelledCreate =
                    current.pendingActions.any {
                        it.type == SyncActionType.CREATE_PLAYLIST && it.itemId == localPlaylistId
                    }
                val matchIds = setOfNotNull(localPlaylistId, remotePlaylistId)
                val next =
                    current.pendingActions.filterNot {
                        it.itemId in matchIds &&
                            it.type in
                            setOf(
                                SyncActionType.CREATE_PLAYLIST,
                                SyncActionType.RENAME_PLAYLIST,
                                SyncActionType.UPDATE_PLAYLIST_METADATA,
                                SyncActionType.ADD_TO_PLAYLIST,
                                SyncActionType.MOVE_PLAYLIST_VIDEO,
                            )
                    }
                current.copy(
                    pendingActions = next,
                    playlistRemoteIds = current.playlistRemoteIds - localPlaylistId,
                    localOnlyPlaylistIds = current.localOnlyPlaylistIds - localPlaylistId,
                )
            }
            return cancelledCreate
        }

        suspend fun putSetVideoIds(
            targetPlaylistId: String,
            mapping: Map<String, String>,
        ) {
            if (mapping.isEmpty()) return
            updateState { current ->
                val existing = current.setVideoIds[targetPlaylistId].orEmpty()
                val merged = existing + mapping
                current.copy(setVideoIds = current.setVideoIds + (targetPlaylistId to merged))
            }
        }

        suspend fun replaceSetVideoIds(
            targetPlaylistId: String,
            mapping: Map<String, String>,
        ) {
            updateState { current ->
                val nextMap =
                    if (mapping.isEmpty()) {
                        current.setVideoIds - targetPlaylistId
                    } else {
                        current.setVideoIds + (targetPlaylistId to mapping)
                    }
                current.copy(setVideoIds = nextMap)
            }
        }

        suspend fun removeSetVideoId(
            targetPlaylistId: String,
            videoId: String,
        ) {
            updateState { current ->
                val existing = current.setVideoIds[targetPlaylistId] ?: return@updateState current
                val trimmed = existing - videoId
                val nextMap =
                    if (trimmed.isEmpty()) {
                        current.setVideoIds - targetPlaylistId
                    } else {
                        current.setVideoIds + (targetPlaylistId to trimmed)
                    }
                current.copy(setVideoIds = nextMap)
            }
        }

        suspend fun putHistoryFeedbackTokens(tokens: Map<String, String>) {
            val clean = tokens.filter { (k, v) -> k.isNotBlank() && v.isNotBlank() }
            if (clean.isEmpty()) return
            updateState { current ->
                val merged = LinkedHashMap<String, String>(current.historyFeedbackTokens.size + clean.size)
                merged.putAll(current.historyFeedbackTokens)
                // Re-insert so recently seen entries stay at the tail if trimmed.
                clean.forEach { (videoId, token) ->
                    merged.remove(videoId)
                    merged[videoId] = token
                }
                while (merged.size > MAX_HISTORY_FEEDBACK_TOKENS) {
                    val eldestKey = merged.keys.firstOrNull() ?: break
                    merged.remove(eldestKey)
                }
                current.copy(historyFeedbackTokens = merged)
            }
        }

        suspend fun clearAccountSyncState(keepAutoSyncSetting: Boolean = true) {
            updateState { current ->
                YouTubeSyncPersistedState(
                    autoSyncEnabled = if (keepAutoSyncSetting) current.autoSyncEnabled else true,
                )
            }
        }

        private fun decode(raw: String?): YouTubeSyncPersistedState {
            if (raw.isNullOrBlank()) return YouTubeSyncPersistedState()
            return runCatching { json.decodeFromString<YouTubeSyncPersistedState>(raw) }
                .getOrDefault(YouTubeSyncPersistedState())
        }
    }
