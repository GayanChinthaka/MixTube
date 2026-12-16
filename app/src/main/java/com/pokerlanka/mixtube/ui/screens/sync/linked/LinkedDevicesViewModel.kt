package com.pokerlanka.mixtube.ui.screens.sync.linked

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pokerlanka.mixtube.sync2.engine.ContestSide
import com.pokerlanka.mixtube.sync2.live.LiveConsent
import com.pokerlanka.mixtube.sync2.live.LiveDevices
import com.pokerlanka.mixtube.sync2.live.deviceKind
import com.pokerlanka.mixtube.sync2.service.AutoSync
import com.pokerlanka.mixtube.sync2.service.LastSync
import com.pokerlanka.mixtube.sync2.service.LeftOut
import com.pokerlanka.mixtube.sync2.service.LinkPhase
import com.pokerlanka.mixtube.sync2.service.LinkedActions
import com.pokerlanka.mixtube.sync2.service.LinkedDevice
import com.pokerlanka.mixtube.sync2.service.LinkedError
import com.pokerlanka.mixtube.sync2.service.LinkedSyncWorker
import com.pokerlanka.mixtube.sync2.service.linkedError
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The group as this device sees it; null fields are not known yet. */
internal data class LinkedUiState(
    val linked: Boolean = false,
    val lastSync: LastSync? = null,
    val devices: List<LinkedDevice>? = null,
    /** Devices met on this network while the app runs. */
    val nearby: Map<String, Long> = emptyMap(),
    /** The other devices the live channel reaches now, with what each plays. */
    val presence: Map<String, DevicePresence> = emptyMap(),
    /** What each device told it is ("phone", "tv"…), this one included, for its icon. */
    val kinds: Map<String, String> = emptyMap(),
    val busy: Boolean = false,
    val syncing: Boolean = false,
    val error: LinkedError? = null,
    /** The sides to choose between while two devices have removed each other. */
    val contest: List<ContestSide> = emptyList(),
)

/** What the screen itself holds: the devices it read and the outcome of the last action. */
private data class Local(
    val devices: List<LinkedDevice>? = null,
    val busy: Boolean = false,
    val error: LinkedError? = null,
    val contest: List<ContestSide> = emptyList(),
)

@HiltViewModel
internal class LinkedDevicesViewModel
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val actions: LinkedActions,
        private val liveConsent: LiveConsent,
        private val autoSync: AutoSync,
        private val leftOut: LeftOut,
        live: LiveDevices,
    ) : ViewModel() {
        private val ownKind = deviceKind(context)

        /** Which devices may play here and control playback (spec/live.md, Consent). */
        val consent: StateFlow<Map<String, Boolean>> =
            liveConsent.remembered.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

        fun setConsent(
            id: String,
            allowed: Boolean?,
        ) {
            viewModelScope.launch { if (allowed == null) liveConsent.forget(id) else liveConsent.remember(id, allowed) }
        }

        private val local = MutableStateFlow(Local())

        val state: StateFlow<LinkedUiState> =
            combine(
                actions.group,
                actions.lastSync,
                actions.nearby,
                actions.syncing,
                combine(local, live.devices, live.online) { l, peers, reachable ->
                    Triple(l, peers, devicePresence(peers, reachable, System.currentTimeMillis(), live::isOnline))
                },
            ) { group, lastSync, nearby, syncing, (l, peers, presence) ->
                val kinds = peers.mapNotNull { (did, peer) -> peer.kind?.let { did to it } }.toMap()
                val own = l.devices?.firstOrNull { it.thisDevice }?.id
                LinkedUiState(
                    linked = group != null,
                    lastSync = lastSync,
                    devices = l.devices,
                    nearby = nearby,
                    presence = presence,
                    kinds = if (own != null) kinds + (own to ownKind) else kinds,
                    busy = l.busy,
                    syncing = syncing,
                    error = l.error ?: lastSync?.error,
                    contest = l.contest,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LinkedUiState())

        val link: StateFlow<LinkPhase> = actions.link

        /** Whether this device syncs on its own. */
        val autoSyncOn: StateFlow<Boolean> = autoSync.enabled.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

        fun setAutoSync(on: Boolean) {
            viewModelScope.launch { autoSync.set(on) }
        }

        /** The collections this device leaves out of its links. */
        val leftOutCollections: StateFlow<Set<String>> =
            leftOut.collections.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

        fun setLeftOut(collections: Set<String>) {
            viewModelScope.launch { leftOut.set(collections) }
        }

        /** Runs one user action with the shared busy flag, showing its failure as the error. */
        private fun run(action: suspend () -> Unit) {
            viewModelScope.launch {
                local.update { it.copy(busy = true, error = null) }
                val error =
                    try {
                        action()
                        null
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        e.linkedError()
                    }
                local.update { it.copy(busy = false, error = error) }
            }
        }

        fun refreshDevices() = run { local.update { it.copy(devices = actions.devices()) } }

        fun rename(
            id: String,
            name: String,
        ) = run {
            actions.rename(id, name)
            local.update { it.copy(devices = actions.devices()) }
        }

        fun remove(
            id: String,
            also: List<String> = emptyList(),
        ) = run {
            actions.remove(id, also)
            local.update { it.copy(devices = actions.devices()) }
        }

        suspend fun addedBy(id: String): List<String> = runCatching { actions.addedBy(id) }.getOrDefault(emptyList())

        fun leave() =
            run {
                actions.leave()
                local.value = Local()
            }

        val leaveFailed: StateFlow<LinkedError?> = actions.leaveFailed

        fun keepGroup() = actions.keepGroup()

        fun forget() =
            run {
                actions.forget()
                local.value = Local()
            }

        fun syncNow() = actions.syncNow()

        fun loadContest() = run { local.update { it.copy(contest = actions.contest()) } }

        fun keepSide(entry: String) =
            run {
                actions.keepSide(entry)
                local.update { it.copy(contest = emptyList()) }
            }

        fun showCode() = actions.showCode()

        fun enterQr(text: String) = actions.enterQr(text)

        fun enterCode(code: String) = actions.enterCode(code)

        fun closeLink() {
            actions.cancel()
            if (state.value.linked) refreshDevices()
        }
    }
