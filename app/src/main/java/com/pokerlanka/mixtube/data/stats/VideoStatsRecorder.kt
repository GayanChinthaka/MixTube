package com.pokerlanka.mixtube.data.stats

import android.content.Context
import android.util.Log
import com.pokerlanka.mixtube.data.local.PrivacyGate
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Counts how often each long-form video is watched, month by month, for Home's Watch again. Every
 * call is fire-and-forget on the recorder's own scope, so a player tearing down never loses its last
 * view. Nothing is recorded during Incognito or while watch history is paused.
 */
@Singleton
class VideoStatsRecorder
    @Inject
    constructor(
        @ApplicationContext private val appContext: Context,
        private val privacyGate: PrivacyGate,
    ) {
        private val store =
            MonthlyLedgerStore(
                appContext = appContext,
                tag = TAG,
                hotFileName = "flow_video_stats_hot_v1.json",
                coldFileName = "flow_video_stats_v1.json",
                monthSerializer = VideoMonthRecord.serializer(),
            )
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        private val mutex = Mutex()
        private var ledger = VideoStatsLedger()
        private var initialized = false
        private var pendingSave: Job? = null

        /** A view that counted: watched past the threshold, not just opened. */
        fun onView(videoId: String) {
            scope.launch {
                runCatching {
                    if (privacyGate.isIncognitoModeActive() || privacyGate.isWatchHistoryPaused()) return@launch
                    ensureInitialized()
                    mutex.withLock { VideoStatsLedgerOps.recordView(ledger, System.currentTimeMillis(), videoId) }
                    scheduleSave()
                }.onFailure { Log.w(TAG, "Video stats update failed", it) }
            }
        }

        suspend fun snapshot(): VideoStatsSnapshot {
            ensureInitialized()
            return mutex.withLock { ledger.toSnapshot() }
        }

        suspend fun restore(snapshot: VideoStatsSnapshot) {
            ensureInitialized()
            mutex.withLock {
                ledger = snapshot.toLedger()
                VideoStatsLedgerOps.prune(ledger)
                store.replace(
                    months = ledger.toSnapshot().months,
                    currentKey = VideoStatsLedgerOps.monthKey(System.currentTimeMillis()),
                )
            }
        }

        private suspend fun ensureInitialized() {
            if (initialized) return
            mutex.withLock {
                if (initialized) return
                ledger = VideoStatsSnapshot(months = store.load()).toLedger()
                initialized = true
            }
        }

        private fun scheduleSave() {
            pendingSave?.cancel()
            pendingSave =
                scope.launch {
                    delay(SAVE_DEBOUNCE_MS)
                    saveNow()
                }
        }

        private suspend fun saveNow() {
            mutex.withLock {
                val currentKey = VideoStatsLedgerOps.monthKey(System.currentTimeMillis())
                store.save(
                    currentKey = currentKey,
                    current = ledger.months[currentKey]?.let { VideoMonthRecord(it.toMap()) },
                    closedKeys = ledger.months.keys - currentKey,
                ) { ledger.toSnapshot().months - currentKey }
            }
        }

        private companion object {
            const val TAG = "VideoStatsRecorder"
            const val SAVE_DEBOUNCE_MS = 5_000L
        }
    }
