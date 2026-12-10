package com.pokerlanka.mixtube.ui.tv.navigation

import com.google.common.truth.Truth.assertThat
import com.pokerlanka.mixtube.ui.components.layout.navigation.MixTubeTab
import com.pokerlanka.mixtube.ui.components.layout.navigation.NavigationVisibility
import org.junit.Test

class TvTabsTest {
    private val allOn = NavigationVisibility(home = true, shorts = true, search = true, categories = true)

    @Test
    fun `follows the user's order and leaves Shorts and Explore off`() {
        val order =
            listOf(
                MixTubeTab.Library,
                MixTubeTab.Shorts,
                MixTubeTab.Subscriptions,
                MixTubeTab.Explore,
                MixTubeTab.Home,
            ).map(MixTubeTab::id)

        val tabs = tvNavigation(order, defaultTabId = MixTubeTab.Home.id, visibility = allOn).tabs

        assertThat(tabs.take(3)).containsExactly(MixTubeTab.Library, MixTubeTab.Subscriptions, MixTubeTab.Home).inOrder()
        assertThat(tabs).containsNoneOf(MixTubeTab.Shorts, MixTubeTab.Explore)
    }

    @Test
    fun `always shows Search, which TV has nowhere else to put`() {
        val tabs = tvNavigation(emptyList(), MixTubeTab.Home.id, NavigationVisibility(search = false)).tabs

        assertThat(tabs).contains(MixTubeTab.Search)
    }

    @Test
    fun `hides the tabs the user hid`() {
        val tabs = tvNavigation(emptyList(), MixTubeTab.Home.id, NavigationVisibility(home = false)).tabs

        assertThat(tabs).doesNotContain(MixTubeTab.Home)
    }

    @Test
    fun `opens on the user's default tab, or the first tab when TV leaves it off`() {
        assertThat(tvNavigation(emptyList(), MixTubeTab.Library.id, allOn).startTab).isEqualTo(MixTubeTab.Library)

        val fromShorts = tvNavigation(emptyList(), MixTubeTab.Shorts.id, allOn)
        assertThat(fromShorts.startTab).isEqualTo(fromShorts.tabs.first())
    }

    @Test
    fun `roots are the tabs plus Settings`() {
        val navigation = tvNavigation(emptyList(), MixTubeTab.Home.id, allOn)

        assertThat(navigation.rootRoutes).containsExactlyElementsIn(navigation.tabs.map(MixTubeTab::route) + TV_SETTINGS_ROUTE)
    }
}
