package com.pokerlanka.mixtube.ui.screens.playlists

import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.data.account.YouTubeAccountSyncManager
import com.pokerlanka.mixtube.data.local.PlaylistRepository
import com.pokerlanka.mixtube.data.model.Video

internal suspend fun mergeVideosIntoPlaylist(
    repository: PlaylistRepository,
    syncManager: YouTubeAccountSyncManager,
    videos: List<Video>,
    targetPlaylistId: String,
): PlaylistUiMessage =
    try {
        repository.addVideosToPlaylist(targetPlaylistId, videos)
        syncManager.onPlaylistVideosAdded(targetPlaylistId, videos.map { it.id })
        val targetInfo = repository.getPlaylistInfo(targetPlaylistId)
        PlaylistUiMessage(
            pluralRes = R.plurals.merge_playlist_success,
            count = videos.size,
            args = listOf(videos.size, targetInfo?.name ?: ""),
        )
    } catch (_: Exception) {
        PlaylistUiMessage(stringRes = R.string.toast_failed_to_merge_playlist)
    }

internal suspend fun createVideoPlaylistAndMerge(
    repository: PlaylistRepository,
    syncManager: YouTubeAccountSyncManager,
    videos: List<Video>,
    name: String,
    description: String,
): PlaylistUiMessage =
    try {
        val playlistId = System.currentTimeMillis().toString()
        repository.createPlaylist(playlistId, name, description, isPrivate = true)
        syncManager.onPlaylistCreated(
            localPlaylistId = playlistId,
            name = name,
            isPrivate = true,
            syncWithYouTube = true,
        )
        mergeVideosIntoPlaylist(repository, syncManager, videos, playlistId)
    } catch (_: Exception) {
        PlaylistUiMessage(stringRes = R.string.toast_failed_to_merge_playlist)
    }
