package com.pokerlanka.mixtube.ui.screens.settings

import androidx.compose.runtime.Composable
import com.pokerlanka.mixtube.ui.components.settings.SettingsDestination
import com.pokerlanka.mixtube.ui.components.settings.SettingsTarget
import com.pokerlanka.mixtube.ui.screens.equalizer.EqualizerScreen
import com.pokerlanka.mixtube.ui.screens.settings.about.AboutScreen
import com.pokerlanka.mixtube.ui.screens.settings.account.AccountSettingsScreen
import com.pokerlanka.mixtube.ui.screens.settings.appearance.AppearanceScreen
import com.pokerlanka.mixtube.ui.screens.settings.appearance.DateTimeScreen
import com.pokerlanka.mixtube.ui.screens.settings.appearance.FontScreen
import com.pokerlanka.mixtube.ui.screens.settings.appearance.NavigationBarScreen
import com.pokerlanka.mixtube.ui.screens.settings.appearance.player.PlayerAppearanceScreen
import com.pokerlanka.mixtube.ui.screens.settings.appearance.theme.CustomThemeEditorScreen
import com.pokerlanka.mixtube.ui.screens.settings.appearance.theme.CustomThemesScreen
import com.pokerlanka.mixtube.ui.screens.settings.appearance.theme.ThemeScreen
import com.pokerlanka.mixtube.ui.screens.settings.content.ContentSettingsScreen
import com.pokerlanka.mixtube.ui.screens.settings.content.LibrarySettingsScreen
import com.pokerlanka.mixtube.ui.screens.settings.downloads.DownloadSettingsScreen
import com.pokerlanka.mixtube.ui.screens.settings.history.HistorySettingsScreen
import com.pokerlanka.mixtube.ui.screens.settings.integrations.IntegrationsScreen
import com.pokerlanka.mixtube.ui.screens.settings.localmedia.LocalMediaSettingsScreen
import com.pokerlanka.mixtube.ui.screens.settings.network.NetworkSettingsScreen
import com.pokerlanka.mixtube.ui.screens.settings.notifications.NotificationSettingsScreen
import com.pokerlanka.mixtube.ui.screens.settings.playback.BufferSettingsScreen
import com.pokerlanka.mixtube.ui.screens.settings.playback.PlaybackSettingsScreen
import com.pokerlanka.mixtube.ui.screens.settings.quality.QualitySettingsScreen
import com.pokerlanka.mixtube.ui.screens.settings.region.LanguageRegionScreen
import com.pokerlanka.mixtube.ui.screens.settings.widgets.WidgetsSettingsScreen
import com.pokerlanka.mixtube.ui.screens.sync.SyncScreen

/**
 * The page a [SettingsTarget] opens. [onBack] is null for the root page beside the settings list,
 * where there is nothing to go back to; [onNavigate] opens a sub-page over this one.
 */
@Composable
internal fun SettingsDetail(
    target: SettingsTarget,
    onBack: (() -> Unit)?,
    onNavigate: (SettingsTarget) -> Unit,
    options: SettingsHostOptions = SettingsHostOptions(),
    onOpenSignIn: () -> Unit = {},
) {
    options.pages[target.destination]?.let { page ->
        page(onBack)
        return
    }
    when (target.destination) {
        SettingsDestination.HOME,
        SettingsDestination.APPEARANCE,
        -> {
            AppearanceScreen(onBack = onBack, highlight = target.highlight, onNavigate = onNavigate)
        }

        SettingsDestination.THEME -> {
            ThemeScreen(onBack = onBack, highlight = target.highlight, onNavigate = onNavigate)
        }

        SettingsDestination.FONT -> {
            FontScreen(onBack = onBack, highlight = target.highlight)
        }

        SettingsDestination.CUSTOM_THEME -> {
            CustomThemesScreen(onBack = onBack, highlight = target.highlight, onNavigate = onNavigate)
        }

        SettingsDestination.CUSTOM_THEME_EDIT -> {
            CustomThemeEditorScreen(
                themeId = target.tab,
                onBack = onBack,
                highlight = target.highlight,
            )
        }

        SettingsDestination.NAVIGATION_BAR -> {
            NavigationBarScreen(onBack = onBack, highlight = target.highlight)
        }

        SettingsDestination.CONTENT -> {
            ContentSettingsScreen(onBack = onBack, highlight = target.highlight, onNavigate = onNavigate)
        }

        SettingsDestination.LIBRARY -> {
            LibrarySettingsScreen(onBack = onBack, highlight = target.highlight)
        }

        SettingsDestination.DATE_TIME -> {
            DateTimeScreen(onBack = onBack, highlight = target.highlight)
        }

        SettingsDestination.PLAYER_APPEARANCE -> {
            PlayerAppearanceScreen(onBack = onBack, highlight = target.highlight)
        }

        SettingsDestination.LANGUAGE_REGION -> {
            LanguageRegionScreen(onBack = onBack, highlight = target.highlight)
        }

        SettingsDestination.PLAYBACK -> {
            PlaybackSettingsScreen(onBack = onBack, highlight = target.highlight, onNavigate = onNavigate)
        }

        SettingsDestination.BUFFER -> {
            BufferSettingsScreen(onBack = onBack, highlight = target.highlight, onNavigate = onNavigate)
        }

        SettingsDestination.EQUALIZER -> {
            EqualizerScreen(onBack = onBack, inSettings = true, highlight = target.highlight)
        }

        SettingsDestination.QUALITY -> {
            QualitySettingsScreen(onBack = onBack, highlight = target.highlight, tab = target.tab)
        }

        SettingsDestination.INTEGRATIONS -> {
            IntegrationsScreen(onBack = onBack, highlight = target.highlight, onNavigate = onNavigate)
        }

        SettingsDestination.SYNC -> {
            SyncScreen(onBack = onBack)
        }

        SettingsDestination.ACCOUNT -> {
            AccountSettingsScreen(onBack = onBack, highlight = target.highlight, onSignIn = onOpenSignIn)
        }

        SettingsDestination.HISTORY -> {
            HistorySettingsScreen(onBack = onBack, highlight = target.highlight)
        }

        SettingsDestination.DOWNLOADS -> {
            DownloadSettingsScreen(onBack = onBack, highlight = target.highlight, onNavigate = onNavigate)
        }

        SettingsDestination.LOCAL_MEDIA -> {
            LocalMediaSettingsScreen(onBack = onBack, highlight = target.highlight)
        }

        SettingsDestination.NOTIFICATIONS -> {
            NotificationSettingsScreen(onBack = onBack, highlight = target.highlight)
        }

        SettingsDestination.NETWORK -> {
            NetworkSettingsScreen(onBack = onBack, highlight = target.highlight)
        }

        SettingsDestination.WIDGETS -> {
            WidgetsSettingsScreen(onBack = onBack, highlight = target.highlight)
        }

        SettingsDestination.ABOUT -> {
            AboutScreen(onBack = onBack, highlight = target.highlight, onNavigate = onNavigate)
        }

        SettingsDestination.REMOTE_GUIDE -> {
            Unit
        }
    }
}
