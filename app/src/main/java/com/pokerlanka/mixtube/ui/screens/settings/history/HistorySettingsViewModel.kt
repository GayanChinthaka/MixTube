package com.pokerlanka.mixtube.ui.screens.settings.history

import android.content.Context
import com.pokerlanka.mixtube.data.account.YouTubeAccountSession
import com.pokerlanka.mixtube.data.account.YouTubeAccountStore
import com.pokerlanka.mixtube.data.local.PlayerPreferences
import com.pokerlanka.mixtube.data.local.SearchHistoryRepository
import com.pokerlanka.mixtube.player.IncognitoModeManager
import com.pokerlanka.mixtube.ui.screens.settings.SettingsViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.map
import javax.inject.Inject

@HiltViewModel
class HistorySettingsViewModel
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val repository: SearchHistoryRepository,
        private val playerPreferences: PlayerPreferences,
        private val accountStore: YouTubeAccountStore,
        accountSession: YouTubeAccountSession,
    ) : SettingsViewModel() {
        val incognito = playerPreferences.incognitoModeActive.asState(false)
        val watchHistoryPaused = playerPreferences.watchHistoryPaused.asState(false)
        val signedIn = accountSession.account.map { it != null }.asState(false)
        val sendWatchHistory = accountStore.sendWatchHistory.asState(true)
        val historyEnabled = repository.isSearchHistoryEnabledFlow().asState(true)
        val suggestionsEnabled = repository.isSearchSuggestionsEnabledFlow().asState(true)
        val maxSize = repository.getMaxHistorySizeFlow().asState(DEFAULT_MAX_SIZE)
        val autoDelete = repository.isAutoDeleteHistoryEnabledFlow().asState(false)
        val retentionDays = repository.getHistoryRetentionDaysFlow().asState(DEFAULT_RETENTION_DAYS)

        fun setHistoryEnabled(value: Boolean) = write { repository.setSearchHistoryEnabled(value) }

        fun setIncognito(value: Boolean) = write { IncognitoModeManager.setEnabled(context, value) }

        fun setWatchHistoryPaused(value: Boolean) = write { playerPreferences.setWatchHistoryPaused(value) }

        fun setSendWatchHistory(value: Boolean) = write { accountStore.setSendWatchHistory(value) }

        fun setSuggestionsEnabled(value: Boolean) = write { repository.setSearchSuggestionsEnabled(value) }

        fun setMaxSize(value: Int) = write { repository.setMaxHistorySize(value) }

        fun setAutoDelete(value: Boolean) = write { repository.setAutoDeleteHistory(value) }

        fun setRetentionDays(value: Int) = write { repository.setHistoryRetentionDays(value) }

        fun clear() = write { repository.clearSearchHistory() }

        private companion object {
            const val DEFAULT_MAX_SIZE = 50
            const val DEFAULT_RETENTION_DAYS = 90
        }
    }
