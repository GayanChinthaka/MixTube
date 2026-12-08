package com.pokerlanka.mixtube.ui.screens.settings.index

import com.pokerlanka.mixtube.ui.components.settings.SettingEntry
import com.pokerlanka.mixtube.ui.screens.equalizer.EqualizerIndex

/** Every option in Settings, in the order the pages show them. */
internal object SettingsIndex {
    val all: List<SettingEntry> by lazy {
        HomeIndex.all +
            DestinationIndex.all +
            AppearanceIndex.all +
            ThemeIndex.all +
            CustomThemeIndex.all +
            FontIndex.all +
            NavigationBarIndex.all +
            DateTimeIndex.all +
            PlayerAppearanceIndex.all +
            LanguageRegionIndex.all +
            PlaybackIndex.all +
            EqualizerIndex.all +
            BufferIndex.all +
            QualityIndex.all +
            ContentIndex.all +
            LibrarySectionsIndex.all +
            IntegrationsIndex.all +
            AccountIndex.all +
            DownloadsIndex.all +
            LocalMediaIndex.all +
            NotificationsIndex.all +
            NetworkIndex.all +
            HistoryIndex.all +
            WidgetsIndex.all +
            AboutIndex.all
    }
}
