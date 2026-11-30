package com.pokerlanka.flow.ui.screens.settings.diagnostics

import android.content.Context
import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.pokerlanka.flow.data.local.PlayerPreferences
import com.pokerlanka.flow.data.recommendation.snapshot.HomeSnapshotStore
import com.pokerlanka.flow.player.error.PlaybackErrorLog
import com.pokerlanka.flow.player.stream.ResetYouTubeSession
import com.pokerlanka.flow.ui.screens.settings.SettingsViewModel
import com.pokerlanka.flow.utils.DeviceInfo
import com.pokerlanka.flow.utils.FlowDiagnostics
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class DiagnosticsViewModel
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val preferences: PlayerPreferences,
        private val snapshots: HomeSnapshotStore,
        private val resetYouTubeSession: ResetYouTubeSession,
        private val playbackErrors: PlaybackErrorLog,
    ) : SettingsViewModel() {
        val device: DeviceInfo by lazy { FlowDiagnostics.deviceInfo(context) }

        private val _session = MutableStateFlow<LogState>(LogState.Loading)
        private val _crashes = MutableStateFlow<LogState>(LogState.Loading)
        val session: StateFlow<LogState> = _session.asStateFlow()
        val crashes: StateFlow<LogState> = _crashes.asStateFlow()

        private var sessionText = ""

        val recordingSnapshots: StateFlow<Boolean> = preferences.homeSnapshotRecording.asState(false)

        private val _snapshotCount = MutableStateFlow(0)
        val snapshotCount: StateFlow<Int> = _snapshotCount.asStateFlow()

        init {
            viewModelScope.launch { _snapshotCount.value = snapshots.count() }
            viewModelScope.launch(Dispatchers.IO) {
                sessionText = FlowDiagnostics.readSessionLogs()
                _session.value = parseLog(sessionText, ::logcatLevel)
                _crashes.value = parseLog(FlowDiagnostics.crashLogsOrNull(context), ::crashLevel)
            }
        }

        /** Switching recording off deletes the snapshots already kept. */
        fun setRecordingSnapshots(enabled: Boolean) =
            write {
                preferences.setHomeSnapshotRecording(enabled)
                if (!enabled) {
                    snapshots.clear()
                    _snapshotCount.value = 0
                }
            }

        suspend fun exportSnapshot(uri: Uri): Boolean =
            withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri)?.use { snapshots.exportLatest(it) } ?: false }
                    .getOrDefault(false)
            }

        suspend fun report(): String =
            withContext(Dispatchers.IO) { FlowDiagnostics.buildFullReport(context, sessionText, playbackErrors.recent()) }

        fun clearCrashes() =
            write {
                withContext(Dispatchers.IO) { FlowDiagnostics.clearCrashLogs(context) }
                _crashes.value = LogState.Empty
            }

        suspend fun resetSession() = resetYouTubeSession()
    }
