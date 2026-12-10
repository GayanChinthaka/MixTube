package com.pokerlanka.mixtube.player

import android.content.Context
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.data.local.PlayerPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

object IncognitoModeManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)

    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var observerJob: Job? = null
    private var observedContext: Context? = null
    private var lastKnownActive: Boolean? = null

    fun initialize(context: Context) {
        val appContext = context.applicationContext
        if (observedContext === appContext && observerJob?.isActive == true) return

        observedContext = appContext
        observerJob?.cancel()

        val preferences = PlayerPreferences(appContext)
        observerJob =
            scope.launch {
                preferences.incognitoModeActive.collectLatest { active ->
                    val previousActive = lastKnownActive
                    if (previousActive != null && previousActive != active) {
                        pauseCurrentVideoIfNeeded()
                        _messages.emit(
                            appContext.getString(
                                if (active) R.string.incognito_mode_enabled_message else R.string.incognito_mode_disabled_message,
                            ),
                        )
                    }
                    lastKnownActive = active
                }
            }
    }

    suspend fun toggle(context: Context): Boolean {
        val preferences = PlayerPreferences(context.applicationContext)
        val nextEnabled = !preferences.incognitoModeActive.first()
        setEnabled(context, nextEnabled)
        return nextEnabled
    }

    suspend fun setEnabled(
        context: Context,
        enabled: Boolean,
    ): Boolean {
        val preferences = PlayerPreferences(context.applicationContext)
        val currentEnabled = preferences.incognitoModeActive.first()
        if (currentEnabled == enabled) return enabled

        preferences.setIncognitoModeActive(enabled)
        return enabled
    }

    private fun pauseCurrentVideoIfNeeded() {
        val playerManager = EnhancedPlayerManager.getInstance()
        val playerState = playerManager.playerState.value
        val hasActiveVideo = playerState.currentVideoId != null
        val shouldPause = hasActiveVideo && (playerState.isPlaying || playerState.isBuffering || playerState.playWhenReady)
        if (shouldPause) {
            playerManager.pause()
        }
    }
}
