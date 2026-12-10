package com.pokerlanka.mixtube.ui.tv

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.navigation.compose.rememberNavController
import com.pokerlanka.mixtube.data.local.RemoteIncognito
import com.pokerlanka.mixtube.data.model.Video
import com.pokerlanka.mixtube.player.GlobalPlayerState
import com.pokerlanka.mixtube.ui.components.settings.SettingsDestination
import com.pokerlanka.mixtube.ui.components.settings.SettingsTarget
import com.pokerlanka.mixtube.ui.components.shared.DpadReturnFocus
import com.pokerlanka.mixtube.ui.components.shared.LocalDpadReturnFocus
import com.pokerlanka.mixtube.ui.components.shared.LocalMixTubeSheetPresenter
import com.pokerlanka.mixtube.ui.mediaNavigationLocals
import com.pokerlanka.mixtube.ui.screens.home.HomeViewModel
import com.pokerlanka.mixtube.ui.screens.player.VideoPlayerViewModel
import com.pokerlanka.mixtube.ui.screens.playon.PlayOnHost
import com.pokerlanka.mixtube.ui.screens.search.SearchViewModel
import com.pokerlanka.mixtube.ui.screens.subscriptions.SubscriptionsViewModel
import com.pokerlanka.mixtube.ui.tv.components.TvSheetPresenter
import com.pokerlanka.mixtube.ui.tv.navigation.TvMediaNavigator
import com.pokerlanka.mixtube.ui.tv.player.TvPlayerScreen
import com.pokerlanka.mixtube.ui.tv.theme.MixTubeTvTheme
import kotlinx.coroutines.flow.first

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun MixTubeTvApp(
    deeplinkVideoId: String? = null,
    isShort: Boolean = false,
    onDeeplinkConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val activity = context as ComponentActivity
    val homeViewModel: HomeViewModel = hiltViewModel(activity)
    val playerViewModel: VideoPlayerViewModel = hiltViewModel(activity)
    val subscriptionsViewModel: SubscriptionsViewModel = hiltViewModel(activity)
    val searchViewModel: SearchViewModel = hiltViewModel(activity)
    val shellViewModel: TvShellViewModel = hiltViewModel(activity)
    val navigation by shellViewModel.navigation.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val activeVideo by GlobalPlayerState.currentVideo.collectAsStateWithLifecycle()
    // The shell leaves composition while a player covers it; this keeps its pages' scroll and saved state,
    // and the played card takes focus again when it comes back.
    val shellState = rememberSaveableStateHolder()
    val returnFocus = remember { DpadReturnFocus() }

    fun open(video: Video) {
        returnFocus.key = video.id
        GlobalPlayerState.setCurrentVideo(video)
        playerViewModel.playVideo(video)
    }

    // A video picked on the TV itself plays under the TV's own Incognito switch, not the phone's.
    fun play(video: Video) {
        RemoteIncognito.end()
        open(video)
    }

    fun playPlaylist(
        videos: List<Video>,
        startIndex: Int,
        title: String,
        shuffle: Boolean,
    ) {
        val start = videos.getOrNull(startIndex) ?: return
        RemoteIncognito.end()
        returnFocus.key = start.id
        GlobalPlayerState.setCurrentVideo(start)
        playerViewModel.playPlaylist(videos, startIndex, title, shuffle)
    }

    // Metadata is resolved by playVideo -> loadVideoInfo; the stub only seeds the id.
    fun videoStub(
        videoId: String,
        short: Boolean = false,
    ) = Video(
        id = videoId,
        title = "",
        channelName = "",
        channelId = "",
        thumbnailUrl = "",
        duration = 0,
        viewCount = 0L,
        uploadDate = "",
        isShort = short,
    )

    fun playById(
        videoId: String,
        short: Boolean = false,
    ) = play(videoStub(videoId, short))

    fun closePlayer() {
        playerViewModel.clearVideo()
        GlobalPlayerState.setCurrentVideo(null)
    }

    // Closed from outside the shell: the notification's close, or the video moving to another linked device.
    val dismissRequested by GlobalPlayerState.dismissRequested.collectAsStateWithLifecycle()
    LaunchedEffect(dismissRequested) {
        if (dismissRequested) {
            GlobalPlayerState.resetDismiss()
            closePlayer()
        }
    }

    // A page asked for before the shell's NavHost has set its graph, as from a player a link opened.
    var pendingRoute by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(pendingRoute) {
        val route = pendingRoute ?: return@LaunchedEffect
        navController.currentBackStackEntryFlow.first()
        navController.navigate(route)
        pendingRoute = null
    }
    val mediaNavigator =
        remember(navController) {
            TvMediaNavigator(
                navController = navController,
                beforeNavigate = {
                    if (GlobalPlayerState.currentVideo.value != null) closePlayer()
                },
                playVideo = { playById(it) },
                navigateWhenReady = { pendingRoute = it },
            )
        }

    LaunchedEffect(deeplinkVideoId) {
        val videoId = deeplinkVideoId ?: return@LaunchedEffect
        // A handed-over video arrives here, so it keeps the Incognito the handoff set.
        open(videoStub(videoId, isShort))
        onDeeplinkConsumed()
    }

    // Handoffs from other devices: the consent question, who took over, and the devices list.
    PlayOnHost(onManageDevices = { mediaNavigator.openSettings(SettingsTarget(SettingsDestination.SYNC)) })

    MixTubeTvTheme {
        CompositionLocalProvider(
            *mediaNavigationLocals(mediaNavigator),
            LocalDpadReturnFocus provides returnFocus,
            LocalMixTubeSheetPresenter provides TvSheetPresenter,
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.onBackground,
            ) {
                val video = activeVideo
                if (video == null) {
                    val tvNavigation = navigation ?: return@Surface
                    shellState.SaveableStateProvider(SHELL_STATE_KEY) {
                        TvShell(
                            navigation = tvNavigation,
                            navController = navController,
                            homeViewModel = homeViewModel,
                            subscriptionsViewModel = subscriptionsViewModel,
                            searchViewModel = searchViewModel,
                            onPlayVideo = ::play,
                            onPlayPlaylist = ::playPlaylist,
                            onPlayVideoId = { playById(it) },
                            modifier =
                                Modifier.onPreviewKeyEvent { event ->
                                    // Any key after coming back means the remote has moved on.
                                    if (event.type == KeyEventType.KeyDown) returnFocus.key = null
                                    false
                                },
                        )
                    }
                } else {
                    TvPlayerScreen(
                        video = video,
                        viewModel = playerViewModel,
                        onClose = ::closePlayer,
                        onOpenChannel = mediaNavigator::openChannel,
                    )
                }
            }
        }
    }
}

private const val SHELL_STATE_KEY = "tv-shell"
