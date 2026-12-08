package com.pokerlanka.mixtube.ui.screens.home

import com.pokerlanka.mixtube.data.local.HomeFeedCacheRepository
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Signing in or out changes where Home's feed comes from, so neither Home cache may paint the other
 * source's cards: an open Home reloads, and one opened later starts from a fresh load.
 */
@Singleton
internal class HomeFeedAccountReset
    @Inject
    constructor(
        private val storedFeed: HomeFeedCacheRepository,
    ) {
        suspend fun onAccountChanged() {
            HomeFeedCache.clear()
            storedFeed.clearAll()
        }
    }
