package com.pokerlanka.mixtube.ui

import android.app.Activity
import android.app.ActivityManager
import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.pokerlanka.mixtube.data.local.NavBarLook
import com.pokerlanka.mixtube.data.local.NavBarScroll
import com.pokerlanka.mixtube.data.local.NavBarStyle
import com.pokerlanka.mixtube.data.local.PlayerPreferences
import com.pokerlanka.mixtube.player.EnhancedPlayerManager
import com.pokerlanka.mixtube.player.GlobalPlayerState
import com.pokerlanka.mixtube.player.IncognitoModeManager
import com.pokerlanka.mixtube.player.SleepTimerManager
import com.pokerlanka.mixtube.sync2.service.LinkedCatchUp
import com.pokerlanka.mixtube.ui.components.equalizer.LocalEqualizerState
import com.pokerlanka.mixtube.ui.components.layout.LocalMixTubeBottomInsets
import com.pokerlanka.mixtube.ui.components.layout.LocalMixTubeSnackbarHostState
import com.pokerlanka.mixtube.ui.components.layout.navigation.MixTubeNavigationChrome
import com.pokerlanka.mixtube.ui.components.layout.navigation.MixTubeNavigationDefaults
import com.pokerlanka.mixtube.ui.components.layout.navigation.MixTubeTab
import com.pokerlanka.mixtube.ui.components.layout.navigation.NavigationVisibility
import com.pokerlanka.mixtube.ui.components.layout.navigation.mixTubeUsesNavigationRail
import com.pokerlanka.mixtube.ui.components.layout.navigation.rememberMixTubeNavigationScrollState
import com.pokerlanka.mixtube.ui.components.layout.navigation.resolveDefaultMixTubeTab
import com.pokerlanka.mixtube.ui.components.layout.navigation.visibleMixTubeTabs
import com.pokerlanka.mixtube.ui.components.layout.topbar.ProvideMixTubeGlobalActions
import com.pokerlanka.mixtube.ui.components.settings.SettingsDestination
import com.pokerlanka.mixtube.ui.components.settings.SettingsTarget
import com.pokerlanka.mixtube.ui.components.shared.LocalMediaOpenOrigins
import com.pokerlanka.mixtube.ui.components.shared.MediaOpenOrigins
import com.pokerlanka.mixtube.ui.components.shared.MixTubeLoadingIndicator
import com.pokerlanka.mixtube.ui.components.shared.MixTubeSharedTransitions
import com.pokerlanka.mixtube.ui.components.shared.SubscriptionBellAlerts
import com.pokerlanka.mixtube.ui.components.videoplayer.PlayerSheetValue
import com.pokerlanka.mixtube.ui.components.videoplayer.rememberPlayerDraggableState
import com.pokerlanka.mixtube.ui.screens.equalizer.EqualizerViewModel
import com.pokerlanka.mixtube.ui.screens.home.HomeViewModel
import com.pokerlanka.mixtube.ui.screens.notifications.NotificationViewModel
import com.pokerlanka.mixtube.ui.screens.player.VideoPlayerViewModel
import com.pokerlanka.mixtube.ui.screens.playon.PlayOnHost
import com.pokerlanka.mixtube.ui.screens.playon.remoteSlot
import com.pokerlanka.mixtube.ui.screens.sync.linked.LinkedSyncAlerts
import com.pokerlanka.mixtube.ui.screens.update.UPDATE_ROUTE
import com.pokerlanka.mixtube.ui.screens.update.UpdateLaunchEffect
import com.pokerlanka.mixtube.ui.theme.ThemeMode
import com.pokerlanka.mixtube.ui.theme.ThemeVariant
import com.pokerlanka.mixtube.ui.utils.rememberPowerSaveMode
import com.pokerlanka.mixtube.ui.utils.rememberTouchExplorationEnabled
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

