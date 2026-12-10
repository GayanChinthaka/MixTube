package com.pokerlanka.mixtube.data.account

import android.util.Log
import com.pokerlanka.mixtube.data.local.PrivacyGate
import com.pokerlanka.mixtube.di.ApplicationScope
import com.pokerlanka.mixtube.di.NetworkIoDispatcher
import com.pokerlanka.mixtube.innertube.YouTube
import com.pokerlanka.mixtube.innertube.reportWatch
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "YouTubeWatchHistory"
private val YOUTUBE_VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")

/**
 * Files what MixTube plays in the signed-in account's YouTube watch history, so YouTube's own
 * recommendations learn from it. Off the player path: it is told a playback started, and reports
 * it on the network pool with a request of its own. Nothing here touches the stream being played.
 */
@Singleton
class YouTubeWatchHistoryReporter
    @Inject
    constructor(
        private val session: YouTubeAccountSession,
        private val store: YouTubeAccountStore,
        private val privacyGate: PrivacyGate,
        @ApplicationScope private val scope: CoroutineScope,
        @NetworkIoDispatcher private val dispatcher: CoroutineDispatcher,
    ) {
        private val dedupe = WatchReportDedupe()

        /** A YouTube video has started playing. Reported once per play. */
        fun onPlaybackStarted(videoId: String) {
            if (!YOUTUBE_VIDEO_ID.matches(videoId) || !dedupe.shouldReport(videoId)) return
            scope.launch(dispatcher) {
                if (!store.sendWatchHistory.first()) return@launch
                // Paused history and Incognito keep a watch out of MixTube's history; they keep it out of YouTube's too.
                if (privacyGate.isWatchHistoryPaused() || privacyGate.isIncognitoModeActive()) return@launch
                session.current() ?: return@launch
                YouTube
                    .reportWatch(videoId)
                    .onFailure { Log.w(TAG, "Watch report failed: ${it::class.simpleName}") }
            }
        }
    }

/**
 * One report per play: a playback session that is graded and reopened for the same video, as
 * leaving and returning to the player does, is the same play. Another video in between starts a
 * new one.
 */
internal class WatchReportDedupe {
    private var lastVideoId: String? = null

    @Synchronized
    fun shouldReport(videoId: String): Boolean {
        if (videoId.isBlank() || videoId == lastVideoId) return false
        lastVideoId = videoId
        return true
    }
}
