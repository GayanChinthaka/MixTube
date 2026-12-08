package com.pokerlanka.mixtube.ui.screens.equalizer

import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.ui.components.settings.SettingEntry
import com.pokerlanka.mixtube.ui.components.settings.SettingsDestination

/** The equalizer options Settings can find and mark as new. */
internal object EqualizerIndex {
    val spatialSound =
        SettingEntry(
            key = "equalizer.spatial_sound",
            title = R.string.eq_spatial_sound,
            summary = R.string.eq_spatial_sound_summary,
            section = R.string.eq_settings_section,
            destination = SettingsDestination.EQUALIZER,
        )

    val all: List<SettingEntry> = listOf(spatialSound)
}
