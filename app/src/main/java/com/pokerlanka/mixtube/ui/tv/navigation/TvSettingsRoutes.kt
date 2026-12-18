package com.pokerlanka.mixtube.ui.tv.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.pokerlanka.mixtube.ui.components.settings.SettingsDestination
import com.pokerlanka.mixtube.ui.components.settings.SettingsTarget
import com.pokerlanka.mixtube.ui.screens.settings.SettingsHost
import com.pokerlanka.mixtube.ui.screens.settings.SettingsHostOptions
import com.pokerlanka.mixtube.ui.screens.sync.SyncScreen
import com.pokerlanka.mixtube.ui.screens.update.UPDATE_ROUTE
import com.pokerlanka.mixtube.ui.screens.update.UpdateScreen
import com.pokerlanka.mixtube.ui.tv.components.TvScreenFrame
import com.pokerlanka.mixtube.ui.tv.screens.TvRemoteGuideScreen

/** Settings, hosted from the phone with TV's own Sync and remote guide pages, and the screens it opens. */
internal fun NavGraphBuilder.tvSettingsRoutes(navController: NavHostController) {
    composable(TV_SETTINGS_ROUTE) { TvSettings(start = null, navController = navController) }
    composable(
        route = TvRoutes.SETTINGS_PAGE,
        arguments = listOf(navArgument(TvRoutes.SETTINGS_PAGE_ARG) { type = NavType.StringType }),
    ) { entry ->
        TvSettings(start = SettingsTarget.decode(entry.arguments?.getString(TvRoutes.SETTINGS_PAGE_ARG)), navController = navController)
    }
    composable(UPDATE_ROUTE) {
        TvScreenFrame { UpdateScreen(onClose = { navController.popBackStack() }) }
    }
}

@Composable
private fun TvSettings(
    start: SettingsTarget?,
    navController: NavHostController,
) {
    val options =
        remember {
            SettingsHostOptions(
                pages =
                    mapOf(
                        SettingsDestination.SYNC to { onBack -> SyncScreen(onBack = onBack, canScan = false) },
                        SettingsDestination.REMOTE_GUIDE to { onBack -> TvRemoteGuideScreen(onBack = onBack) },
                    ),
            )
        }
    TvScreenFrame {
        SettingsHost(
            start = start,
            onExit = { navController.popBackStack() },
            onOpenUpdate = { navController.navigate(UPDATE_ROUTE) },
            options = options,
        )
    }
}
