package com.pokerlanka.mixtube.ui

import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.data.music.model.toVideo
import com.pokerlanka.mixtube.player.GlobalPlayerState
import com.pokerlanka.mixtube.ui.components.layout.navigation.DOWNLOADS_ROUTE
import com.pokerlanka.mixtube.ui.components.layout.navigation.DOWNLOADS_TAB_ROUTE
import com.pokerlanka.mixtube.ui.screens.library.DownloadsScreen
import com.pokerlanka.mixtube.ui.screens.player.VideoPlayerViewModel

/** The downloads page, opened over a screen with a back arrow, and as the Downloads tab without one. */
internal fun NavGraphBuilder.downloadsRoutes(
    navController: NavHostController,
    playerViewModel: VideoPlayerViewModel,
) {
    listOf(DOWNLOADS_ROUTE, DOWNLOADS_TAB_ROUTE).forEach { route ->
        page(route) {
            val downloadsTitle = stringResource(R.string.library_downloads_label)
            DownloadsScreen(
                onBackClick = if (route == DOWNLOADS_ROUTE) ({ navController.popBackStack() }) else null,
                onVideoClick = { videos, index ->
                    val videoList = videos.map { it.video }
                    playerViewModel.playPlaylist(videoList, index, downloadsTitle)
                    GlobalPlayerState.setCurrentVideo(videoList[index])
                },
                onMusicClick = { tracks, index ->
                    val videoList = tracks.map { it.track.toVideo() }
                    playerViewModel.playPlaylist(videoList, index, downloadsTitle)
                    GlobalPlayerState.setCurrentVideo(videoList[index])
                },
                onOpenCollection = { summary -> navController.navigate("playlist/${summary.collection.id}") },
                onHomeClick = {
                    navController.navigate("home") {
                        popUpTo("home") { inclusive = true }
                    }
                },
            )
        }
    }
}
