package com.pokerlanka.mixtube.player

/**
 * Where the video player's play, pause and seek go while its video plays on a Cast device: the
 * phone's own player stays paused and only follows the queue, so the video is never fetched twice.
 */
interface CastTransport {
    /** Whether the device plays, so a toggle pauses it rather than the already paused phone. */
    val playing: Boolean

    /** Where the device is in the video. */
    val positionMs: Long

    fun play()

    fun pause()

    fun seekTo(positionMs: Long)

    fun setSpeed(speed: Float)

    /** The quality picked here, which the device plays too: the tallest it gets, or 0 for the best it can. */
    fun setMaxHeight(height: Int)
}
