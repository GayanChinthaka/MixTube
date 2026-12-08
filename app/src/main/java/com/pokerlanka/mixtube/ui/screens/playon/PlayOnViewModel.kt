package com.pokerlanka.mixtube.ui.screens.playon

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pokerlanka.mixtube.sync2.lan.LanSync
import com.pokerlanka.mixtube.sync2.live.ConsentAnswer
import com.pokerlanka.mixtube.sync2.live.ConsentRequest
import com.pokerlanka.mixtube.sync2.live.Handoff
import com.pokerlanka.mixtube.sync2.live.LiveChannel
import com.pokerlanka.mixtube.sync2.live.LiveConsent
import com.pokerlanka.mixtube.sync2.live.LiveDevices
import com.pokerlanka.mixtube.sync2.live.LiveMessage
import com.pokerlanka.mixtube.sync2.live.LivePeer
import com.pokerlanka.mixtube.sync2.live.LocalPlayback
import com.pokerlanka.mixtube.sync2.live.MoveFailure
import com.pokerlanka.mixtube.sync2.live.NowPlaying
import com.pokerlanka.mixtube.sync2.live.RemoteChoice
import com.pokerlanka.mixtube.sync2.live.TrackDetails
import com.pokerlanka.mixtube.sync2.live.deviceKind
import com.pokerlanka.mixtube.sync2.service.LinkedActions
import com.pokerlanka.mixtube.sync2.service.LinkedDevice
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A move that hasn't settled by then is given up as unreachable, so the sheet never stays busy. Above the
 * 25 s a move waits for the other device's answer.
 */
private const val MOVE_TIMEOUT_MS = 30_000L

/** How long an optimistic Play/Pause/Seek/Volume override lasts before falling back to device state. */
private const val OPTIMISTIC_TTL_MS = 4_000L

/** Whether the "Play on" sheet is open, shared by the buttons that open it and the shell that shows it. */
@Singleton
class PlayOnSheet
    @Inject
    constructor() {
        val open = MutableStateFlow(false)
    }

/** Where a device sits in the list (spec/live.md, Playing on another device). */
enum class PlayOnGroup { PLAYING, AVAILABLE, OFFLINE }

/**
 * A device of the group as the sheet shows it; [now] is what it plays, [seenAt] when it was last
 * heard of, [nearby] whether it was met on this network.
 */
data class PlayOnDevice(
    val did: String,
    val name: String,
    val kind: String,
    val thisDevice: Boolean,
    val group: PlayOnGroup,
    val now: LiveMessage.Now?,
    val seenAt: Long?,
    val nearby: Boolean = false,
)

/** A move to [did] that didn't happen, and why, which that device's row says until the next move. */
data class PlayOnFailure(
    val did: String,
    val reason: MoveFailure,
)

/** Another device's session as the players show it. */
data class Elsewhere(
    val did: String,
    val name: String,
    val now: LiveMessage.Now,
) {
    val playing: Boolean get() = now.state == LiveMessage.PLAYING
}

/** What plays on the active device. */
data class PlayOnSession(
    val device: PlayOnDevice,
    val now: LiveMessage.Now,
    val nowAt: Long = 0L,
) {
    fun estimatedPositionAt(atMs: Long): Long {
        if (now.state != LiveMessage.PLAYING || nowAt <= 0L) return now.pos.coerceAtLeast(0L)
        val moved = now.pos + (atMs - nowAt).coerceAtLeast(0L)
        return if (now.dur > 0L) moved.coerceIn(0L, now.dur) else moved.coerceAtLeast(0L)
    }
}

private data class OptimisticControl(
    val id: Long,
    val did: String,
    val baseNowAt: Long,
    val appliedAtMs: Long,
    val state: String? = null,
    val pos: Long? = null,
    val vol: Int? = null,
)

