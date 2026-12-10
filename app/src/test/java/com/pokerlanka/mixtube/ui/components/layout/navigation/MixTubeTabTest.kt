package com.pokerlanka.mixtube.ui.components.layout.navigation

import com.pokerlanka.mixtube.data.local.DEFAULT_NAV_TAB_ORDER
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MixTubeTabTest {
    @Test
    fun hiddenHomeFallsBackToFirstVisibleDestination() {
        val visibility = NavigationVisibility(home = false, shorts = false)

        val resolved =
            resolveDefaultMixTubeTab(
                preferredId = MixTubeTab.Home.id,
                order = listOf(0, 4, 3, 1, 2, 5, 6),
                visibility = visibility,
            )

        assertEquals(MixTubeTab.Library, resolved)
        assertFalse(visibleMixTubeTabs(listOf(0, 4, 3), visibility).contains(MixTubeTab.Home))
    }

    @Test
    fun reEnabledHomeRestoresAHomeDefault() {
        val resolved =
            resolveDefaultMixTubeTab(
                preferredId = MixTubeTab.Home.id,
                order = listOf(3, 0, 4),
                visibility = NavigationVisibility(home = true),
            )

        assertEquals(MixTubeTab.Home, resolved)
    }

    @Test
    fun tabsFollowTheSavedOrder() {
        val tabs =
            visibleMixTubeTabs(
                order = listOf(4, 3, 1, 0),
                visibility = NavigationVisibility(),
            )

        assertEquals(
            listOf(MixTubeTab.Library, MixTubeTab.Subscriptions, MixTubeTab.Shorts, MixTubeTab.Home),
            tabs,
        )
    }

    @Test
    fun aSavedOrderMissingNewerTabsAppendsThemInDefaultOrder() {
        val tabs =
            visibleMixTubeTabs(
                order = listOf(3, 0),
                visibility = NavigationVisibility(search = true, categories = true),
            )

        assertEquals(
            listOf(
                MixTubeTab.Subscriptions,
                MixTubeTab.Home,
                MixTubeTab.Shorts,
                MixTubeTab.Library,
                MixTubeTab.Search,
                MixTubeTab.Explore,
            ),
            tabs,
        )
    }

    @Test
    fun unknownPersistedIdsAreIgnored() {
        val tabs = visibleMixTubeTabs(order = listOf(42, 4, -1, 3), visibility = NavigationVisibility())

        assertEquals(MixTubeTab.Library, tabs.first())
        assertEquals(tabs.distinct(), tabs)
    }

    @Test
    fun persistedIdsNeverChange() {
        assertEquals(DEFAULT_NAV_TAB_ORDER, MixTubeTab.entries.map(MixTubeTab::id))
        MixTubeTab.entries.forEach { tab -> assertEquals(tab, MixTubeTab.fromId(tab.id)) }
    }

    /**
     * Settings and Notifications live in the top bar of every root destination, which only works if
     * a root destination always exists. Subscriptions and Library are unconditional in
     * [visibleMixTubeTabs]; this pins that down so hiding tabs can never orphan those screens.
     */
    @Test
    fun everyVisibilityCombinationKeepsAnUnhideableRootDestination() {
        val orders =
            listOf(
                DEFAULT_NAV_TAB_ORDER,
                listOf(6, 5, 4, 3, 1, 0),
                listOf(4, 3),
                emptyList(),
            )

        for (bits in 0 until 32) {
            val visibility =
                NavigationVisibility(
                    home = bits and 1 != 0,
                    shorts = bits and 2 != 0,
                    search = bits and 8 != 0,
                    categories = bits and 16 != 0,
                )

            for (order in orders) {
                val visible = visibleMixTubeTabs(order, visibility)
                assertTrue(
                    "no unhideable root destination for $visibility / $order",
                    visible.contains(MixTubeTab.Subscriptions) || visible.contains(MixTubeTab.Library),
                )

                val resolved = resolveDefaultMixTubeTab(MixTubeTab.Home.id, order, visibility)
                assertTrue(
                    "resolved default $resolved is not visible for $visibility / $order",
                    visible.contains(resolved),
                )
            }
        }
    }

    @Test
    fun theDownloadsTabIsOffUntilTurnedOn() {
        assertFalse(MixTubeTab.Downloads in visibleMixTubeTabs(DEFAULT_NAV_TAB_ORDER, NavigationVisibility()))
        assertEquals(
            MixTubeTab.Downloads,
            visibleMixTubeTabs(listOf(3, 0), NavigationVisibility(downloads = true)).last(),
        )
    }
}
