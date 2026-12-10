package com.pokerlanka.mixtube.sync2.live

import com.pokerlanka.mixtube.data.local.PlayerPreferences
import com.pokerlanka.mixtube.data.local.RemoteIncognito
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A device that hasn't answered by then didn't take the request. Longer than the 20 s a receiving device waits
 * for playback to start, so a slow start is never reported as a failure while that device goes on to play it.
 */
private const val RESULT_MS = 25_000L

/** Why playback didn't move to another device, for the user to be told. */
enum class MoveFailure {
    /** No answer: the device went off the network, or MixTube isn't running there. */
    UNREACHABLE,

    /** The user there said no. */
    DECLINED,

    /** It answered, but couldn't play it. */
    UNAVAILABLE,
}

/** What went wrong with the move [this] answers, or null when it went ahead. */
internal fun LiveMessage.Result?.moveFailure(): MoveFailure? =
    when {
        this == null -> MoveFailure.UNREACHABLE
        ok -> null
        reason == "declined" -> MoveFailure.DECLINED
        else -> MoveFailure.UNAVAILABLE
    }

/**
 * Handoff and remote control between the group's devices, like a single active player (spec/live.md,
 * Playing on another device): this device answers `play` and `cmd` addressed to it, once the user
 * allows the sender, and sends them to others.
 */
