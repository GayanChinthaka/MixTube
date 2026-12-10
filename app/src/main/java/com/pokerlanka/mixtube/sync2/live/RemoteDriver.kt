package com.pokerlanka.mixtube.sync2.live

import com.pokerlanka.mixtube.data.local.PlayerPreferences
import com.pokerlanka.mixtube.di.ApplicationScope
import com.pokerlanka.mixtube.player.PlaybackTarget
import com.pokerlanka.mixtube.player.RemotePlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Drives the device the user chose in "Play on" from this one, Spotify Connect style: every playback
 * action in the app goes there.
 */
@Singleton
class RemoteDriver
    @Inject
    constructor(
        private val choice: RemoteChoice,
        private val handoff: Handoff,
        private val devices: LiveDevices,
        private val preferences: PlayerPreferences,
        @ApplicationScope private val scope: CoroutineScope,
    ) : RemotePlayer {
        private fun now(): LiveMessage.Now? = choice.did.value?.let { devices.devices.value[it]?.now }

        override val playing: Boolean get() = now()?.state == LiveMessage.PLAYING

        override val queue: List<String> get() = now()?.let(::queueOf).orEmpty()

        override val index: Int get() = now()?.let(::indexOf) ?: -1

        override fun command(
            cmd: String,
            pos: Long?,
        ) {
            val did = choice.did.value ?: return
            scope.launch { handoff.control(did, cmd, pos) }
        }

        override fun play(
            queue: List<String>,
            index: Int,
            music: Boolean,
        ) {
            val did = choice.did.value ?: return
            scope.launch { handoff.play(did, queue, index, music) }
        }

        override fun setQueue(ids: List<String>) {
            val did = choice.did.value ?: return
            if (ids == queue) return
            scope.launch { handoff.control(did, "queue", queue = ids) }
        }

        override fun release() = choice.clear()

        /** Sends the app's playback actions to the chosen device while there is one. */
        fun install() {
            scope.launch {
                choice.did.collect {
                    // Another target (a TV the music is cast to) is left alone unless a device is chosen here.
                    val other = PlaybackTarget.remote?.takeIf { remote -> remote !== this@RemoteDriver }
                    if (it != null) {
                        other?.release()
                        PlaybackTarget.remote = this@RemoteDriver
                    } else if (other == null) {
                        PlaybackTarget.remote = null
                        PlaybackTarget.followed.value = null
                    }
                }
            }
            scope.launch { tellIncognito() }
        }

        /**
         * Tells the chosen device whether this one is in Incognito when it is chosen and whenever the switch
         * changes, and tells the device it stops driving that Incognito is over.
         */
        private suspend fun tellIncognito() {
            var told: String? = null
            choice.did.collectLatest { did ->
                told?.takeIf { it != did }?.let { handoff.tellIncognito(it, incognito = false) }
                told = did
                // The switch is only watched while a device is driven from here.
                if (did != null) preferences.incognitoModeActive.distinctUntilChanged().collect { handoff.tellIncognito(did, it) }
            }
        }

        /** Keeps the choice current while live runs. */
        suspend fun run() =
            coroutineScope {
                launch { choice.watch(merge(devices.devices, devices.online)) { devices.isOnline(it) } }
                combine(choice.did, devices.devices) { did, peers -> did?.let { peers[it] } }
                    .distinctUntilChanged { old, new -> old?.now == new?.now }
                    .collectLatest {
                        if (PlaybackTarget.remote == null || PlaybackTarget.remote === this@RemoteDriver) {
                            PlaybackTarget.followed.value = null
                        }
                    }
            }
    }

private fun queueOf(now: LiveMessage.Now): List<String> = now.queue.ifEmpty { listOfNotNull(now.video) }

private fun indexOf(now: LiveMessage.Now): Int =
    now.index.takeIf { queueOf(now).getOrNull(it) == now.video } ?: queueOf(now).indexOf(now.video)
