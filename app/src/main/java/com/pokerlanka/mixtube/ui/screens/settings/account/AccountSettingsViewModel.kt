package com.pokerlanka.mixtube.ui.screens.settings.account

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import com.pokerlanka.mixtube.data.account.YouTubeAccount
import com.pokerlanka.mixtube.data.account.YouTubeAccountSession
import com.pokerlanka.mixtube.data.account.YouTubeAccountStore
import com.pokerlanka.mixtube.data.account.YouTubeLibraryImport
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
import kotlinx.coroutines.flow.update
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

/** Where each import stands. A count is the result of the last run; null before one finished. */
@Immutable
internal data class AccountImports(
    val subscriptionsRunning: Boolean = false,
    val likesRunning: Boolean = false,
    val subscriptionsAdded: Int? = null,
    val likesAdded: Int? = null,
)

@HiltViewModel
class AccountSettingsViewModel
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        playerPreferences: PlayerPreferences,
        private val session: YouTubeAccountSession,
        private val store: YouTubeAccountStore,
        private val libraryImport: YouTubeLibraryImport,
    ) : SettingsViewModel() {
        internal val state: StateFlow<AccountPageState> =
            session.account
                .map { account -> account?.let(AccountPageState::SignedIn) ?: AccountPageState.SignedOut }
                .asState(AccountPageState.Loading)

        val sendWatchHistory: StateFlow<Boolean> = store.sendWatchHistory.asState(true)

        val incognito: StateFlow<Boolean> = playerPreferences.incognitoModeActive.asState(false)

        private val importState = MutableStateFlow(AccountImports())
        internal val imports: StateFlow<AccountImports> = importState.asStateFlow()

        private val importFailureEvents = Channel<Unit>(Channel.CONFLATED)

        /** An import that failed, for the page to say so once. */
        internal val importFailures: Flow<Unit> = importFailureEvents.receiveAsFlow()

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
                if (result.isSuccess) importState.value = AccountImports()
                advancedLoginChecking.value = false
                advancedLoginEvents.trySend(result.isSuccess)
            }
        }

        fun importSubscriptions() {
            if (importState.value.subscriptionsRunning) return
            importState.update { it.copy(subscriptionsRunning = true) }
            viewModelScope.launch {
                val result = libraryImport.importSubscriptions()
                importState.update {
                    it.copy(
                        subscriptionsRunning = false,
                        subscriptionsAdded = result.getOrNull() ?: it.subscriptionsAdded,
                    )
                }
                if (result.isFailure) importFailureEvents.trySend(Unit)
            }
        }

        fun importLikedVideos() {
            if (importState.value.likesRunning) return
            importState.update { it.copy(likesRunning = true) }
            viewModelScope.launch {
                val result = libraryImport.importLikedVideos()
                importState.update { it.copy(likesRunning = false, likesAdded = result.getOrNull() ?: it.likesAdded) }
                if (result.isFailure) importFailureEvents.trySend(Unit)
            }
        }

        fun setSendWatchHistory(enabled: Boolean) = write { store.setSendWatchHistory(enabled) }

        fun setIncognito(enabled: Boolean) = write { IncognitoModeManager.setEnabled(context, enabled) }

        fun signOut() =
            write {
                session.signOut()
                importState.value = AccountImports()
            }
    }
