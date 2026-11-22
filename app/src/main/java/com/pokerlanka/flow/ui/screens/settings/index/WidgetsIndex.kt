package com.pokerlanka.flow.ui.screens.settings.index

import com.pokerlanka.flow.R
import com.pokerlanka.flow.ui.components.settings.SettingEntry
import com.pokerlanka.flow.ui.components.settings.SettingsDestination
import com.pokerlanka.flow.widget.core.FlowWidgetEntry
import com.pokerlanka.flow.widget.core.FlowWidgets

internal object WidgetsIndex {
    fun entryFor(widget: FlowWidgetEntry) =
        SettingEntry(
            key = "widgets.${widget.id}",
            title = widget.label,
            summary = widget.description,
            section = R.string.settings_widgets_add_header,
            keywords = R.string.settings_keywords_widgets,
            destination = SettingsDestination.WIDGETS,
        )

    val all = FlowWidgets.catalog.map(::entryFor)
}
