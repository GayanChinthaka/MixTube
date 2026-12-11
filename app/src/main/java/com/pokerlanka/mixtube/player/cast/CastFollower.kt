package com.pokerlanka.mixtube.player.cast

import androidx.annotation.MainThread
import com.pokerlanka.mixtube.data.model.Video
import com.pokerlanka.mixtube.di.ApplicationScope
import com.pokerlanka.mixtube.player.CastTransport
import com.pokerlanka.mixtube.player.EnhancedPlayerManager
import com.pokerlanka.mixtube.player.GlobalPlayerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Turns the phone's player into a remote for the Cast device while a session is open, as YouTube
 * does: play, pause and seek go to the device, the phone's player stays paused, and each video the
 * queue or autoplay moves to is cast in turn. A video that can't be cast ends the session and plays
 * here; when the session ends, the phone picks up where the device was.
 */
@Singleton
class CastFollower
    @Inject
    constructor(
        private val controller: CastController,
        private val playerManager: EnhancedPlayerManager,
        @ApplicationScope private val scope: CoroutineScope,
    ) : CastTransport {
        private var installed = false
        private var playHereAfterSession = false
        private var maxHeight = 0

        @MainThread
        fun install() {
            if (installed) return
            installed = true
            scope.launch(Dispatchers.Main.immediate) {
                controller.castingTo
                    .map { it != null }
                    .distinctUntilChanged()
                    .collectLatest { casting -> if (casting) follow() }
            }
        }

        /** Sends [video] to [target] from where the phone is in it; false when it has no stream a Cast device plays. */
        @MainThread
        internal fun cast(
            target: CastTarget,
            video: Video,
        ): Boolean {
            if (!controller.cast(target, requestFor(video, phonePositionMs()))) return false
            playerManager.getPlayer()?.pause()
            return true
        }

        override fun play() {
            if (!onDevice()) return
            val videoId = controller.playback.value?.videoId ?: return
            // A receiver that finished the video has nothing left to resume, so the video goes again from the start.
            if (controller.hasFinished(videoId)) castFromHere(videoId, positionMs = 0L) else controller.play()
        }

        override fun pause() {
            if (onDevice()) controller.pause()
        }

        override val playing: Boolean get() = controller.playback.value?.playing == true

        override val positionMs: Long get() = controller.positionMs()

        override fun seekTo(positionMs: Long) {
            if (onDevice()) controller.seekTo(positionMs.coerceAtLeast(0L))
        }

        override fun setSpeed(speed: Float) {
            if (onDevice()) controller.setPlaybackRate(speed)
        }

        /** The device can't switch a stream in place, so it is sent the video again from where it is. */
        override fun setMaxHeight(height: Int) {
            maxHeight = height
            val videoId = controller.playback.value?.videoId ?: return
            if (onDevice()) castFromHere(videoId, controller.positionMs())
        }

        // While casting, getCurrentPosition() answers for the device; a video the queue moved to starts where the phone has it.
        private fun phonePositionMs(): Long = playerManager.getPlayer()?.currentPosition ?: 0L

        private fun onDevice(): Boolean {
            val videoId = playerManager.playerState.value.currentVideoId ?: return false
            return controller.playback.value?.videoId == videoId
        }

        private suspend fun follow() {
            playerManager.castTransport = this
            playerManager.getPlayer()?.pause()
            try {
                coroutineScope {
                    // The session, the notification or a queue advance can start the phone's player directly.
                    launch {
                        playerManager.playerState
                            .map { it.playWhenReady }
                            .distinctUntilChanged()
                            .filter { it }
                            .collect { playerManager.getPlayer()?.pause() }
                    }
                    launch {
                        controller.finished.collect { videoId ->
                            if (videoId == playerManager.playerState.value.currentVideoId) onDeviceFinished(videoId)
                        }
                    }
                    playerManager.playerState
                        .map { state -> state.currentVideoId.takeIf { state.isPrepared } }
                        .filterNotNull()
                        .distinctUntilChanged()
                        .collect { videoId ->
                            if (videoId != controller.playback.value?.videoId) castFromHere(videoId, phonePositionMs())
                        }
                }
            } finally {
                maxHeight = 0
                playerManager.castTransport = null
                handBack()
            }
        }

        private fun onDeviceFinished(videoId: String) {
            if (playerManager.playerState.value.isLooping) {
                castFromHere(videoId, positionMs = 0L)
            } else {
                playerManager.onCastPlaybackEnded()
            }
        }

        private fun castFromHere(
            videoId: String,
            positionMs: Long,
        ) {
            val video = GlobalPlayerState.currentVideo.value?.takeIf { it.id == videoId } ?: return
            val request = requestFor(video, positionMs)
            if (request.attempts.isNotEmpty() && controller.castToSession(request)) return
            playHereAfterSession = true
            controller.stop()
        }

        private fun handBack() {
            val ended = controller.takeEndedAt()
            if (ended != null && ended.first == playerManager.playerState.value.currentVideoId && ended.second > 0L) {
                playerManager.seekTo(ended.second)
            }
            if (playHereAfterSession) {
                playHereAfterSession = false
                playerManager.play()
            }
        }

        private fun requestFor(
            video: Video,
            positionMs: Long,
        ): CastRequest {
            val currentPlayerUrl =
                playerManager
                    .getPlayer()
                    ?.currentMediaItem
                    ?.localConfiguration
                    ?.uri
                    ?.toString()
            val (videoOnlyStreams, muxedStreams) = playerManager.getCastVideoStreams().partition { it.isVideoOnly }
            return CastRequest(
                videoId = video.id,
                title = video.title,
                thumbnailUrl = video.thumbnailUrl.takeIf { it.isNotBlank() },
                // A video the queue just moved to can be ready before the player knows its length.
                durationSeconds = (playerManager.getDuration().takeIf { it > 0L }?.div(1000) ?: video.duration.toLong()).coerceAtLeast(0L),
                positionMs = positionMs,
                attempts =
                    CastSources.plan(
                        videoOnlyStreams = videoOnlyStreams,
                        audioStreams = playerManager.getCastAudioStreams(),
                        muxedStreams = muxedStreams,
                        currentPlayerUrl = currentPlayerUrl,
                        maxHeight = maxHeight,
                    ),
                playbackRate = playerManager.playerState.value.playbackSpeed,
            )
        }
    }
