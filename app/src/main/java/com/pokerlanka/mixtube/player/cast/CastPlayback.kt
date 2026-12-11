package com.pokerlanka.mixtube.player.cast

import androidx.compose.runtime.Immutable
import com.google.android.gms.cast.MediaStatus

/** What plays on the Cast device while a session is open, as the phone's player shows it. */
@Immutable
data class CastPlayback(
    val deviceName: String,
    /** The video sent to the device, or null before one is. */
    val videoId: String? = null,
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val durationMs: Long = 0L,
)

/** How the receiver's player state changes [CastPlayback], and when it means the video finished. */
internal object CastStatus {
    private const val MIN_RATE = 0.5
    private const val MAX_RATE = 2.0

    fun applied(
        playback: CastPlayback,
        playerState: Int,
        durationMs: Long,
    ): CastPlayback =
        playback.copy(
            playing = playerState == MediaStatus.PLAYER_STATE_PLAYING || playerState == MediaStatus.PLAYER_STATE_BUFFERING,
            buffering = playerState == MediaStatus.PLAYER_STATE_BUFFERING || playerState == MediaStatus.PLAYER_STATE_LOADING,
            durationMs = durationMs.takeIf { it > 0L } ?: playback.durationMs,
        )

    /** [speed] within the rates the Cast media framework accepts. */
    fun supportedRate(speed: Float): Double = speed.toDouble().coerceIn(MIN_RATE, MAX_RATE)

    fun finished(
        playerState: Int,
        idleReason: Int,
    ): Boolean = playerState == MediaStatus.PLAYER_STATE_IDLE && idleReason == MediaStatus.IDLE_REASON_FINISHED
}