@Singleton
class Handoff
    @Inject
    constructor(
        private val live: LiveChannel,
        private val devices: LiveDevices,
        private val consent: LiveConsent,
        private val local: LocalPlayback,
        private val now: NowPlaying,
        private val preferences: PlayerPreferences,
    ) {
        private val waiting = ConcurrentHashMap<Long, CompletableDeferred<LiveMessage.Result>>()
        private val applied = MutableSharedFlow<String>(extraBufferCapacity = 4)

        /** Devices whose `play` or `cmd` this device just applied, so it can say who drives it. */
        val controlledBy: SharedFlow<String> = applied.asSharedFlow()

        /** Results that came back before their request was registered, on a fast LAN. */
        private val early = ConcurrentHashMap<Long, LiveMessage.Result>()

        /** Answers what other devices send until cancelled; a question to the user never holds up the rest. */
        suspend fun run() {
            coroutineScope {
                live.messages.collect { received ->
                    devices.heard(received)
                    launch { handle(received) }
                }
            }
        }

        private suspend fun handle(received: LiveReceived) {
            val me = live.me() ?: return
            when (val message = received.message) {
                is LiveMessage.Play -> {
                    if (message.to == me) {
                        answer(received, message.incognito) { local.start(message, devices.devices.value[received.sender]?.now) }
                    }
                }

                is LiveMessage.Cmd -> {
                    when {
                        message.to != me -> Unit
                        message.cmd == LiveMessage.INCOGNITO -> followIncognito(received, message.incognito == true)
                        else -> answer(received, message.incognito) { local.command(message) }
                    }
                }

                is LiveMessage.Result -> {
                    if (message.to ==
                        me
                    ) {
                        waiting.remove(message.ref)?.complete(message) ?: early.put(message.ref, message)
                    }
                }

                else -> {
                    Unit
                }
            }
        }

        private suspend fun answer(
            received: LiveReceived,
            incognito: Boolean?,
            apply: suspend () -> String?,
        ) {
            val allowed = consent.allows(received.sender)
            // Set before playback starts, so not even its first moments are recorded.
            if (allowed) RemoteIncognito.set(incognito == true)
            val reason = if (allowed) apply() else "declined"
            live.send(LiveMessage.Result(received.sender, received.seq, reason == null, reason))
            if (reason == null) applied.emit(received.sender)
        }

        /**
         * Follows the driving device into or out of Incognito. Leaving it is always allowed; entering it
         * takes a device already allowed here, since this message never puts a question to the user.
         */
        private suspend fun followIncognito(
            received: LiveReceived,
            incognito: Boolean,
        ) {
            val ok = !incognito || consent.remembered(received.sender) == true
            if (ok) RemoteIncognito.set(incognito)
            live.send(LiveMessage.Result(received.sender, received.seq, ok, "declined".takeUnless { ok }))
        }

        /** Tells [to], the device driven from here, whether this device is in Incognito, so it records nothing either. */
        suspend fun tellIncognito(
            to: String,
            incognito: Boolean,
        ) {
            live.send(LiveMessage.Cmd(to, LiveMessage.INCOGNITO, incognito = incognito.takeIf { it }))
        }

        /** True while this device's own Incognito is on, as sent with a `play` or `cmd`; null otherwise, which older apps leave out. */
        private suspend fun incognito(): Boolean? = preferences.incognitoModeActive.first().takeIf { it }

        /**
         * Moves this device's session to [to]; this device stops only once [to] says it started, so a failed
         * handoff never stops the music. Returns why it failed, or null.
         */
        suspend fun transfer(to: String): MoveFailure? {
            val current = now.snapshot()
            val video = current.video ?: return MoveFailure.UNAVAILABLE
            val play =
                LiveMessage.Play(
                    to,
                    video,
                    current.pos,
                    current.music,
                    current.link,
                    current.queue,
                    current.index,
                    LiveMessage.PLAYING,
                    incognito(),
                )
            val failure = request(play).moveFailure()
            if (failure == null) local.release()
            return failure
        }

        /**
         * Brings the session of the device the user drives, [from], or else the current device's,
         * here: it pauses, and this device starts from its latest `now`.
         */
        suspend fun pull(from: String? = null): Boolean {
            val active = devices.controlled(from) ?: return false
            val playing = active.now ?: return false
            val video = playing.video ?: return false
            val me = live.me() ?: return false
            live.send(LiveMessage.Cmd(active.did, "pause"))
            val position = active.position(System.currentTimeMillis())
            val play = LiveMessage.Play(me, video, position, playing.music, playing.link, playing.queue, playing.index, LiveMessage.PLAYING)
            // Playback is back here under this device's own switch.
            RemoteIncognito.end()
            return local.start(play, playing) == null
        }

        /**
         * Moves the session of [from], the device the user drives from here, to [to]: [to] starts it
         * from [from]'s latest `now`, and only then does [from] pause. Returns why it failed, or null.
         */
        suspend fun move(
            from: String,
            to: String,
        ): MoveFailure? {
            val source = devices.devices.value[from] ?: return MoveFailure.UNREACHABLE
            val session = source.now ?: return MoveFailure.UNAVAILABLE
            val video = session.video ?: return MoveFailure.UNAVAILABLE
            val at = System.currentTimeMillis()
            val play =
                LiveMessage.Play(
                    to,
                    video,
                    source.position(at),
                    session.music,
                    session.link,
                    session.queue,
                    session.index,
                    session.state,
                    incognito(),
                )
            val failure = request(play).moveFailure()
            if (failure == null) live.send(LiveMessage.Cmd(from, "pause"))
            return failure
        }

        /** Controls playback on [to]; true once it applied the command. */
        suspend fun control(
            to: String,
            cmd: String,
            pos: Long? = null,
            vol: Int? = null,
            queue: List<String>? = null,
        ): Boolean = request(LiveMessage.Cmd(to, cmd, pos, vol, queue, incognito()))?.ok == true

        /** Starts [queue] at [index] on [to], the device the user drives from here; true once it started. */
        suspend fun play(
            to: String,
            queue: List<String>,
            index: Int,
            music: Boolean,
        ): Boolean {
            val (ids, at) = queueWindow(queue, index) ?: return false
            val play = LiveMessage.Play(to, ids[at], 0, music, now.snapshot().link, ids, at, LiveMessage.PLAYING, incognito())
            return request(play)?.ok == true
        }

        private suspend fun request(message: LiveMessage): LiveMessage.Result? {
            val seq = live.send(message) ?: return null
            val answer = CompletableDeferred<LiveMessage.Result>()
            waiting[seq] = answer
            early.remove(seq)?.let { answer.complete(it) }
            return try {
                withTimeoutOrNull(RESULT_MS) { answer.await() }
            } finally {
                waiting.remove(seq)
            }
        }
    }

/** At most [LiveMessage.QUEUE_LIMIT] of [queue] around [index], with where [index] lands in it; null when [index] is outside. */
internal fun queueWindow(
    queue: List<String>,
    index: Int,
): Pair<List<String>, Int>? {
    if (index !in queue.indices) return null
    val start = (index - LiveMessage.QUEUE_LIMIT / 2).coerceIn(0, (queue.size - LiveMessage.QUEUE_LIMIT).coerceAtLeast(0))
    return queue.subList(start, (start + LiveMessage.QUEUE_LIMIT).coerceAtMost(queue.size)) to index - start
}
