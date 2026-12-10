package com.pokerlanka.mixtube.ui

import com.pokerlanka.mixtube.ui.components.layout.navigation.DOWNLOADS_ROUTE
import com.pokerlanka.mixtube.ui.components.layout.navigation.DOWNLOADS_TAB_ROUTE
import com.pokerlanka.mixtube.ui.components.layout.navigation.MixTubeTab
import com.pokerlanka.mixtube.ui.screens.recap.RecapRoutes
import com.pokerlanka.mixtube.ui.screens.search.SEARCH_ROUTE_PATTERN
import com.pokerlanka.mixtube.ui.screens.update.UPDATE_ROUTE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RouteKeysTest {
    @Test
    fun everyTabRootIsItsOwnKey() {
        MixTubeTab.entries.filter { it != MixTubeTab.Shorts && it != MixTubeTab.Search }.forEach { tab ->
            assertEquals(tab.route, routeKeyFor(tab.route))
        }
    }

    @Test
    fun patternsWithArgumentsUseTheirShortKey() {
        assertEquals(SHORTS_ROUTE_KEY, routeKeyFor(SHORTS_ROUTE_PATTERN))
        assertEquals("search", routeKeyFor(SEARCH_ROUTE_PATTERN))
        assertEquals("settings", routeKeyFor("settings?target={target}"))
        assertEquals("channel", routeKeyFor("channel?url={channelUrl}"))
        assertEquals("playlist", routeKeyFor("playlist/{playlistId}"))
        assertEquals("playlists", routeKeyFor("playlists?kind={kind}"))
        assertEquals("recap", routeKeyFor(RecapRoutes.STATS))
        assertEquals("recap_story", routeKeyFor(RecapRoutes.STORY))
        assertEquals(UPDATE_ROUTE, routeKeyFor(UPDATE_ROUTE))
    }

    @Test
    fun theWidgetPlaylistEntryHasItsOwnKey() {
        assertEquals("widgetPlaylist", routeKeyFor(WIDGET_PLAYLIST_ROUTE))
    }

    @Test
    fun downloadsKeepsWhichEntryWasOpened() {
        assertEquals(DOWNLOADS_ROUTE, routeKeyFor(DOWNLOADS_ROUTE))
        assertEquals(DOWNLOADS_TAB_ROUTE, routeKeyFor(DOWNLOADS_TAB_ROUTE))
    }

    @Test
    fun pagesWithoutAKeyKeepThePreviousOne() {
        assertNull(routeKeyFor("player/{videoId}"))
        assertNull(routeKeyFor(null))
    }
}
