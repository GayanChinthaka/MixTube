package com.pokerlanka.mixtube.data.local

import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What Incognito and paused watch history allow to be recorded. Writers ask here instead of reading
 * the preferences themselves, so every one of them follows the same rules.
 */
@Singleton
class PrivacyGate internal constructor(
    private val incognitoModeActive: suspend () -> Boolean,
    private val watchHistoryPaused: suspend () -> Boolean,
) {
    @Inject
    constructor(preferences: PlayerPreferences) : this(
        incognitoModeActive = preferences::isIncognitoModeCurrentlyActive,
        watchHistoryPaused = { preferences.watchHistoryPaused.first() },
    )

    /** Incognito is on and its timer has not run out. */
    suspend fun isIncognitoModeActive(): Boolean = incognitoModeActive()

    suspend fun isWatchHistoryPaused(): Boolean = watchHistoryPaused()

    /** Searches stay out of history during Incognito, whatever the watch history switch says. */
    suspend fun allowsSearchHistory(): Boolean = !incognitoModeActive()
}
