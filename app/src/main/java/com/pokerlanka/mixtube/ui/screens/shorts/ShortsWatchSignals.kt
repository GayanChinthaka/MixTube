package com.pokerlanka.mixtube.ui.screens.shorts

import android.util.Log
import com.pokerlanka.mixtube.data.model.ShortVideo
import com.pokerlanka.mixtube.data.model.toVideo
import com.pokerlanka.mixtube.data.recommendation.MixTubeNeuroEngine
import com.pokerlanka.mixtube.data.shorts.ShortWatchClassifier
import com.pokerlanka.mixtube.data.shorts.ShortsWatchHistory
import com.pokerlanka.mixtube.utils.PerformanceDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** What a reel leaves behind once watched or swiped away: history and the engine's signal. */
internal class ShortsWatchSignals(
    private val scope: CoroutineScope,
    private val watchHistory: ShortsWatchHistory,
) {
    fun recordProgress(
        short: ShortVideo,
        positionMs: Long,
        durationMs: Long,
    ) {
        scope.launch(PerformanceDispatcher.diskIO) {
            val safeDuration =
                when {
                    durationMs > 0L -> durationMs
                    short.durationMs >= 1_000L -> short.durationMs
                    else -> DEFAULT_REEL_DURATION_MS
                }
            watchHistory.save(short, positionMs.coerceAtLeast(1_000L).coerceAtMost(safeDuration), safeDuration)
        }
    }

    /**
     * Terminal signal for a short the user swiped away from before the watch threshold fired.
     * Early abandonment emits SKIPPED — the engine's main source of negative watch evidence.
     */
    fun recordAbandoned(
        short: ShortVideo,
        positionMs: Long,
        durationMs: Long,
    ) {
        scope.launch(PerformanceDispatcher.diskIO) {
            val video = short.toVideo()
            val signal = ShortWatchClassifier.classifyAbandon(positionMs, durationMs, video.duration)
            signal ?: return@launch
            runCatching {
                MixTubeNeuroEngine.onVideoInteraction(video.copy(isShort = true), signal.interaction, percentWatched = signal.percent)
                MixTubeNeuroEngine.recordSeenShorts(listOf(video.id))
            }.onFailure { e -> Log.w(TAG, "Failed to record abandoned short in MixTubeNeuro", e) }
        }
    }

    fun recordWatched(
        short: ShortVideo,
        positionMs: Long,
        durationMs: Long,
    ) {
        scope.launch(PerformanceDispatcher.diskIO) {
            val video = short.toVideo()
            val signal = ShortWatchClassifier.classify(positionMs, durationMs, video.duration)
            watchHistory.save(short, signal.position, signal.safeDuration)

            runCatching {
                MixTubeNeuroEngine.onVideoInteraction(video.copy(isShort = true), signal.interaction, percentWatched = signal.percent)
                MixTubeNeuroEngine.recordSeenShorts(listOf(video.id))
            }.onFailure { e -> Log.w(TAG, "Failed to record watched short in MixTubeNeuro", e) }
        }
    }

    private companion object {
        const val TAG = "ShortsViewModel"
        const val DEFAULT_REEL_DURATION_MS = 60_000L
    }
}
