package com.pokerlanka.mixtube.ui.screens.settings.index

import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.ui.components.settings.SettingEntry
import com.pokerlanka.mixtube.ui.components.settings.SettingsDestination
import com.pokerlanka.mixtube.widget.core.MixTubeWidgetEntry
import com.pokerlanka.mixtube.widget.core.MixTubeWidgets

internal object WidgetsIndex {
    fun entryFor(widget: MixTubeWidgetEntry) =
        SettingEntry(
            key = "widgets.${widget.id}",
            title = widget.label,
            summary = widget.description,
            section = R.string.settings_widgets_add_header,
            destination = SettingsDestination.WIDGETS,
        )

    val all = MixTubeWidgets.catalog.map(::entryFor)
}
