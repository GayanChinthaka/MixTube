package com.pokerlanka.mixtube.ui.screens.player.dialogs

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pokerlanka.mixtube.data.model.Video
import com.pokerlanka.mixtube.player.state.EnhancedPlayerState
import com.pokerlanka.mixtube.ui.screens.player.CastViewModel
import com.pokerlanka.mixtube.ui.screens.player.VideoPlayerViewModel
import com.pokerlanka.mixtube.ui.screens.player.state.PlayerScreenState
import com.pokerlanka.mixtube.ui.screens.player.state.PlayerSheet
import com.pokerlanka.mixtube.ui.screens.player.state.VideoPlayerPreferencesState
import com.pokerlanka.mixtube.ui.screens.player.state.VideoPlayerUiState
import kotlinx.coroutines.launch

@Composable
internal fun PlayerDialogsContainer(
    screenState: PlayerScreenState,
    playerState: EnhancedPlayerState,
    uiState: VideoPlayerUiState,
    video: Video,
    viewModel: VideoPlayerViewModel,
    castViewModel: CastViewModel,
    prefs: VideoPlayerPreferencesState,
    hostedInSidePanel: Boolean = false,
    mediaSheetExpandedHeight: Dp? = null,
    mediaSheetCollapsedHeight: Dp = 0.dp,
    onMediaSheetProgressChange: (Float) -> Unit = {},
) {
    val playerPreferences = prefs.preferences
    val coroutineScope = rememberCoroutineScope()

    if (screenState.activeSheet == PlayerSheet.Download && !hostedInSidePanel) {
        PlayerDownloadSheetHost(
            video = video,
            uiState = uiState,
            playerState = playerState,
            asSidePanel = false,
            expandedHeight = mediaSheetExpandedHeight,
            collapsedHeight = mediaSheetCollapsedHeight,
            onSheetProgressChange = onMediaSheetProgressChange,
            onDismiss = { screenState.closeSheet() },
        )
    }

    if (screenState.isSettingsOpen && !hostedInSidePanel) {
        PlayerSettingsSheetHost(
            screenState = screenState,
            playerState = playerState,
            uiState = uiState,
            viewModel = viewModel,
            playerPreferences = playerPreferences,
            scope = coroutineScope,
            rememberPlaybackSpeed = prefs.rememberPlaybackSpeed,
            ambientModeEnabled = prefs.ambientModeEnabled,
            ambientGlowEnabled = prefs.ambientGlowEnabled,
            groupedQualitySelectorEnabled = prefs.groupedQualitySelectorEnabled,
            rememberSubtitleLanguage = { language ->
                coroutineScope.launch { playerPreferences.setPreferredSubtitleLanguage(language) }
            },
            asSidePanel = false,
            expandedHeight = mediaSheetExpandedHeight,
            collapsedHeight = mediaSheetCollapsedHeight,
            pipAspectRatio = null,
            onSheetProgressChange = onMediaSheetProgressChange,
            onDismiss = { screenState.closeSheet() },
        )
    }

    if (screenState.activeSheet == PlayerSheet.Cast) {
        PlayerCastHost(video = video, castViewModel = castViewModel, onClose = { screenState.closeSheet() })
    }
}
