package com.pokerlanka.mixtube.ui.screens.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pokerlanka.mixtube.data.account.YouTubeAccountSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

internal enum class SignInState {
    /** The sign-in pages are open and nothing has been checked. */
    BROWSING,

    /** A signed-in session was found and YouTube is being asked whose it is. */
    CHECKING,

    /** Signed in and saved. */
    DONE,

    /** The session could not be confirmed; the pages stay open to try again. */
    FAILED,
}

@HiltViewModel
class YouTubeSignInViewModel
    @Inject
    constructor(
        private val session: YouTubeAccountSession,
    ) : ViewModel() {
        private val currentState = MutableStateFlow(SignInState.BROWSING)
        internal val state: StateFlow<SignInState> = currentState.asStateFlow()

        /** Confirms and saves the session the sign-in pages ended on. Ignored while one is being checked. */
        fun complete(
            cookie: String,
            visitorData: String?,
            dataSyncId: String?,
        ) {
            if (currentState.value == SignInState.CHECKING || currentState.value == SignInState.DONE) return
            currentState.value = SignInState.CHECKING
            viewModelScope.launch {
                currentState.value =
                    if (session.signIn(cookie, visitorData, dataSyncId).isSuccess) SignInState.DONE else SignInState.FAILED
            }
        }

        fun failureShown() {
            if (currentState.value == SignInState.FAILED) currentState.value = SignInState.BROWSING
        }
    }
