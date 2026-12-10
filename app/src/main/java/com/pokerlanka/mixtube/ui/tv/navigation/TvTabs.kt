package com.pokerlanka.mixtube.ui.tv.navigation

import androidx.compose.runtime.Immutable
import com.pokerlanka.mixtube.ui.components.layout.navigation.MixTubeTab
import com.pokerlanka.mixtube.ui.components.layout.navigation.NavigationVisibility
import com.pokerlanka.mixtube.ui.components.layout.navigation.resolveDefaultMixTubeTab
import com.pokerlanka.mixtube.ui.components.layout.navigation.visibleMixTubeTabs

/** The rail's foot: Settings is a TV root destination, not a tab the user orders. */
const val TV_SETTINGS_ROUTE = "settings"

/** The rail's tabs in the user's order, and the tab the app opens on. */
@Immutable
data class TvNavigation(
    val tabs: List<MixTubeTab>,
    val startTab: MixTubeTab,
) {
    val rootRoutes: Set<String> get() = tabs.mapTo(mutableSetOf(), MixTubeTab::route) + TV_SETTINGS_ROUTE
}

/**
 * The user's tabs as TV shows them. Shorts and Explore stay off TV, and Search is always on: a phone
 * keeps it in the top bar, which TV does not have.
 */
fun tvNavigation(
    order: List<Int>,
    defaultTabId: Int,
    visibility: NavigationVisibility,
): TvNavigation {
    val tvVisibility = visibility.copy(shorts = false, search = true, categories = false)
    return TvNavigation(
        tabs = visibleMixTubeTabs(order, tvVisibility),
        startTab = resolveDefaultMixTubeTab(defaultTabId, order, tvVisibility),
    )
}
