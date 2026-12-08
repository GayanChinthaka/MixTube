package com.pokerlanka.mixtube.ui.screens.home

import android.util.Log
import com.pokerlanka.mixtube.data.account.YouTubeAccountSession
import com.pokerlanka.mixtube.data.model.Video
import com.pokerlanka.mixtube.innertube.YouTube
import com.pokerlanka.mixtube.innertube.accountHomeFeed
import com.pokerlanka.mixtube.innertube.pages.account.WebHomeFeedPage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.drop
import javax.inject.Inject

private const val TAG = "HomeAccountFeed"

/** The cards one account feed page adds to Home, after Home's own filters. */
internal class HomeAccountCards(
    val videos: List<Video>,
    val shorts: List<Video>,
)

/**
 * Home's feed while a YouTube account is signed in: YouTube's own recommendations for it, page by
 * page, in place of the engine's lanes. Signed out, or when YouTube sends nothing, it stays inactive
 * and Home builds its feed as it always has.
 */
class HomeAccountFeed
    @Inject
    constructor(
        private val session: YouTubeAccountSession,
    ) {
        @Volatile
        private var continuation: String? = null

        /** Whether the feed on Home came from the account, so its next pages do too. */
        @Volatile
        var isActive: Boolean = false
            private set

        val hasMore: Boolean
            get() = continuation != null

        /** Each sign-in or sign-out after the state Home started with. */
        val signedInChanges: Flow<Boolean> = session.signedIn.drop(1)

        /** The first page, or null to fall back to the engine: signed out, failed or empty. */
        internal suspend fun firstPage(): WebHomeFeedPage? {
            isActive = false
            continuation = null
            session.current() ?: return null
            val page =
                YouTube
                    .accountHomeFeed()
                    .onFailure { Log.w(TAG, "Account home feed failed: ${it::class.simpleName}") }
                    .getOrNull()
                    ?.takeIf { it.videos.isNotEmpty() }
                    ?: return null
            continuation = page.continuation
            isActive = true
            return page
        }

        /** The next page; an empty one once the feed has no more. */
        internal suspend fun nextPage(): Result<WebHomeFeedPage> {
            val token = continuation ?: return Result.success(WebHomeFeedPage(emptyList(), emptyList(), null))
            return YouTube.accountHomeFeed(token).onSuccess { continuation = it.continuation }
        }

        /** Home is leaving the account feed, so no later page may land in the engine's. */
        fun stop() {
            isActive = false
            continuation = null
        }
    }

/**
 * [WebHomeFeedPage]'s cards with what Home never shows taken out: watched videos and Shorts (as the
 * hide-watched settings decide), hidden or blocked channels, and the Shorts shelf when it is off.
 */
internal fun WebHomeFeedPage.toHomeCards(
    watchedVideoIds: Set<String>,
    watchedShortIds: Set<String>,
    hides: (Video) -> Boolean,
    shortsShelfEnabled: Boolean,
): HomeAccountCards =
    HomeAccountCards(
        videos = videos.filterWatched(watchedVideoIds).filterNot(hides),
        shorts = if (shortsShelfEnabled) shorts.filterWatched(watchedShortIds).filterNot(hides) else emptyList(),
    )
