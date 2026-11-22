package com.pokerlanka.flow.ui

import com.pokerlanka.flow.ui.components.layout.navigation.DOWNLOADS_ROUTE
import com.pokerlanka.flow.ui.components.layout.navigation.DOWNLOADS_TAB_ROUTE
import com.pokerlanka.flow.ui.screens.recap.RecapRoutes
import com.pokerlanka.flow.ui.screens.search.SEARCH_ROUTE_PATTERN
import com.pokerlanka.flow.ui.screens.update.UPDATE_ROUTE

private val ROUTE_KEYS: Map<String, String> =
    mapOf(
        "onboarding" to "onboarding",
        "home" to "home",
        UPDATE_ROUTE to UPDATE_ROUTE,
        "notifications" to "notifications",
        SHORTS_ROUTE_PATTERN to SHORTS_ROUTE_KEY,
        "subscriptions" to "subscriptions",
        "library" to "library",
        SEARCH_ROUTE_PATTERN to "search",
        EQUALIZER_ROUTE to EQUALIZER_ROUTE,
        "categories" to "categories",
        "settings?target={target}" to "settings",
        RecapRoutes.STATS to "recap",
        RecapRoutes.STORY to "recap_story",
        "donations" to "donations",
        "channel?url={channelUrl}" to "channel",
        "history" to "history",
        "playlists?kind={kind}" to "playlists",
        "playlist/{playlistId}" to "playlist",
        "savedShorts" to "savedShorts",
        "localMedia" to "localMedia",
        WIDGET_PLAYLIST_ROUTE to "widgetPlaylist",
        DOWNLOADS_ROUTE to DOWNLOADS_ROUTE,
        DOWNLOADS_TAB_ROUTE to DOWNLOADS_TAB_ROUTE,
    )

/**
 * The shell's key for the screen at [route], or null for screens that leave the key as it was: a
 * player page keeps the key of the page that opened it, as it always has.
 */
internal fun routeKeyFor(route: String?): String? = route?.let(ROUTE_KEYS::get)
