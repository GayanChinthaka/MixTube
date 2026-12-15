package com.pokerlanka.mixtube.ui.screens.playlists

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pokerlanka.mixtube.data.account.YouTubeAccountSession
import com.pokerlanka.mixtube.data.account.YouTubeAccountSyncManager
import com.pokerlanka.mixtube.data.local.PlayerPreferences
import com.pokerlanka.mixtube.data.local.PlaylistRepository
import com.pokerlanka.mixtube.data.model.PlaylistInfo
import com.pokerlanka.mixtube.data.playlist.PlaylistListOrder
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PlaylistsViewModel
    @Inject
    constructor(
        private val repository: PlaylistRepository,
        private val preferences: PlayerPreferences,
        session: YouTubeAccountSession,
        private val syncManager: YouTubeAccountSyncManager,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(PlaylistsUiState(isLoading = true))
        val uiState: StateFlow<PlaylistsUiState> = _uiState.asStateFlow()

        private val sharing = SharingStarted.WhileSubscribed(5_000)

        val listOrder: StateFlow<PlaylistListOrder> =
            preferences.playlistListOrder.stateIn(viewModelScope, sharing, PlaylistListOrder.NEWEST)

        val compactLayout: StateFlow<Boolean> = preferences.playlistsCompactLayout.stateIn(viewModelScope, sharing, false)

        val canSyncWithYouTube: StateFlow<Boolean> =
            combine(session.signedIn, syncManager.autoSyncEnabled) { signedIn, autoSync ->
                signedIn && autoSync
            }.stateIn(viewModelScope, sharing, false)

        init {
            observePlaylists()
            syncManager.trySyncPlaylists()
        }

        private fun observePlaylists() {
            viewModelScope.launch {
                launch {
                    repository.getUserCreatedVideoPlaylistsFlow().collect { playlists ->
                        _uiState.update { it.copy(isLoading = false, playlists = playlists) }
                    }
                }
                launch {
                    repository.getSavedVideoPlaylistsFlow().collect { savedPlaylists ->
                        _uiState.update { it.copy(savedPlaylists = savedPlaylists) }
                    }
                }
            }
        }

        fun createPlaylist(
            name: String,
            description: String,
            syncWithYouTube: Boolean = true,
        ) {
            viewModelScope.launch {
                val playlistId = System.currentTimeMillis().toString()
                repository.createPlaylist(
                    playlistId = playlistId,
                    name = name,
                    description = description,
                    isPrivate = true,
                )
                syncManager.onPlaylistCreated(
                    localPlaylistId = playlistId,
                    name = name,
                    isPrivate = true,
                    syncWithYouTube = syncWithYouTube,
                )
            }
        }

        fun setListOrder(order: PlaylistListOrder) {
            viewModelScope.launch { preferences.setPlaylistListOrder(order) }
        }

        fun setCompactLayout(compact: Boolean) {
            viewModelScope.launch { preferences.setPlaylistsCompactLayout(compact) }
        }

        fun reorderPlaylists(orderedIds: List<String>) {
            viewModelScope.launch { repository.reorderPlaylists(orderedIds) }
        }

        fun deletePlaylist(playlistId: String) {
            viewModelScope.launch {
                val isUserCreated = repository.getPlaylistEntity(playlistId)?.isUserCreated ?: true
                repository.deletePlaylist(playlistId)
                syncManager.onPlaylistDeleted(playlistId, isUserCreated)
            }
        }
    }

data class PlaylistsUiState(
    val isLoading: Boolean = false,
    val playlists: List<PlaylistInfo> = emptyList(),
    val savedPlaylists: List<PlaylistInfo> = emptyList(),
)
