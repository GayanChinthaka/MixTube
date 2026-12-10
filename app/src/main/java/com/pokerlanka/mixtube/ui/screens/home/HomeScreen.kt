package com.pokerlanka.mixtube.ui.screens.home

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.data.local.HomeFeedColumns
import com.pokerlanka.mixtube.data.local.HomeViewMode
import com.pokerlanka.mixtube.data.local.PlayerPreferences
import com.pokerlanka.mixtube.data.local.VideoCardStyle
import com.pokerlanka.mixtube.data.local.VideoHistoryEntry
import com.pokerlanka.mixtube.data.model.Video
import com.pokerlanka.mixtube.data.shorts.queue.ShortsQueueSource
import com.pokerlanka.mixtube.player.IncognitoModeManager
import com.pokerlanka.mixtube.ui.OnTabReselected
import com.pokerlanka.mixtube.ui.TabScrollEventBus
import com.pokerlanka.mixtube.ui.components.layout.LocalMixTubeBottomInsets
import com.pokerlanka.mixtube.ui.components.layout.floatAboveBottomChrome
import com.pokerlanka.mixtube.ui.components.layout.navigation.MixTubeTab
import com.pokerlanka.mixtube.ui.components.layout.topbar.MixTubeScrollAwayLayout
import com.pokerlanka.mixtube.ui.components.layout.topbar.MixTubeTopBar
import com.pokerlanka.mixtube.ui.components.layout.topbar.rememberMixTubeScrollAwayState
import com.pokerlanka.mixtube.ui.components.rememberFeedGridLayout
import com.pokerlanka.mixtube.ui.components.shared.MixTubePullToRefreshBox
import com.pokerlanka.mixtube.ui.components.shared.card.LocalVideoCardThumbnailOverlay
import com.pokerlanka.mixtube.ui.screens.home.chips.HomeChipRow
import com.pokerlanka.mixtube.ui.utils.reachUnderStatusBar
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private const val MILLIS_PER_SECOND = 1000L

