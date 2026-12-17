package com.pokerlanka.mixtube.ui.screens.settings.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.ui.components.settings.SettingsDestination
import com.pokerlanka.mixtube.ui.components.settings.SettingsPage
import com.pokerlanka.mixtube.ui.components.settings.SettingsTarget

/**
 * The settings list: one row per settings page, grouped the way people look for them.
 * Beside a detail pane, [selected] marks the page open next to it.
 */
@Composable
internal fun SettingsHomeScreen(
    selected: SettingsDestination?,
    onOpen: (SettingsTarget) -> Unit,
    onOpenUpdate: () -> Unit,
    onBack: () -> Unit,
    selectedRowFocus: FocusRequester? = null,
) {
    SettingsPage(
        title = stringResource(R.string.settings_title),
        onBack = onBack,
    ) {
        homeContent(
            state =
                SettingsHomeState(
                    selected = selected,
                    selectedRowFocus = selectedRowFocus,
                ),
            actions =
                SettingsHomeActions(
                    onOpen = onOpen,
                    onOpenUpdate = onOpenUpdate,
                ),
        )
    }
}