@UnstableApi
@Composable
fun MixTubeApp(
    currentTheme: ThemeMode,
    themeVariant: ThemeVariant,
    systemLightThemeMode: ThemeMode,
    systemDarkThemeMode: ThemeMode,
    deeplinkVideoId: String? = null,
    isShort: Boolean = false,
    isSharedLink: Boolean = false,
    onDeeplinkConsumed: () -> Unit = {},
    pendingRoute: String? = null,
    onPendingRouteConsumed: () -> Unit = {},
    downloadVideoId: String? = null,
    onDownloadConsumed: () -> Unit = {},
    onStartDestinationKnown: () -> Unit = {},
) {
    val context = LocalContext.current
    val activity = context as? androidx.activity.ComponentActivity
    val navController = rememberNavController()
    val snackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }

    val playerViewModel: VideoPlayerViewModel = hiltViewModel(activity!!)
    // Activity-scoped so the unread badge has exactly one collector for the whole shell.
    val notificationViewModel: NotificationViewModel = hiltViewModel(activity)
    val equalizerViewModel: EqualizerViewModel = hiltViewModel(activity)
    val playerUiStateResult = playerViewModel.uiState.collectAsStateWithLifecycle()
    val playerUiState by playerUiStateResult

    val preferences = remember { PlayerPreferences(context) }
    val isHomeNavigationEnabled by preferences.homeNavigationEnabled.collectAsState(initial = true)
    val isShortsNavigationEnabled by preferences.effectiveShortsNavigationEnabled.collectAsState(initial = true)
    val isSearchNavigationEnabled by preferences.searchNavigationEnabled.collectAsState(initial = false)
    val isCategoriesNavigationEnabled by preferences.categoriesNavigationEnabled.collectAsState(initial = false)
    val isDownloadsNavigationEnabled by preferences.downloadsNavigationEnabled.collectAsState(initial = false)
    val disableShortsPlayer by preferences.effectiveDisableShortsPlayer.collectAsState(initial = false)
    val navTabOrder by preferences.navTabOrder.collectAsState(initial = com.pokerlanka.mixtube.data.local.DEFAULT_NAV_TAB_ORDER)
    val defaultNavTabIndex by preferences.defaultNavTabIndex.collectAsState(initial = 0)
    val subscriptionRefreshOnStartup by preferences.subscriptionRefreshOnStartup.collectAsState(initial = false)
    val bottomNavHideOnScroll by preferences.bottomNavHideOnScroll.collectAsState(initial = true)
    val bottomNavLook by preferences.bottomNavLook.collectAsState(initial = NavBarLook())
    val searchShowsNavBar by preferences.searchShowsNavBar.collectAsState(initial = false)
    val innerPagesShowNavBar by preferences.innerPagesShowNavBar.collectAsState(initial = false)
    val sleepTimerCloseAppOnExpiry by preferences.sleepTimerCloseAppOnExpiry.collectAsState(
        initial = SleepTimerManager.preferredCloseAppOnExpiry,
    )
    val navigationVisibility =
        NavigationVisibility(
            home = isHomeNavigationEnabled,
            shorts = isShortsNavigationEnabled,
            search = isSearchNavigationEnabled,
            categories = isCategoriesNavigationEnabled,
            downloads = isDownloadsNavigationEnabled,
        )
    val navigationTabs = remember(navTabOrder, navigationVisibility) { visibleMixTubeTabs(navTabOrder, navigationVisibility) }
    val defaultTab = resolveDefaultMixTubeTab(defaultNavTabIndex, navTabOrder, navigationVisibility)
    val defaultStartRoute = defaultTab.route
    val currentNavigationTabs by rememberUpdatedState(navigationTabs)
    val lowRamDevice = remember(context) { context.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true }
    val reducedNavMotion by rememberUpdatedState(lowRamDevice || rememberPowerSaveMode())
    val navTransitions =
        remember {
            MixTubeNavTransitions(searchIsTab = { MixTubeTab.Search in currentNavigationTabs }, reducedMotion = { reducedNavMotion })
        }
    val currentStartRoute by rememberUpdatedState(defaultStartRoute)
    val openDownloads = remember(navController) { { navController.openDownloads(currentNavigationTabs, currentStartRoute) } }

    // Mini Player Customizations
    val miniPlayerScale by preferences.miniPlayerScale.collectAsState(initial = 0.45f)
    val miniPlayerShowSkipControls by preferences.miniPlayerShowSkipControls.collectAsState(initial = false)
    val miniPlayerShowNextPrevControls by preferences.miniPlayerShowNextPrevControls.collectAsState(initial = false)

    // Set from the back stack, never by a page while it composes: a page leaving during a
    // transition would write its own key back over the one arriving.
    val currentRoute = remember { mutableStateOf(defaultStartRoute) }
    LaunchedEffect(navController) {
        navController.currentBackStackEntryFlow.collect { entry ->
            routeKeyFor(entry.destination.route)?.let { currentRoute.value = it }
        }
    }

    var startReady by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        LinkedCatchUp.await()
        IncognitoModeManager.initialize(context)
        startReady = true
        onStartDestinationKnown()
    }

    MixTubeAppSideEffects(
        snackbarHostState = snackbarHostState,
        sleepTimerCloseAppOnExpiry = sleepTimerCloseAppOnExpiry,
        subscriptionRefreshOnStartup = subscriptionRefreshOnStartup,
    )

    HandleIncomingVideo(deeplinkVideoId, isShort, isSharedLink, navController, preferences, onDeeplinkConsumed)
    HandleIncomingDownload(downloadVideoId, onDownloadConsumed)
    OfflineMonitor(context, snackbarHostState, currentRoute, openDownloads)

    val currentEntry by navController.currentBackStackEntryAsState()
    val statusBarHero = remember { StatusBarHeroState() }
    val currentTab = currentEntry?.mixTubeTab()
    val selectedTab by rememberSelectedMixTubeTab(navController, defaultTab) { currentNavigationTabs }
    val usesNavigationRail = mixTubeUsesNavigationRail()
    var navigationRailWidth by remember { mutableStateOf(0.dp) }
    var navigationBarHeight by remember { mutableStateOf(MixTubeNavigationDefaults.BarHeight) }

    MixTubeStartTabEffects(
        navController = navController,
        currentRoute = currentRoute,
        defaultTab = defaultTab,
        isHomeNavigationEnabled = isHomeNavigationEnabled,
        startReady = startReady,
    )

    val navScrollState =
        rememberMixTubeNavigationScrollState(
            // A screen reader exploring by touch would otherwise land on a bar that has moved off screen.
            hideOnScroll = bottomNavHideOnScroll && !usesNavigationRail && !rememberTouchExplorationEnabled(),
            routeKey = currentEntry?.id ?: currentRoute.value,
            locked = currentRoute.value == SHORTS_ROUTE_KEY,
        )

    val isInPipMode by GlobalPlayerState.isInPipMode.collectAsState()
    val currentVideo by GlobalPlayerState.currentVideo.collectAsState()
    val isShortsPlayerRoute = currentRoute.value == SHORTS_ROUTE_KEY

    LaunchedEffect(isShortsPlayerRoute) {
        if (isShortsPlayerRoute) {
            EnhancedPlayerManager.getInstance().pause()
            GlobalPlayerState.hideMiniPlayer()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val screenHeightPx = constraints.maxHeight.toFloat()

        val navBarBottomInset = WindowInsets.navigationBars.getBottom(density)

        val playerSheetState = rememberPlayerDraggableState()
        val mediaOpenOrigins = remember { MediaOpenOrigins() }
        val playerVisibleState = remember { mutableStateOf(false) }
        var playerVisible by playerVisibleState

        val collapseExpandedPlayers: () -> Unit =
            remember(playerSheetState) {
                {
                    if (playerSheetState.currentValue == PlayerSheetValue.Expanded) playerSheetState.collapse()
                }
            }
        val currentShortsExitRoute by rememberUpdatedState(exitTab(navigationTabs, MixTubeTab.Shorts).route)
        val mediaNavigator =
            remember(navController, collapseExpandedPlayers) {
                MixTubeMediaNavigator(navController, collapseExpandedPlayers) { currentShortsExitRoute }
            }
        // A page opened from another app would otherwise land under an expanded player.
        HandlePendingRoute(
            pendingRoute,
            navController,
            defaultStartRoute,
            // Read from the setting itself: a widget opening a cold start runs before the bar's state has loaded.
            downloadsTab = { preferences.downloadsNavigationEnabled.first() },
            onPendingRouteConsumed,
            onBeforeNavigate = collapseExpandedPlayers,
        )

        val activeVideo = playerUiState.cachedVideo

        MixTubePlayerSessionEffects(
            playerSheetState = playerSheetState,
            playerViewModel = playerViewModel,
            playerUiStateResult = playerUiStateResult,
            playerVisibleState = playerVisibleState,
            isInPipMode = isInPipMode,
            openOrigins = mediaOpenOrigins,
        )

        ApplyStatusBarStyle(
            themeMode = currentTheme,
            themeVariant = themeVariant,
            systemLightThemeMode = systemLightThemeMode,
            systemDarkThemeMode = systemDarkThemeMode,
            isFullscreen = false,
            isShortsPlayer = isShortsPlayerRoute,
            videoPlayerExpanded = playerVisible && playerSheetState.currentValue == PlayerSheetValue.Expanded,
            heroUnderStatusBar = statusBarHero.heroUnderStatusBar && playerSheetState.currentValue != PlayerSheetValue.Expanded,
            pageUnderStatusBar = statusBarHero.pageUnderStatusBar,
        )

        LaunchedEffect(isInPipMode) {
            if (!isInPipMode) return@LaunchedEffect
            navController.awaitGraph()
            val video = currentVideo
            val route = currentRoute.value
            if (route != SHORTS_ROUTE_KEY && !route.startsWith("player") && video != null) {
                navController.navigate("player/${video.id}")
            }
        }

        val remote = remoteSlot()
        val activeMiniPlayer =
            resolveActiveMiniPlayer(
                hasVideo = playerUiState.cachedVideo != null,
                videoVisible = playerVisible,
                videoInBackground = playerUiState.isBackgroundPlaybackMode,
                onShortsPlayer = isShortsPlayerRoute,
                remoteSession = remote.session,
            )
        val isPlayerCoveringContent = playerVisible && playerSheetState.currentValue == PlayerSheetValue.Expanded
        val barOnScreen = navigationBarShown(currentTab, currentEntry?.destination?.route, searchShowsNavBar, innerPagesShowNavBar)
        val showBottomNav = !isInPipMode && barOnScreen && !isPlayerCoveringContent
        // The video player covers the bar rather than removing it, so the bar can ride the collapse.
        val barComposed = !isInPipMode && barOnScreen
        val isBottomNavPresent = !usesNavigationRail && showBottomNav
        val isBottomNavShown = isBottomNavPresent && navScrollState.isBarVisible
        // The rail is hidden only where content goes truly full screen; the expanded players cover
        // it instead, so opening them never re-lays out the page beneath.
        val currentDestinationRoute = currentEntry?.destination?.route
        val isNavigationRailVisible =
            !isInPipMode &&
                startReady &&
                !(currentDestinationRoute == SHORTS_ROUTE_PATTERN && currentTab == null)
        val showVideoBar = activeMiniPlayer == ActiveMiniPlayer.VideoBar && !isInPipMode
        val showRemoteBar =
            !isInPipMode && remote.shows(activeMiniPlayer, activeVideo != null, isShortsPlayerRoute)
        val isMiniBarObscuringContent = showVideoBar || showRemoteBar
        val (bottomInsets, miniPlayerBounds, miniPlayerDock) =
            rememberMixTubeBottomChrome(
                barPresent = isBottomNavPresent,
                barShown = isBottomNavShown,
                miniPlayerShown = isMiniBarObscuringContent,
                systemBottomPx = navBarBottomInset,
                barHeight = if (usesNavigationRail) 0.dp else navigationBarHeight,
                containerWidthPx = constraints.maxWidth.toFloat(),
                railWidth = if (usesNavigationRail && isNavigationRailVisible) navigationRailWidth else 0.dp,
                navScrollState = navScrollState,
                miniPlayerBesideShrunkBar =
                    bottomNavLook.style == NavBarStyle.FLOATING && bottomNavLook.scroll == NavBarScroll.SHRINK && bottomNavLook.miniBeside,
            )
        MixTubeNavigationChrome(
            tabs = navigationTabs,
            selectedTab = selectedTab,
            onTabSelected = { tab ->
                val action =
                    tabTapAction(
                        tab,
                        currentTab,
                        selectedTab,
                        searchIsTab = MixTubeTab.Search in currentNavigationTabs,
                        startTab = defaultTab,
                    )
                if (action == TabTap.SCROLL_TO_TOP) {
                    TabScrollEventBus.emitScrollToTop(tab.route)
                } else {
                    currentRoute.value = tab.route
                    navController.tapTab(action, tab, selectedTab, defaultStartRoute)
                    if (action != TabTap.POP_TO_ROOT) navTransitions.markTabTap(navController.currentBackStackEntry?.id)
                }
            },
            barVisible = barComposed,
            barCovered = isPlayerCoveringContent,
            barCoveredFraction = { if (playerVisible) 1f - playerSheetState.fraction else 0f },
            barScrollState = navScrollState,
            barLook = bottomNavLook,
            railVisible = isNavigationRailVisible,
            onBarHeightChanged = { navigationBarHeight = it },
            onRailWidthChanged = { navigationRailWidth = it },
        ) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor =
                    if (isInPipMode) {
                        androidx.compose.ui.graphics.Color.Black
                    } else {
                        androidx.compose.material3.MaterialTheme.colorScheme.background
                    },
                // Pages run under the bottom chrome and clear it themselves through LocalMixTubeBottomInsets.
                contentWindowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            ) { paddingValues ->
                val layoutDirection = LocalLayoutDirection.current
                val contentPadding =
                    if (
                        isShortsPlayerRoute
                    ) {
                        PaddingValues(
                            start = paddingValues.calculateStartPadding(layoutDirection),
                            top = 0.dp,
                            end = paddingValues.calculateEndPadding(layoutDirection),
                            bottom = bottomInsets.systemBottom,
                        )
                    } else {
                        paddingValues
                    }
                Box(
                    modifier =
                        Modifier
                            .padding(if (isInPipMode) PaddingValues(0.dp) else contentPadding)
                            .nestedScroll(navScrollState.nestedScrollConnection),
                ) {
                    if (startReady) {
                        val homeViewModel: HomeViewModel = hiltViewModel(activity!!)
                        LaunchedEffect(homeViewModel) {
                            homeViewModel.initialize(context.applicationContext)
                        }

                        ProvideMixTubeGlobalActions(
                            unreadNotifications = notificationViewModel.unreadCount,
                            onOpenNotifications = { navController.navigate("notifications") },
                            onOpenSettings = { navController.navigate("settings") },
                        ) {
                            CompositionLocalProvider(
                                *mediaNavigationLocals(mediaNavigator),
                                LocalMediaOpenOrigins provides mediaOpenOrigins,
                                LocalEqualizerState provides equalizerViewModel.state,
                                LocalMixTubeBottomInsets provides bottomInsets,
                                LocalMixTubeSnackbarHostState provides snackbarHostState,
                                LocalStatusBarHero provides statusBarHero,
                            ) {
                                SubscriptionBellAlerts(snackbarHostState)
                                LinkedSyncAlerts(snackbarHostState)
                                PlayOnHost(onManageDevices = { mediaNavigator.openSettings(SettingsTarget(SettingsDestination.SYNC)) })
                                MixTubeSharedTransitions(enabled = !lowRamDevice) {
                                    NavHost(
                                        navController = navController,
                                        startDestination = defaultStartRoute,
                                        enterTransition = navTransitions.enter,
                                        exitTransition = navTransitions.exit,
                                        popEnterTransition = navTransitions.popEnter,
                                        popExitTransition = navTransitions.popExit,
                                        predictivePopEnterTransition = navTransitions.predictivePopEnter,
                                        predictivePopExitTransition = navTransitions.predictivePopExit,
                                    ) {
                                        mixTubeAppGraph(
                                            navController = navController,
                                            mediaNavigator = mediaNavigator,
                                            currentRoute = currentRoute,
                                            playerSheetState = playerSheetState,
                                            homeViewModel = homeViewModel,
                                            playerViewModel = playerViewModel,
                                            playerUiStateResult = playerUiStateResult,
                                            playerVisibleState = playerVisibleState,
                                            disableShortsPlayer = disableShortsPlayer,
                                            defaultStartRoute = defaultStartRoute,
                                            openDownloads = openDownloads,
                                            searchExitTab = { exitTab(currentNavigationTabs, MixTubeTab.Search) },
                                            searchIsTab = { MixTubeTab.Search in currentNavigationTabs },
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        MixTubeLoadingIndicator()
                    }
                }
            }
        }

        val bottomPaddingTarget =
            if (isBottomNavShown) {
                navigationBarHeight + with(density) { navBarBottomInset.toDp() }
            } else {
                with(density) { navBarBottomInset.toDp() }
            }
        MixTubePlayerOverlays(
            navController = navController,
            mediaNavigator = mediaNavigator,
            playerViewModel = playerViewModel,
            playerUiStateResult = playerUiStateResult,
            playerVisibleState = playerVisibleState,
            playerSheetState = playerSheetState,
            activeVideo = activeVideo,
            isShortsPlayerRoute = isShortsPlayerRoute,
            bottomPadding = bottomPaddingTarget,
            startInset = if (usesNavigationRail && isNavigationRailVisible) navigationRailWidth else 0.dp,
            miniDock = miniPlayerDock,
            miniPlayerScale = miniPlayerScale,
            miniPlayerShowSkipControls = miniPlayerShowSkipControls,
            miniPlayerShowNextPrevControls = miniPlayerShowNextPrevControls,
            showVideoBar = showVideoBar,
            showRemoteBar = showRemoteBar,
            containerWidth = maxWidth,
            containerHeight = with(density) { screenHeightPx.toDp() },
            miniBarBounds = miniPlayerBounds,
            equalizerState = equalizerViewModel.state,
            bottomInsets = bottomInsets,
            openOrigins = mediaOpenOrigins,
            snackbarHostState = snackbarHostState,
        )

        androidx.compose.material3.SnackbarHost(
            hostState = snackbarHostState,
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp)
                    .offset {
                        val lift = bottomInsets.floatingBottomPx(this) + 12.dp.toPx()
                        IntOffset(0, -lift.roundToInt())
                    },
        )

        UpdateLaunchEffect(startReady = startReady) {
            navController.navigate(UPDATE_ROUTE) { launchSingleTop = true }
        }
    }
}
