package com.pokerlanka.mixtube.ui.screens.settings.index

import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.ui.components.settings.SettingEntry
import com.pokerlanka.mixtube.ui.components.settings.SettingsDestination

internal object LanguageRegionIndex {
    private val page = SettingsDestination.LANGUAGE_REGION

    val appLanguage =
        SettingEntry(
            key = "language_region.app_language",
            title = R.string.settings_item_app_language,
            destination = page,
        )
    val contentLanguage =
        SettingEntry(
            key = "language_region.content_language",
            title = R.string.music_content_language_title,
            summary = R.string.settings_content_language_summary,
            destination = page,
        )
    val contentCountry =
        SettingEntry(
            key = "language_region.content_country",
            title = R.string.music_content_country_title,
            summary = R.string.settings_content_country_summary,
            destination = page,
        )

    val all = listOf(appLanguage, contentLanguage, contentCountry)
}
