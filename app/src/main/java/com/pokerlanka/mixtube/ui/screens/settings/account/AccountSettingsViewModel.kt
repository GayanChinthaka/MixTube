package com.pokerlanka.mixtube.ui.screens.settings.account

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import com.pokerlanka.mixtube.data.account.YouTubeAccount
import com.pokerlanka.mixtube.data.account.YouTubeAccountSession
import com.pokerlanka.mixtube.data.account.YouTubeAccountStore
import com.pokerlanka.mixtube.data.account.YouTubeAccountSyncManager
import com.pokerlanka.mixtube.data.account.YouTubeSyncStatus
import com.pokerlanka.mixtube.data.local.PlayerPreferences
import com.pokerlanka.mixtube.player.IncognitoModeManager
import com.pokerlanka.mixtube.ui.screens.settings.SettingsViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the account page shows: nothing until the store has been read, then the account or none. */
@Immutable
internal sealed interface AccountPageState {
    data object Loading : AccountPageState

    data object SignedOut : AccountPageState

    data class SignedIn(
        val account: YouTubeAccount,
    ) : AccountPageState
}

@HiltViewModel
class AccountSettingsViewModel
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        playerPreferences: PlayerPreferences,
        private val session: YouTubeAccountSession,
        private val store: YouTubeAccountStore,
        private val syncManager: YouTubeAccountSyncManager,
    ) : SettingsViewModel() {
        internal val state: StateFlow<AccountPageState> =
            session.account
                .map { account -> account?.let(AccountPageState::SignedIn) ?: AccountPageState.SignedOut }
                .asState(AccountPageState.Loading)

        val sendWatchHistory: StateFlow<Boolean> = store.sendWatchHistory.asState(true)

        val incognito: StateFlow<Boolean> = playerPreferences.incognitoModeActive.asState(false)

        val autoSyncEnabled: StateFlow<Boolean> = syncManager.autoSyncEnabled

        val isSyncing: StateFlow<Boolean> = syncManager.isSyncing

        val lastFullSyncEpochSec: StateFlow<Long> = syncManager.lastFullSyncEpochSec

        val pendingCount: StateFlow<Int> = syncManager.pendingCount

        val syncStatus: StateFlow<YouTubeSyncStatus> = syncManager.syncStatus

        private val advancedLoginChecking = MutableStateFlow(false)

        /** Whether tokens from the advanced login are being checked with YouTube. */
        internal val advancedLoginRunning: StateFlow<Boolean> = advancedLoginChecking.asStateFlow()

        private val advancedLoginEvents = Channel<Boolean>(Channel.CONFLATED)

        /** The outcome of each advanced login: true once signed in, false when YouTube refused the tokens. */
        internal val advancedLoginResults: Flow<Boolean> = advancedLoginEvents.receiveAsFlow()

        /** Signs in with tokens pasted into the advanced login, saved only once YouTube confirms them. */
        internal fun signInWithTokens(tokens: AdvancedLoginTokens) {
            if (!advancedLoginChecking.compareAndSet(expect = false, update = true)) return
            viewModelScope.launch {
                val result = session.signIn(tokens.cookie, tokens.visitorData, tokens.dataSyncId)
                advancedLoginChecking.value = false
                advancedLoginEvents.trySend(result.isSuccess)
            }
        }

        fun setAutoSyncEnabled(enabled: Boolean) = write { syncManager.setAutoSyncEnabled(enabled) }

        fun syncNow() {
            syncManager.performFullSync()
        }

        fun setSendWatchHistory(enabled: Boolean) = write { store.setSendWatchHistory(enabled) }

        fun setIncognito(enabled: Boolean) = write { IncognitoModeManager.setEnabled(context, enabled) }

        fun signOut(clearSyncedData: Boolean = false) =
            write {
                syncManager.logout(clearSyncedData = clearSyncedData)
            }
    }
