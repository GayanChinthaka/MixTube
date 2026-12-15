package com.pokerlanka.mixtube.data.account

import com.pokerlanka.mixtube.data.local.PlaylistRepository
import com.pokerlanka.mixtube.data.local.entity.PlaylistEntity
import com.pokerlanka.mixtube.data.localmedia.LocalMediaIds
import com.pokerlanka.mixtube.data.model.Video
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import javax.inject.Inject
import javax.inject.Singleton

private const val MAX_PLAYLIST_PAGES = 20
private const val MAX_PLAYLIST_ITEMS_PAGES = 40
private const val MAX_WATCH_LATER_PAGES = 30
private const val WATCH_LATER_REMOTE_ID = "WL"

/**
 * Pull reconciliation for Watch Later (`VLWL`) and library playlists (`FEplaylist_aggregation`).
 */
@Singleton
class YouTubePlaylistSyncHelper
    @Inject
    constructor(
        private val syncStore: YouTubeSyncStore,
        private val gateway: YouTubeSyncGateway,
        private val playlistRepository: PlaylistRepository,
    ) {
        suspend fun syncWatchLater(
            recentlyAddedIds: Set<String> = emptySet(),
            isStaleCheck: () -> Boolean,
        ) {
            val pages =
                collectPages(MAX_WATCH_LATER_PAGES) { continuation ->
                    gateway.watchLaterVideos(continuation).getOrThrow().let { page ->
                        listOf(page) to page.continuation
                    }
                }
            if (isStaleCheck()) return

            val remoteVideos = pages.flatMap { it.videos }.distinctBy { it.id }
            val mergedSetIds = linkedMapOf<String, String>()
            pages.forEach { page -> mergedSetIds.putAll(page.setVideoIds) }

            val state = syncStore.currentState()
            val pendingAddIds =
                state.pendingActions
                    .filter { it.type == SyncActionType.ADD_TO_WATCH_LATER && it.action == SyncActionValue.ADD }
                    .mapTo(HashSet()) { it.itemId } + recentlyAddedIds
            val pendingRemoveIds =
                state.pendingActions
                    .filter { it.type == SyncActionType.ADD_TO_WATCH_LATER && it.action == SyncActionValue.REMOVE }
                    .mapTo(HashSet()) { it.itemId }

            val localIds = playlistRepository.getPlaylistVideoIdsSnapshot(PlaylistRepository.WATCH_LATER_ID)
            val nonLocalCount = localIds.count { !LocalMediaIds.isLocal(it) }
            val filteredRemote = remoteVideos.filterNot { it.id in pendingRemoveIds }
            val allowCleanup = YouTubeSyncPolicy.shouldCleanupMissingLocalItems(remoteVideos.size, nonLocalCount)

            if (filteredRemote.isNotEmpty() || allowCleanup) {
                if (filteredRemote.isEmpty() && localIds.none(LocalMediaIds::isLocal)) {
                    playlistRepository.reconcilePlaylistVideos(
                        playlistId = PlaylistRepository.WATCH_LATER_ID,
                        remoteVideos = emptyList(),
                        preserveLocalIds = pendingAddIds,
                    )
                } else if (allowCleanup) {
                    playlistRepository.reconcilePlaylistVideos(
                        playlistId = PlaylistRepository.WATCH_LATER_ID,
                        remoteVideos = filteredRemote,
                        preserveLocalIds = pendingAddIds,
                    )
                } else {
                    playlistRepository.importIntoFixedList(PlaylistRepository.WATCH_LATER_ID, filteredRemote)
                }
            }

            syncStore.replaceSetVideoIds(WATCH_LATER_REMOTE_ID, mergedSetIds)

            val localSet = localIds.toSet()
            val newlyAdded = filteredRemote.map { it.id }.filter { it !in localSet }.toSet()
            val remoteIdSet = filteredRemote.mapTo(HashSet()) { it.id }
            syncStore.updateState { latest ->
                latest.copy(
                    syncedWatchLaterVideoIds =
                        ((latest.syncedWatchLaterVideoIds + newlyAdded) intersect (remoteIdSet + pendingAddIds)),
                )
            }
        }

        suspend fun syncAllPlaylists(
            playlistsBeingModified: Set<String>,
            recentlyAddedByPlaylist: Map<String, Set<String>> = emptyMap(),
            isStaleCheck: () -> Boolean,
        ) {
            val remotePlaylists =
                collectPages(MAX_PLAYLIST_PAGES) { continuation ->
                    gateway.accountPlaylists(continuation).getOrThrow().let { page ->
                        page.playlists to page.continuation
                    }
                }.distinctBy { it.id }
            if (isStaleCheck()) return

            val state = syncStore.currentState()
            val localPlaylists =
                playlistRepository.getAllPlaylistsSnapshot().filterNot {
                    it.id == PlaylistRepository.WATCH_LATER_ID || it.id == PlaylistRepository.SAVED_SHORTS_ID
                }
            val localById = localPlaylists.associateBy { it.id }
            val remoteById = remotePlaylists.associateBy { it.id }

            // 1. Delete local playlists whose remote counterpart disappeared on YouTube.
            val currentMappings = state.playlistRemoteIds.toMutableMap()
            val pendingDeletedIds =
                state.pendingActions
                    .filter {
                        it.type == SyncActionType.DELETE_PLAYLIST ||
                            (it.type == SyncActionType.LIKE_PLAYLIST && it.action == SyncActionValue.REMOVE)
                    }.flatMap { listOfNotNull(it.itemId, it.secondaryId) }
                    .toSet()

            if (YouTubeSyncPolicy.shouldCleanupMissingLocalItems(remotePlaylists.size, currentMappings.size)) {
                val mappedEntries = currentMappings.entries.toList()
                for ((localId, remoteId) in mappedEntries) {
                    if (isStaleCheck()) return
                    if (localId in state.localOnlyPlaylistIds || localId in playlistsBeingModified) continue
                    if (localId in pendingDeletedIds || remoteId in pendingDeletedIds) continue
                    val hasPendingKeep =
                        state.pendingActions.any {
                            (it.itemId == localId || it.itemId == remoteId) &&
                                (it.type == SyncActionType.CREATE_PLAYLIST || it.type == SyncActionType.ADD_TO_PLAYLIST)
                        }
                    if (hasPendingKeep || remoteId in remoteById) continue

                    val videoIds = playlistRepository.getPlaylistVideoIdsSnapshot(localId)
                    if (videoIds.none(LocalMediaIds::isLocal)) {
                        playlistRepository.deletePlaylist(localId)
                        currentMappings.remove(localId)
                        syncStore.replaceSetVideoIds(remoteId, emptyMap())
                        syncStore.updateState { latest ->
                            latest.copy(
                                playlistRemoteIds = latest.playlistRemoteIds - localId,
                                syncedPlaylistIds = latest.syncedPlaylistIds - localId,
                            )
                        }
                    }
                }
            }

            // 2. Link / create / sync each remote playlist and its items.
            for (remote in remotePlaylists) {
                currentCoroutineContext().ensureActive()
                if (isStaleCheck()) return
                if (remote.id in pendingDeletedIds) continue

                var localId =
                    currentMappings.entries.firstOrNull { it.value == remote.id }?.key
                        ?: localById[remote.id]?.id?.takeIf { it !in state.localOnlyPlaylistIds }
                        ?: localPlaylists
                            .firstOrNull { candidate ->
                                candidate.id !in state.localOnlyPlaylistIds &&
                                    candidate.id !in currentMappings &&
                                    candidate.isUserCreated == remote.isOwned &&
                                    candidate.name == remote.title
                            }?.id

                var createdFromRemote = false
                if (localId == null) {
                    localId = remote.id
                    playlistRepository.upsertSyncedPlaylist(
                        PlaylistEntity(
                            id = localId,
                            name = remote.title,
                            description = "",
                            thumbnailUrl = remote.thumbnailUrl,
                            isPrivate = true,
                            createdAt = System.currentTimeMillis(),
                            isMusic = false,
                            isUserCreated = remote.isOwned,
                        ),
                    )
                    createdFromRemote = true
                }

                currentMappings[localId] = remote.id
                syncStore.updateState { latest ->
                    latest.copy(
                        playlistRemoteIds = latest.playlistRemoteIds + (localId to remote.id),
                        syncedPlaylistIds =
                            if (createdFromRemote) latest.syncedPlaylistIds + localId else latest.syncedPlaylistIds,
                    )
                }

                if (localId !in playlistsBeingModified) {
                    val recentlyAdded =
                        recentlyAddedByPlaylist[localId].orEmpty() +
                            recentlyAddedByPlaylist[remote.id].orEmpty()
                    syncPlaylistItems(
                        localId = localId,
                        remoteId = remote.id,
                        recentlyAddedIds = recentlyAdded,
                        isStaleCheck = isStaleCheck,
                    )
                }
            }
        }

        suspend fun syncSinglePlaylist(
            localPlaylistId: String,
            isStaleCheck: () -> Boolean,
        ) {
            val state = syncStore.currentState()
            if (localPlaylistId in state.localOnlyPlaylistIds) return
            val remoteId =
                state.playlistRemoteIds[localPlaylistId]
                    ?: localPlaylistId.takeIf { it.startsWith("PL") }
                    ?: return
            syncPlaylistItems(localId = localPlaylistId, remoteId = remoteId, isStaleCheck = isStaleCheck)
        }

        suspend fun findRemoteSetVideoId(
            remotePlaylistId: String,
            videoId: String,
        ): String? {
            var match: String? = null
            val merged = linkedMapOf<String, String>()
            runCatching {
                collectPages(MAX_PLAYLIST_ITEMS_PAGES) { continuation ->
                    val page = gateway.accountPlaylistPage(remotePlaylistId, continuation).getOrThrow()
                    merged.putAll(page.setVideoIds)
                    val found = page.setVideoIds[videoId]
                    if (found != null) {
                        match = found
                        listOf(page) to null
                    } else {
                        listOf(page) to page.continuation
                    }
                }
            }
            if (merged.isNotEmpty()) {
                syncStore.putSetVideoIds(remotePlaylistId, merged)
            }
            return match
        }

        private suspend fun syncPlaylistItems(
            localId: String,
            remoteId: String,
            recentlyAddedIds: Set<String> = emptySet(),
            isStaleCheck: () -> Boolean,
        ) {
            val pages =
                runCatching {
                    collectPages(MAX_PLAYLIST_ITEMS_PAGES) { continuation ->
                        gateway.accountPlaylistPage(remoteId, continuation).getOrThrow().let { page ->
                            listOf(page) to page.continuation
                        }
                    }
                }.getOrNull() ?: return
            if (pages.isEmpty() || isStaleCheck()) return

            val firstPage = pages.first()
            val state = syncStore.currentState()
            val matchIds = setOf(localId, remoteId)

            val hasPendingMetadataUpdate =
                state.pendingActions.any {
                    it.itemId in matchIds &&
                        (it.type == SyncActionType.RENAME_PLAYLIST || it.type == SyncActionType.UPDATE_PLAYLIST_METADATA)
                }
            if (!hasPendingMetadataUpdate) {
                val existing = playlistRepository.getPlaylistEntity(localId)
                if (existing != null) {
                    val newName = firstPage.title?.takeIf(String::isNotBlank) ?: existing.name
                    val newDesc = firstPage.description ?: existing.description
                    if (newName != existing.name || newDesc != existing.description || firstPage.isPrivate != existing.isPrivate) {
                        playlistRepository.updatePlaylistMetadata(
                            playlistId = localId,
                            name = newName,
                            description = newDesc,
                            isPrivate = firstPage.isPrivate,
                        )
                    }
                }
            }

            val remoteVideos = pages.flatMap { it.videos }.distinctBy { it.id }
            val mergedSetIds = linkedMapOf<String, String>()
            pages.forEach { mergedSetIds.putAll(it.setVideoIds) }
            syncStore.replaceSetVideoIds(remoteId, mergedSetIds)

            val pendingAddIds =
                state.pendingActions
                    .filter {
                        it.type == SyncActionType.ADD_TO_PLAYLIST &&
                            it.itemId in matchIds &&
                            it.action == SyncActionValue.ADD
                    }.mapNotNullTo(HashSet()) { it.secondaryId } + recentlyAddedIds
            val pendingRemoveIds =
                state.pendingActions
                    .filter {
                        it.type == SyncActionType.ADD_TO_PLAYLIST &&
                            it.itemId in matchIds &&
                            it.action == SyncActionValue.REMOVE
                    }.mapNotNullTo(HashSet()) { it.secondaryId }

            val currentIds = playlistRepository.getPlaylistVideoIdsSnapshot(localId)
            val nonLocalCount = currentIds.count { !LocalMediaIds.isLocal(it) }
            val filteredRemote = remoteVideos.filterNot { it.id in pendingRemoveIds }
            val allowCleanup = YouTubeSyncPolicy.shouldCleanupMissingLocalItems(remoteVideos.size, nonLocalCount)

            if (filteredRemote.isNotEmpty() || allowCleanup) {
                if (allowCleanup) {
                    playlistRepository.reconcilePlaylistVideos(
                        playlistId = localId,
                        remoteVideos = filteredRemote,
                        preserveLocalIds = pendingAddIds,
                    )
                } else {
                    // Remote returned empty unexpectedly while local has multiple tracks; preserve existing.
                    val merged = (currentIds + filteredRemote.map { it.id }).distinct()
                    if (merged != currentIds && filteredRemote.isNotEmpty()) {
                        playlistRepository.syncSavedPlaylistVideos(localId, filteredRemote)
                    }
                }
            }
        }
    }