/** The "Play on" sheet: the active session, the devices, and moving playback between them. */
@HiltViewModel
class PlayOnViewModel
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val actions: LinkedActions,
        private val channel: LiveChannel,
        private val live: LiveDevices,
        private val handoff: Handoff,
        private val playback: LocalPlayback,
        private val nowPlaying: NowPlaying,
        private val consent: LiveConsent,
        private val remote: RemoteChoice,
        private val details: TrackDetails,
        lan: LanSync,
        sheet: PlayOnSheet,
    ) : ViewModel() {
        private val local = MutableStateFlow<LiveMessage.Now?>(null)
        private val localAt = MutableStateFlow(0L)
        private val roster = MutableStateFlow<List<LinkedDevice>>(emptyList())
        private val moving = MutableStateFlow(false)
        private val target = MutableStateFlow<String?>(null)
        private val failure = MutableStateFlow<PlayOnFailure?>(null)
        private val me = MutableStateFlow<String?>(null)
        private val closedHints = MutableStateFlow<Map<String, String?>>(emptyMap())
        private val optimistic = MutableStateFlow<OptimisticControl?>(null)
        private var nextOptimisticId = 0L

        private val names = MutableStateFlow<Map<String, String>>(emptyMap())

        val open: MutableStateFlow<Boolean> = sheet.open

        init {
            viewModelScope.launch { names.value = channel.names() }
        }

        /**
         * The session of the device the user chose to drive from here, which the players then show
         * and control (Spotify Connect style).
         */
        val elsewhere: StateFlow<Elsewhere?> =
            combine(remote.did, live.devices, names, optimistic) { did, peers, known, opt ->
                val peer = did?.let { peers[it] } ?: return@combine null
                val rawNow = peer.now?.takeIf { it.video != null } ?: return@combine null
                val (effectiveNow, _) = applyOptimistic(did, rawNow, peer.nowAt, opt)
                Elsewhere(did, known[did] ?: did.take(8), effectiveNow)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

        /**
         * Another device playing on its own while the user drives none, which the mini player slot
         * offers when this device plays nothing. It goes when that device's `now` grows stale, checked
         * once at that moment rather than on a timer.
         */
        @OptIn(ExperimentalCoroutinesApi::class)
        val playingElsewhere: StateFlow<Elsewhere?> =
            combine(remote.did, live.devices, closedHints) { did, peers, closed ->
                { at: Long -> findPlayingElsewhere(peers, did, closed, at) }
            }.transformLatest { find ->
                val found = find(System.currentTimeMillis())
                emit(found)
                if (found != null) {
                    delay(found.expiresAt - System.currentTimeMillis())
                    emit(find(System.currentTimeMillis()))
                }
            }.combine(names) { found, known ->
                found?.peer?.let { peer -> peer.now?.let { Elsewhere(peer.did, known[peer.did] ?: peer.did.take(8), it) } }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

        /** Drives the device [hint] shows, so the players show and control it. */
        fun drive(hint: Elsewhere) = remote.choose(hint.did)

        /** Brings what [hint] shows here: that device pauses and this one starts where it was. */
        fun playHere(hint: Elsewhere) = act { pullHere(hint.did) }

        /** Hides [hint] until its device plays another track. */
        fun closeHint(hint: Elsewhere) = closedHints.update { withClosedHint(it, hint.did, hint.now.video) }

        /** Drives the device the players show as playing elsewhere. */
        fun controlElsewhere(cmd: String) {
            val did = remote.did.value ?: return
            sendRemoteCommand(did, cmd)
        }

        /** Shown when the group can reach a device: the server's live channel is up, or a LAN peer is near. */
        val available: StateFlow<Boolean> =
            combine(actions.group, channel.connected, lan.nearby) { group, transports, nearby ->
                group != null && (transports.isNotEmpty() || nearby.isNotEmpty())
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

        val busy: StateFlow<Boolean> = moving.asStateFlow()

        /** The device playback is being moved to, while the move runs. */
        val movingTo: StateFlow<String?> = target.asStateFlow()

        /** The last move that failed and why, until the next move or until the sheet opens again. */
        val failed: StateFlow<PlayOnFailure?> = failure.asStateFlow()

        val consentRequest: StateFlow<ConsentRequest?> = consent.request

        val controlledBy: SharedFlow<String> = handoff.controlledBy

        val devices: StateFlow<List<PlayOnDevice>> =
            combine(
                roster,
                live.devices,
                live.online,
                lan.nearby,
                combine(local, me) { now, id -> now to id },
            ) { all, peers, _, nearby, (localNow, id) ->
                val at = System.currentTimeMillis()
                playOnDevices(all, peers, nearby, localNow, id, deviceKind(context)) { live.isOnline(it, at) }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

        /** The active device's session: this device playing, else the device driven from here, else what this one holds. */
        val session: StateFlow<PlayOnSession?> =
            combine(devices, remote.did, live.devices, localAt, optimistic) { list, driven, peers, mineAt, opt ->
                sessionOf(list, driven, peers, mineAt, opt)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

        /** The device the sheet checks: the session's, else this one. */
        val activeDevice: StateFlow<String?> =
            combine(session, devices) { current, list -> current?.device?.did ?: list.firstOrNull { it.thisDevice }?.did }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

        private fun sessionOf(
            list: List<PlayOnDevice>,
            driven: String?,
            peers: Map<String, LivePeer>,
            mineAt: Long,
            opt: OptimisticControl?,
        ): PlayOnSession? {
            val mine = list.firstOrNull { it.thisDevice }
            val here = mine?.now?.takeIf { it.video != null }
            if (mine != null && here?.state == LiveMessage.PLAYING) return PlayOnSession(mine, here, mineAt)
            live.controlled(driven)?.let { peer ->
                val rawNow = peer.now ?: return@let
                // Before the sheet reads the roster, the live channel says enough about the device.
                val device =
                    list.firstOrNull { it.did == peer.did }
                        ?: PlayOnDevice(peer.did, nameOf(peer.did), peer.kind ?: "phone", false, PlayOnGroup.PLAYING, rawNow, peer.heardAt)
                val peerNowAt = peers[peer.did]?.nowAt ?: peer.nowAt
                val (effectiveNow, effectiveAt) = applyOptimistic(peer.did, rawNow, peerNowAt, opt)
                return PlayOnSession(device, effectiveNow, effectiveAt)
            }
            return if (mine != null && here != null) PlayOnSession(mine, here, mineAt) else null
        }

        /**
         * Reads the devices once and what plays here, then again each time playback, seeks, or the
         * media volume change here, until the sheet closes. Other devices tell their own changes.
         */
        suspend fun watch() {
            failure.value = null
            me.value = channel.me()
            refreshLocalSnapshot()
            roster.value = runCatching { actions.devices() }.getOrDefault(roster.value)
            merge(nowPlaying.changes, nowPlaying.seekEvent, volumeChanges(context))
                .conflate()
                .collect { refreshLocalSnapshot() }
        }

        private suspend fun refreshLocalSnapshot() {
            local.value = nowPlaying.snapshot()
            localAt.value = System.currentTimeMillis()
        }

        /**
         * Picks [device]: this device pulls playback back; another one is driven from here, getting the
         * driven device's session, or this device's when this one plays or it holds nothing to drive.
         */
        fun playOn(device: PlayOnDevice) =
            act(to = device.did) {
                val driven = remote.did.value
                when {
                    device.thisDevice -> {
                        pullHere(driven)
                    }

                    driven != null && driven != device.did -> {
                        handoff.move(driven, device.did).also { if (it == null) remote.choose(device.did) }
                    }

                    local.value?.state != LiveMessage.PLAYING && device.now?.video != null -> {
                        remote.choose(device.did)
                        null
                    }

                    else -> {
                        handoff.transfer(device.did).also { if (it == null) remote.choose(device.did) }
                    }
                }
            }

        /** Drives the active session, here or on another device without blocking subsequent taps. */
        fun control(
            session: PlayOnSession,
            cmd: String,
            pos: Long? = null,
            vol: Int? = null,
        ) {
            if (session.device.thisDevice) {
                viewModelScope.launch {
                    playback.command(LiveMessage.Cmd(session.device.did, cmd, pos, vol))
                    refreshLocalSnapshot()
                }
            } else {
                remote.choose(session.device.did)
                sendRemoteCommand(session.device.did, cmd, pos, vol)
            }
        }

        private fun sendRemoteCommand(
            did: String,
            cmd: String,
            pos: Long? = null,
            vol: Int? = null,
        ) {
            val peer = live.devices.value[did]
            val peerNow = peer?.now
            val baseNowAt = peer?.nowAt ?: 0L
            val atMs = System.currentTimeMillis()
            val optimisticId = ++nextOptimisticId
            val previous = optimistic.value?.takeIf { it.did == did && baseNowAt <= it.baseNowAt }
            val currentEstimatedPos =
                when {
                    previous?.pos != null && (previous.state ?: peerNow?.state) == LiveMessage.PLAYING -> {
                        val moved = previous.pos + (atMs - previous.appliedAtMs).coerceAtLeast(0L)
                        peerNow?.dur?.takeIf { it > 0L }?.let { moved.coerceIn(0L, it) } ?: moved
                    }

                    previous?.pos != null -> {
                        previous.pos
                    }

                    else -> {
                        peer?.position(atMs)
                    }
                }

            val nextOptimistic =
                when (cmd) {
                    "play" -> {
                        OptimisticControl(
                            optimisticId,
                            did,
                            baseNowAt,
                            atMs,
                            state = LiveMessage.PLAYING,
                            pos = currentEstimatedPos,
                            vol = previous?.vol,
                        )
                    }

                    "pause" -> {
                        OptimisticControl(
                            optimisticId,
                            did,
                            baseNowAt,
                            atMs,
                            state = LiveMessage.PAUSED,
                            pos = currentEstimatedPos,
                            vol = previous?.vol,
                        )
                    }

                    "seek" -> {
                        OptimisticControl(optimisticId, did, baseNowAt, atMs, state = previous?.state, pos = pos, vol = previous?.vol)
                    }

                    "volume" -> {
                        OptimisticControl(
                            optimisticId,
                            did,
                            baseNowAt,
                            atMs,
                            state = previous?.state,
                            pos = previous?.pos,
                            vol = vol,
                        )
                    }

                    else -> {
                        null
                    }
                }
            if (nextOptimistic != null) {
                optimistic.value = nextOptimistic
            } else {
                optimistic.value = null
            }

            viewModelScope.launch {
                val ok = handoff.control(did, cmd, pos, vol)
                if (!ok && optimistic.value?.id == optimisticId) {
                    optimistic.value = null
                }
            }
            if (nextOptimistic != null) {
                viewModelScope.launch {
                    delay(OPTIMISTIC_TTL_MS)
                    if (optimistic.value?.id == optimisticId) {
                        optimistic.value = null
                    }
                }
            }
        }

        private fun applyOptimistic(
            did: String,
            now: LiveMessage.Now,
            nowAt: Long,
            override: OptimisticControl?,
        ): Pair<LiveMessage.Now, Long> {
            if (override == null || override.did != did || nowAt > override.baseNowAt) return now to nowAt
            return now.copy(
                state = override.state ?: now.state,
                pos = override.pos ?: now.pos,
                vol = override.vol ?: now.vol,
            ) to maxOf(nowAt, override.appliedAtMs)
        }

        fun answer(
            request: ConsentRequest,
            answer: ConsentAnswer,
        ) = consent.answer(request, answer)

        /** The name the user knows a device by. */
        fun nameOf(did: String): String = devices.value.firstOrNull { it.did == did }?.name ?: names.value[did] ?: did.take(8)

        /** Playback here again; a session that couldn't start here is unavailable. */
        private suspend fun pullHere(from: String?): MoveFailure? = if (handoff.pull(from)) null else MoveFailure.UNAVAILABLE

        /**
         * Runs one action at a time, given up after [MOVE_TIMEOUT_MS]; [to] names the device a move goes to,
         * which its row shows, and which says why when the move fails.
         */
        private fun act(
            to: String? = null,
            block: suspend () -> MoveFailure?,
        ) {
            if (moving.value) return
            viewModelScope.launch {
                moving.value = true
                target.value = to
                failure.value = null
                try {
                    // Wrapped, as a move that went ahead returns null too.
                    val settled = withTimeoutOrNull(MOVE_TIMEOUT_MS) { Result.success(block()) }
                    val failed = if (settled == null) MoveFailure.UNREACHABLE else settled.getOrNull()
                    local.value = nowPlaying.snapshot()
                    if (failed != null && to != null) failure.value = PlayOnFailure(to, failed)
                } finally {
                    target.value = null
                    moving.value = false
                }
            }
        }
    }

/**
 * The group's devices for the sheet: playing when their latest `now` plays, available when this
 * device can reach them, offline otherwise with when they were last seen (spec/live.md).
 */
internal fun playOnDevices(
    roster: List<LinkedDevice>,
    peers: Map<String, LivePeer>,
    nearby: Map<String, Long>,
    localNow: LiveMessage.Now?,
    me: String?,
    ownKind: String,
    online: (String) -> Boolean,
): List<PlayOnDevice> =
    roster.map { device ->
        val peer = peers[device.id]
        val mine = device.thisDevice || device.id == me
        val now = if (mine) localNow else peer?.now
        PlayOnDevice(
            did = device.id,
            name = device.name.ifEmpty { device.id.take(8) },
            kind = if (mine) ownKind else peer?.kind ?: if (device.platform == "android") "phone" else "desktop",
            thisDevice = mine,
            group =
                when {
                    now?.video != null && now.state == LiveMessage.PLAYING -> PlayOnGroup.PLAYING
                    mine || online(device.id) || device.id in nearby -> PlayOnGroup.AVAILABLE
                    else -> PlayOnGroup.OFFLINE
                },
            now = now,
            seenAt = listOfNotNull(device.seen, nearby[device.id], peer?.heardAt?.takeIf { it > 0 }).maxOrNull(),
            nearby = !mine && device.id in nearby,
        )
    }

/** Each change of the media volume, which the platform saves to system settings as it moves. */
private fun volumeChanges(context: Context): Flow<Unit> =
    callbackFlow {
        val observer =
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    trySend(Unit)
                }
            }
        context.contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, observer)
        awaitClose { context.contentResolver.unregisterContentObserver(observer) }
    }
