package com.pokerlanka.mixtube.ui.screens.settings.index

import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.ui.components.settings.SettingAvailability
import com.pokerlanka.mixtube.ui.components.settings.SettingEntry
import com.pokerlanka.mixtube.ui.components.settings.SettingsDestination

internal object HistoryIndex {
    private val page = SettingsDestination.HISTORY

    private fun entry(
        key: String,
        title: Int,
        summary: Int? = null,
        revealVia: String? = null,
    ) = SettingEntry(
        key = "history.$key",
        title = title,
        summary = summary,
        section = R.string.search_history_title,
        revealVia = revealVia,
        destination = page,
    )

    val incognito =
        SettingEntry(
            key = "history.incognito",
            title = R.string.incognito_mode_title,
            summary = R.string.incognito_mode_subtitle,
            destination = page,
            availability = SettingAvailability.NotOnTv,
        )
    val pauseWatchHistory =
        SettingEntry(
            key = "history.pause_watch_history",
            title = R.string.pause_watch_history_title,
            summary = R.string.pause_watch_history_subtitle,
            section = R.string.settings_section_watch_history,
            destination = page,
        )

    /** Only shown while signed in to YouTube, and phones only: TV has no sign-in. */
    val sendWatchHistory =
        SettingEntry(
            key = "history.send_watch_history",
            title = R.string.youtube_account_send_history,
            summary = R.string.youtube_account_send_history_summary,
            section = R.string.settings_section_watch_history,
            destination = page,
            availability = SettingAvailability.NotOnTv,
        )
    val save = entry("save", R.string.save_search_history_title, R.string.save_searches_subtitle)
    val suggestions = entry("suggestions", R.string.search_suggestions_title, R.string.show_suggestions_subtitle)
    val maxSize = entry("max_size", R.string.max_history_size_title)
    val autoDelete = entry("auto_delete", R.string.auto_delete_history_title)
    val retention = entry("retention", R.string.retention_period_title, revealVia = "history.auto_delete")
    val clear = entry("clear", R.string.clear_history_item_title, R.string.remove_all_queries)

    val all = listOf(incognito, pauseWatchHistory, sendWatchHistory, save, suggestions, maxSize, autoDelete, retention, clear)
}
