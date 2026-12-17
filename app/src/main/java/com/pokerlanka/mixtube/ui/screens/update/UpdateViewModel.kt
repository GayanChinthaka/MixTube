package com.pokerlanka.mixtube.ui.screens.update

import android.content.Intent
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pokerlanka.mixtube.data.update.AppRelease
import com.pokerlanka.mixtube.data.update.ReleaseNotes
import com.pokerlanka.mixtube.data.update.UpdateFailure
import com.pokerlanka.mixtube.data.update.UpdateRepository
import com.pokerlanka.mixtube.data.update.parseReleaseNotes
import com.pokerlanka.mixtube.updater.AppUpdateInstaller
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val STOP_TIMEOUT_MS = 5_000L

@Immutable
data class UpdateUiState(
    val release: AppRelease? = null,
    val notes: ReleaseNotes? = null,
    val stage: UpdateStage = UpdateStage.Available,
    val loading: Boolean = false,
    val checkFailed: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class UpdateViewModel
    @Inject
    constructor(
        private val updates: UpdateRepository,
        private val installer: AppUpdateInstaller,
    ) : ViewModel() {
        private val canInstall = MutableStateFlow(installer.canInstall())
        private val loading = MutableStateFlow(updates.latest.value == null)
        private val checkFailed = MutableStateFlow(false)

        val state: StateFlow<UpdateUiState> =
            combine(
                updates.latest.flatMapLatest { release ->
                    if (release == null) {
                        flowOf(UpdateUiState())
                    } else {
                        val notes = parseReleaseNotes(release.notes)
                        combine(
                            installer.state(release.version),
                            canInstall,
                            installer.installPhase,
                        ) { download, allowed, install ->
                            UpdateUiState(release, notes, updateStage(download, allowed, install))
                        }
                    }
                },
                loading,
                checkFailed,
            ) { state, isLoading, failed ->
                state.copy(loading = isLoading && state.release == null, checkFailed = failed && state.release == null)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UpdateUiState(loading = loading.value))

        init {
            if (loading.value) checkForUpdates()
        }

        fun checkForUpdates() {
            loading.value = true
            checkFailed.value = false
            viewModelScope.launch {
                checkFailed.value = runCatching { updates.fetch() }.isFailure
                loading.value = false
            }
        }

        /** Runs the action the current stage offers; the permission stage is handled by the screen. */
        fun primaryAction() {
            val current = state.value
            val release = current.release ?: return
            when (val stage = current.stage) {
                UpdateStage.Available -> installer.download(release)
                is UpdateStage.Failed -> if (stage.reason == UpdateFailure.INSTALL) install(release) else installer.download(release)
                UpdateStage.Ready -> install(release)
                else -> Unit
            }
        }

        fun cancelDownload() = installer.cancel()

        fun installPermissionIntent(): Intent = installer.installPermissionIntent()

        fun skip() {
            val release = state.value.release ?: return
            viewModelScope.launch { updates.skip(release.version) }
            installer.cancel()
        }

        /** Re-reads what may have changed while the user was in system settings or the installer. */
        fun onResume() {
            canInstall.value = installer.canInstall()
            installer.reconcile()
        }

        private fun install(release: AppRelease) {
            viewModelScope.launch { installer.install(release.version) }
        }
    }
