package com.pokerlanka.mixtube.sync2.live

import android.content.Context
import android.media.AudioManager
import androidx.annotation.MainThread
import com.pokerlanka.mixtube.data.model.Video
import com.pokerlanka.mixtube.di.ApplicationScope
import com.pokerlanka.mixtube.player.EnhancedPlayerManager
import com.pokerlanka.mixtube.player.GlobalPlayerState
import com.pokerlanka.mixtube.player.PlaybackTarget
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/** A handed-off video that hasn't loaded by then didn't start. */
private const val START_MS = 20_000L

/**
 * What a handoff or a remote control does to this device's player (spec/live.md, Playing on another
 * device), on the main thread where they live. A video opens through the app shell, as a tapped link would.
 */
@Singleton
class LocalPlayback
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val choice: RemoteChoice,
        private val details: TrackDetails,
        @ApplicationScope private val scope: CoroutineScope,
    ) {
        private val video = EnhancedPlayerManager.getInstance()
        private val videos = MutableSharedFlow<String>(extraBufferCapacity = 1)
        private var filling: Job? = null

        /** Videos a handoff asks the app to open. */
        val openVideo: SharedFlow<String> = videos.asSharedFlow()

        /**
         * Starts [play]'s session here; returns why it couldn't, or null once it started. [known] is the
         * sender's latest `now`, whose title and channel name the video it hands over. Music is not played
         * here. Playback
         * is here again, so this device stops driving another one.
         */
        suspend fun start(
            play: LiveMessage.Play,
            known: LiveMessage.Now? = null,
        ): String? {
            choice.clear()
            val about = known?.takeIf { it.video == play.video }
            if (play.music) return "unavailable"
            return startVideo(play, about)
        }

        private suspend fun startVideo(
            play: LiveMessage.Play,
            about: LiveMessage.Now?,
        ): String? {
            if (!videos.tryEmit(play.video)) return "busy"
            withTimeoutOrNull(START_MS) {
                GlobalPlayerState.playerState.first { it.currentVideoId == play.video && it.isPrepared }
            } ?: run {
                // The sender goes on playing once told this failed, so a start that comes later would play twice.
                release()
                return "unavailable"
            }
            withContext(Dispatchers.Main) {
                // The sender's queue goes around the video already playing, which goes on where it is.
                if (play.queue.size > 1) video.setQueue(play.queue.map { videoOf(it, about) }, play.index, startPlayback = false)
                video.seekTo(play.pos)
                if (play.state != LiveMessage.PLAYING) video.pause()
            }
            fillVideos()
            return null
        }

        /**
         * Lets go once another device has taken over: the video closes as if the user closed it, so the remote
         * mini player takes its place and the player's startup recovery never loads it again here.
         */
        suspend fun release() =
            withContext(Dispatchers.Main) {
                video.stop()
                GlobalPlayerState.hideMiniPlayer()
                GlobalPlayerState.requestDismiss()
            }

        /** Applies [cmd] to the player; returns why it couldn't, or null. */
        suspend fun command(cmd: LiveMessage.Cmd): String? = withContext(Dispatchers.Main) { PlaybackTarget.here { apply(cmd) } }

        @MainThread
        private fun apply(cmd: LiveMessage.Cmd): String? {
            when (cmd.cmd) {
                "play" -> video.play()
                "pause" -> video.pause()
                "seek" -> video.seekTo(cmd.pos ?: return "invalid")
                "next" -> video.playNext()
                "previous" -> video.playPrevious()
                "volume" -> setVolume(cmd.vol ?: return "invalid")
                "queue" -> return queue(cmd.queue ?: return "invalid")
                else -> return "invalid"
            }
            return null
        }

        /** Replaces the queue around what plays, without restarting it; a video not in the new queue gives way to its start. */
        @MainThread
        private fun queue(ids: List<String>): String? {
            val index = ids.indexOf(GlobalPlayerState.currentVideo.value?.id)
            video.setQueue(ids.map { videoOf(it, null) }, index.coerceAtLeast(0), startPlayback = index < 0)
            fillVideos()
            return null
        }

        /**
         * Names each video of a handed-over queue as it comes up to play, with the one after it, from
         * the video details lookup.
         */
        private fun fillVideos() {
            filling?.cancel()
            filling =
                scope.launch {
                    video.currentQueueIndexState.collect { index ->
                        val queue = video.queueVideos.value
                        val unnamed = (index..index + 1).filter { queue.getOrNull(it)?.title?.isEmpty() == true }
                        if (unnamed.isEmpty()) return@collect
                        val named = unnamed.mapNotNull { i -> details.video(queue[i].id)?.let { i to it } }.toMap()
                        withContext(Dispatchers.Main) {
                            // Only the same queue, still at the same video, takes the names.
                            if (video.queueVideos.value == queue && video.currentQueueIndexState.value == index) {
                                video.setQueue(queue.mapIndexed { i, v -> named[i] ?: v }, index, startPlayback = false)
                            }
                        }
                    }
                }
        }

        private fun setVolume(percent: Int) {
            val audio = context.getSystemService(AudioManager::class.java) ?: return
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, percent.coerceIn(0, 100) * max / 100, 0)
        }
    }

private fun thumbnail(id: String) = "https://i.ytimg.com/vi/$id/hqdefault.jpg"

/** A video known by its id, and by [about]'s title and channel when it is the one [about] plays. */
private fun videoOf(
    id: String,
    about: LiveMessage.Now?,
): Video {
    val known = about?.takeIf { it.video == id }
    return Video(id, known?.title.orEmpty(), known?.by.orEmpty(), "", thumbnail(id), 0, 0, uploadDate = "")
}
