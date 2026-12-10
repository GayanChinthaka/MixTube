package com.pokerlanka.mixtube.ui

import com.pokerlanka.mixtube.ui.components.layout.navigation.MixTubeTab
import com.pokerlanka.mixtube.ui.components.layout.navigation.NavigationVisibility
import com.pokerlanka.mixtube.ui.components.layout.navigation.visibleMixTubeTabs
import com.pokerlanka.mixtube.ui.screens.update.UPDATE_ROUTE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationDestinationsTest {
    @Test
    fun tabRootsMapToTheirTab() {
        MixTubeTab.entries.filter { it != MixTubeTab.Shorts }.forEach { tab ->
            assertEquals(tab, mixTubeTabForDestination(tab.route, shortsSourceArg = null))
        }
    }

    @Test
    fun onlyTheShortsFeedIsTheShortsTab() {
        assertEquals(MixTubeTab.Shorts, mixTubeTabForDestination(SHORTS_ROUTE_PATTERN, shortsSourceArg = null))
        assertEquals(MixTubeTab.Shorts, mixTubeTabForDestination(SHORTS_ROUTE_PATTERN, shortsSourceArg = "feed"))
        assertNull(mixTubeTabForDestination(SHORTS_ROUTE_PATTERN, shortsSourceArg = "feed:dQw4w9WgXcQ"))
        assertNull(mixTubeTabForDestination(SHORTS_ROUTE_PATTERN, shortsSourceArg = "saved:"))
    }

    @Test
    fun aVideoOpenedFromShortsPlaysOverTheFirstOtherTab() {
        assertEquals(MixTubeTab.Explore, exitTab(listOf(MixTubeTab.Shorts, MixTubeTab.Explore, MixTubeTab.Library), MixTubeTab.Shorts))
        assertEquals(MixTubeTab.Home, exitTab(listOf(MixTubeTab.Home, MixTubeTab.Shorts), MixTubeTab.Shorts))
        assertEquals(MixTubeTab.Home, exitTab(listOf(MixTubeTab.Shorts), MixTubeTab.Shorts))
        assertEquals(MixTubeTab.Home, exitTab(emptyList(), MixTubeTab.Shorts))
    }

    @Test
    fun backFromSearchAsTheOpeningTabLandsOnAVisibleTab() {
        val homeHidden =
            visibleMixTubeTabs(listOf(5, 0, 3, 4), NavigationVisibility(home = false, shorts = false, search = true))
        assertEquals(MixTubeTab.Search, homeHidden.first())
        assertEquals(MixTubeTab.Subscriptions, exitTab(homeHidden, MixTubeTab.Search))
    }

    @Test
    fun detailScreensAreNotTabRoots() {
        listOf("settings", "settings/content", "playlists", "playlist/{playlistId}", null).forEach { route ->
            assertNull(mixTubeTabForDestination(route, shortsSourceArg = null))
        }
    }

    @Test
    fun routesFromOutsideTheGraphResolveToTheirTab() {
        assertEquals(MixTubeTab.Search, mixTubeTabForRoute("search", downloadsTab = false))
        listOf("downloads", "history", "music", "musicPlayer/abc", "settings").forEach { route ->
            assertNull(mixTubeTabForRoute(route, downloadsTab = false))
        }
    }

    @Test
    fun theDownloadsPageOpensAsTheTabOnlyWhenTheBarHasIt() {
        assertEquals(MixTubeTab.Downloads, mixTubeTabForRoute("downloads", downloadsTab = true))
        assertNull(mixTubeTabForRoute("downloads", downloadsTab = false))
        assertNull(mixTubeTabForDestination("downloads", shortsSourceArg = null))
    }

    @Test
    fun searchIsTheOnlyTabWithoutTheBar() {
        MixTubeTab.entries.forEach { tab -> assertEquals(tab != MixTubeTab.Search, tab.showsNavigationBar()) }
        assertFalse((null as MixTubeTab?).showsNavigationBar())
        assertTrue(MixTubeTab.Home.showsNavigationBar())
    }

    @Test
    fun theSwitchPutsTheBarOnSearchOnly() {
        MixTubeTab.entries.forEach { tab -> assertTrue(tab.showsNavigationBar(onSearch = true)) }
        assertFalse((null as MixTubeTab?).showsNavigationBar(onSearch = true))
    }

    @Test
    fun onlyChannelIdsAreBrowsedDirectly() {
        assertEquals("UCXuqSBlHAE6Xw-yeJA0Tunw", youtubeChannelBrowseId("UCXuqSBlHAE6Xw-yeJA0Tunw"))
        assertEquals("UCXuqSBlHAE6Xw-yeJA0Tunw", youtubeChannelBrowseId("https://m.youtube.com/channel/UCXuqSBlHAE6Xw-yeJA0Tunw?si=abc"))
        assertNull(youtubeChannelBrowseId("@LinusTechTips"))
        assertNull(youtubeChannelBrowseId("https://www.youtube.com/@LinusTechTips"))
        assertNull(youtubeChannelBrowseId("https://www.youtube.com/c/LinusTechTips"))
        assertNull(youtubeChannelBrowseId(" "))
    }

    @Test
    fun channelHandlesUseHandleUrls() {
        assertEquals("https://www.youtube.com/@flow", youtubeChannelUrl("@flow"))
        assertEquals("https://www.youtube.com/@flow", youtubeChannelUrl("flow"))
        assertEquals(
            "https://www.youtube.com/channel/UC123",
            youtubeChannelUrl("UC123"),
        )
    }

    @Test
    fun malformedHandleChannelUrlsAreRepaired() {
        assertEquals(
            "https://www.youtube.com/@flow",
            youtubeChannelUrl("https://youtube.com/channel/@flow"),
        )
        assertEquals(
            "https://www.youtube.com/@flow",
            youtubeChannelUrl("https://m.youtube.com/@flow/videos"),
        )
    }

    @Test
    fun channelRoutesEncodeCanonicalUrls() {
        assertEquals(
            "channel?url=https%3A%2F%2Fwww.youtube.com%2F%40flow",
            youtubeChannelRoute("@flow"),
        )
    }

    @Test
    fun aTabTappedOnSearchOpenedAsAPageLeavesSearchFirst() {
        MixTubeTab.entries.filter { it != MixTubeTab.Search }.forEach { tapped ->
            assertEquals(
                TabTap.LEAVE_SEARCH,
                tabTapAction(tapped, MixTubeTab.Search, selectedTab = MixTubeTab.Home, searchIsTab = false, startTab = MixTubeTab.Home),
            )
        }
    }

    @Test
    fun withASearchTabInTheBarOtherTabsSwitchAndKeepItsResults() {
        assertEquals(
            TabTap.SWITCH,
            tabTapAction(
                MixTubeTab.Explore,
                MixTubeTab.Search,
                selectedTab = MixTubeTab.Search,
                searchIsTab = true,
                startTab = MixTubeTab.Home,
            ),
        )
        assertEquals(
            TabTap.SCROLL_TO_TOP,
            tabTapAction(
                MixTubeTab.Search,
                MixTubeTab.Search,
                selectedTab = MixTubeTab.Search,
                searchIsTab = true,
                startTab = MixTubeTab.Home,
            ),
        )
    }

    @Test
    fun theStartTabLeavesTheSearchTabLikeBack() {
        assertEquals(
            TabTap.LEAVE_SEARCH,
            tabTapAction(
                MixTubeTab.Home,
                MixTubeTab.Search,
                selectedTab = MixTubeTab.Search,
                searchIsTab = true,
                startTab = MixTubeTab.Home,
            ),
        )
        assertEquals(
            TabTap.LEAVE_SEARCH,
            tabTapAction(
                MixTubeTab.Explore,
                MixTubeTab.Search,
                selectedTab = MixTubeTab.Search,
                searchIsTab = true,
                startTab = MixTubeTab.Explore,
            ),
        )
        assertEquals(
            TabTap.SCROLL_TO_TOP,
            tabTapAction(
                MixTubeTab.Search,
                MixTubeTab.Search,
                selectedTab = MixTubeTab.Search,
                searchIsTab = true,
                startTab = MixTubeTab.Search,
            ),
        )
    }

    @Test
    fun theTabAlreadyOnItsFirstScreenScrollsToTheTop() {
        assertEquals(
            TabTap.SCROLL_TO_TOP,
            tabTapAction(MixTubeTab.Home, MixTubeTab.Home, selectedTab = MixTubeTab.Home, searchIsTab = false, startTab = MixTubeTab.Home),
        )
        assertEquals(
            TabTap.SCROLL_TO_TOP,
            tabTapAction(
                MixTubeTab.Explore,
                MixTubeTab.Explore,
                selectedTab = MixTubeTab.Explore,
                searchIsTab = true,
                startTab = MixTubeTab.Home,
            ),
        )
    }

    @Test
    fun theHighlightedTabOnAPageInsideItGoesBackToItsFirstScreen() {
        assertEquals(
            TabTap.POP_TO_ROOT,
            tabTapAction(
                MixTubeTab.Home,
                currentTab = null,
                selectedTab = MixTubeTab.Home,
                searchIsTab = false,
                startTab = MixTubeTab.Home,
            ),
        )
        assertEquals(
            TabTap.SWITCH,
            tabTapAction(
                MixTubeTab.Explore,
                currentTab = null,
                selectedTab = MixTubeTab.Home,
                searchIsTab = false,
                startTab = MixTubeTab.Home,
            ),
        )
    }

    @Test
    fun anotherTabSwitches() {
        assertEquals(
            TabTap.SWITCH,
            tabTapAction(
                MixTubeTab.Explore,
                MixTubeTab.Home,
                selectedTab = MixTubeTab.Home,
                searchIsTab = false,
                startTab = MixTubeTab.Home,
            ),
        )
    }

    @Test
    fun innerPagesKeepTheBarOnlyWhenAskedFor() {
        assertTrue(navigationBarShown(null, "channel?url={channelUrl}", onSearch = false, onInnerPages = true))
        assertTrue(navigationBarShown(null, "playlist/{playlistId}", onSearch = false, onInnerPages = true))
        assertFalse(navigationBarShown(null, "channel?url={channelUrl}", onSearch = false, onInnerPages = false))
    }

    @Test
    fun settingsPlayersAndFullScreenFlowsNeverGetTheBar() {
        listOf("settings?target={target}", EQUALIZER_ROUTE, UPDATE_ROUTE, "player/{videoId}")
            .forEach { route -> assertFalse(route, navigationBarShown(null, route, onSearch = true, onInnerPages = true)) }
    }

    @Test
    fun tabRootsAndSearchKeepTheirOwnRules() {
        assertTrue(navigationBarShown(MixTubeTab.Home, "home", onSearch = false, onInnerPages = false))
        assertFalse(navigationBarShown(MixTubeTab.Search, "search", onSearch = false, onInnerPages = true))
        assertTrue(navigationBarShown(MixTubeTab.Search, "search", onSearch = true, onInnerPages = false))
    }

    @Test
    fun everySearchPageIsTheSearchTab() {
        assertEquals(
            MixTubeTab.Search,
            mixTubeTabForDestination(com.pokerlanka.mixtube.ui.screens.search.SEARCH_ROUTE_PATTERN, shortsSourceArg = null),
        )
    }
}
