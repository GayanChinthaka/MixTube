package com.pokerlanka.flow.ui.tv.navigation

import android.net.Uri
import com.pokerlanka.flow.ui.components.settings.SettingsTarget

/** Detail routes layered over the rail's root destinations. */
object TvRoutes {
    const val CHANNEL_ARG = "channelRef"
    const val CHANNEL = "channel?ref={$CHANNEL_ARG}"

    const val SETTINGS_PAGE_ARG = "target"
    const val SETTINGS_PAGE = "settingsPage/{$SETTINGS_PAGE_ARG}"

    const val PLAYLIST_ARG = "playlistId"
    const val PLAYLIST = "playlist/{$PLAYLIST_ARG}"

    const val HISTORY = "history"

    const val DOWNLOADS = "downloads"

    const val PLAYLISTS_KIND_ARG = "kind"
    const val PLAYLISTS = "playlists?kind={$PLAYLISTS_KIND_ARG}"

    const val DONATIONS = "donations"

    /** [channelRef] is a full channel URL (preferred) or a bare channel id. */
    fun channel(channelRef: String): String = "channel?ref=${Uri.encode(channelRef)}"

    fun playlists(): String = "playlists"

    fun playlist(playlistId: String): String = "playlist/${Uri.encode(playlistId)}"

    /** One settings page opened directly, such as Profiles from the rail's profile sheet. */
    fun settingsPage(target: SettingsTarget): String = "settingsPage/${Uri.encode(target.encode())}"
}
