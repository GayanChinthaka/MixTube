package com.pokerlanka.mixtube.ui.screens.settings.index

import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.ui.components.settings.SettingAvailability
import com.pokerlanka.mixtube.ui.components.settings.SettingEntry
import com.pokerlanka.mixtube.ui.components.settings.SettingsDestination

/** Options that live directly on the settings list rather than on a page of their own. */
internal object HomeIndex {
    private val home = SettingsDestination.HOME

    val checkForUpdates =
        SettingEntry(
            key = "home.updates",
            title = R.string.check_for_updates,
            summary = R.string.check_for_updates_subtitle,
            section = R.string.settings_header_about,
            destination = home,
            availability = SettingAvailability.GithubOnly,
        )

    /** All home-page settings that the search index should cover. */
    val all = listOf(checkForUpdates)
}