// Below this a preview has shown too little to be worth resuming from; the video opens as any other.
private const val MIN_HANDOFF_POSITION_MS = 1_000L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onVideoClick: (Video) -> Unit,
    onOpenPreview: (Video, positionMs: Long) -> Unit,
    onShortClick: (ShortsQueueSource) -> Unit,
    onSearchClick: () -> Unit,
    onNavigateToHistory: () -> Unit = {},
    onOpenShortsFeed: () -> Unit = {},
    onPlayMix: (videos: List<Video>, title: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val preferences = remember(context) { PlayerPreferences(context) }
    val topBarHideOnScroll by preferences.topBarHideOnScroll.collectAsStateWithLifecycle(initialValue = true)
    val videoCardStyle by preferences.videoCardStyle.collectAsStateWithLifecycle(initialValue = VideoCardStyle.ROUNDED)
    val homeViewMode by preferences.homeViewMode.collectAsStateWithLifecycle(initialValue = HomeViewMode.GRID)
    val homeFeedColumns by preferences.homeFeedColumns.collectAsStateWithLifecycle(initialValue = HomeFeedColumns.AUTO)
    val homeFeedEnabled by preferences.homeFeedEnabled.collectAsStateWithLifecycle(initialValue = true)
    val refreshHomeOnReselect by preferences.refreshHomeOnReselect.collectAsStateWithLifecycle(initialValue = true)
    val showAppLogoIcon by preferences.showAppLogoIcon.collectAsStateWithLifecycle(initialValue = true)
    val incognitoModeActive by preferences.incognitoModeActive.collectAsStateWithLifecycle(initialValue = false)

    val gridStates = rememberHomeGridStates()
    val coroutineScope = rememberCoroutineScope()
    val chips by viewModel.chips.collectAsStateWithLifecycle()
    val headerState = rememberMixTubeScrollAwayState()
    val headerSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val snackbarHostState = remember { SnackbarHostState() }
    val refreshFailed = stringResource(R.string.home_refresh_failed)
    val retryLabel = stringResource(R.string.retry)

    LaunchedEffect(viewModel) {
        viewModel.refreshFailures.collectLatest {
            val result = snackbarHostState.showSnackbar(refreshFailed, actionLabel = retryLabel, duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) viewModel.refreshFeed()
        }
    }

    HomeFeedEffects(
        viewModel = viewModel,
        uiState = uiState,
        chips = chips,
        gridStates = gridStates,
        homeFeedEnabled = homeFeedEnabled,
        refreshHomeOnReselect = refreshHomeOnReselect,
    )

    val previewViewModel: HomePreviewViewModel = hiltViewModel()
    HomePreviewEffects(
        viewModel = previewViewModel,
        gridState = gridStates.feed,
        videos = uiState.videos,
        enabled = homeFeedEnabled && chips.isAll && homeViewMode != HomeViewMode.LIST,
    )
    val openVideo: (Video) -> Unit = { video ->
        val previewedTo = previewViewModel.openAt(video.id)
        if (previewedTo != null && previewedTo >= MIN_HANDOFF_POSITION_MS) onOpenPreview(video, previewedTo) else onVideoClick(video)
    }
    val previewOverlay =
        rememberHomePreviewOverlay(previewViewModel) { videoId ->
            uiState.videos.firstOrNull { it.id == videoId }?.let(openVideo)
        }

    val haptic = LocalHapticFeedback.current
    val homeLabel = stringResource(R.string.nav_home)
    val incognitoModeLabel = stringResource(R.string.incognito_mode_title)
    val reselectHome: () -> Unit = { TabScrollEventBus.emitScrollToTop(MixTubeTab.Home.route) }
    val toggleIncognitoMode: () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        coroutineScope.launch { IncognitoModeManager.toggle(context) }
    }
    val logoClicks = Modifier.homeLogoClicks(homeLabel, incognitoModeLabel, onClick = reselectHome, onLongClick = toggleIncognitoMode)
    OnTabReselected(MixTubeTab.Home.route) { headerState.show(headerSpec) }

    Scaffold(
        modifier = modifier.fillMaxSize().reachUnderStatusBar(),
        contentWindowInsets = WindowInsets(0.dp),
        snackbarHost = {
            SnackbarHost(snackbarHostState, Modifier.floatAboveBottomChrome(LocalMixTubeBottomInsets.current))
        },
    ) { padding ->
        MixTubeScrollAwayLayout(
            modifier = Modifier.padding(padding),
            state = headerState,
            hideOnScroll = topBarHideOnScroll,
            header = {
                MixTubeTopBar(
                    title = {
                        Text(
                            stringResource(R.string.app_name_uppercase),
                            modifier = logoClicks,
                            style =
                                MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.sp,
                                ),
                        )
                    },
                    leading =
                        if (showAppLogoIcon) {
                            {
                                MixTubeHeaderLogoIcon(
                                    isIncognitoModeActive = incognitoModeActive,
                                    modifier = Modifier.size(32.dp).then(logoClicks),
                                )
                            }
                        } else {
                            null
                        },
                    actions = {
                        IncognitoToggle(
                            checked = incognitoModeActive,
                            onCheckedChange = { enabled -> coroutineScope.launch { IncognitoModeManager.setEnabled(context, enabled) } },
                        )
                        IconButton(onClick = onSearchClick) {
                            Icon(
                                Icons.Outlined.Search,
                                contentDescription = stringResource(R.string.search),
                            )
                        }
                    },
                )
                if (homeFeedEnabled && chips.chips.size > 1) {
                    HomeChipRow(
                        state = chips,
                        onSelect = { key ->
                            coroutineScope.launch { headerState.show(headerSpec) }
                            viewModel.selectChip(key)
                        },
                    )
                }
            },
        ) { topPadding ->
            ResettableHomePullToRefreshBox(
                resetKey = uiState.isLoading && uiState.videos.isEmpty(),
                isRefreshing = if (chips.isAll) uiState.isRefreshing else chips.isRefreshing,
                onRefresh = { if (chips.isAll) viewModel.refreshFeed() else viewModel.refreshSelectedChip() },
                indicatorTopPadding = topPadding,
                modifier = Modifier.fillMaxSize(),
            ) {
                CompositionLocalProvider(LocalVideoCardThumbnailOverlay provides previewOverlay) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        HomeFeedBody(
                            viewModel = viewModel,
                            uiState = uiState,
                            chips = chips,
                            gridStates = gridStates,
                            feedLayout = rememberFeedGridLayout(maxWidth, homeFeedColumns, cardStyle = videoCardStyle),
                            isListView = homeViewMode == HomeViewMode.LIST,
                            homeFeedEnabled = homeFeedEnabled,
                            onVideoClick = openVideo,
                            onPlayMix = onPlayMix,
                            onShortClick = onShortClick,
                            onNavigateToHistory = onNavigateToHistory,
                            onOpenShortsFeed = onOpenShortsFeed,
                            topPadding = topPadding,
                            headerOffsetPx = { headerState.headerOffsetPx },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun IncognitoToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    IconToggleButton(
        checked = checked,
        onCheckedChange = { enabled ->
            haptic.performHapticFeedback(if (enabled) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
            onCheckedChange(enabled)
        },
        shapes = IconButtonDefaults.toggleableShapes(),
    ) {
        Icon(
            Icons.Outlined.VisibilityOff,
            contentDescription = stringResource(R.string.incognito_mode_title),
        )
    }
}

// Deliberately not data/model's VideoHistoryEntry.toVideo(): that one carries isShort, which would
// reroute a resumed short to the Shorts player instead of the video player.
internal fun VideoHistoryEntry.toResumeVideo(): Video =
    Video(
        id = videoId,
        title = title,
        channelName = channelName,
        channelId = channelId,
        thumbnailUrl = thumbnailUrl,
        duration = (duration / MILLIS_PER_SECOND).toInt(),
        viewCount = 0L,
        uploadDate = "",
    )

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ResettableHomePullToRefreshBox(
    resetKey: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    indicatorTopPadding: Dp,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    key(resetKey) {
        MixTubePullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            indicatorTopPadding = indicatorTopPadding,
            modifier = modifier,
            content = content,
        )
    }
}
