package com.pokerlanka.mixtube.ui

/** The one mini player the shell shows. Never more than one: they are not stacked. */
internal enum class ActiveMiniPlayer { None, Video, VideoBar, Remote }

/**
 * A video playing in the background gets the bar. A video on the device the user drives from here
 * gets the remote bar.
 */
internal fun resolveActiveMiniPlayer(
    hasVideo: Boolean,
    videoVisible: Boolean,
    videoInBackground: Boolean,
    onShortsPlayer: Boolean,
    remoteSession: Boolean = false,
): ActiveMiniPlayer =
    when {
        hasVideo && onShortsPlayer -> ActiveMiniPlayer.None
        hasVideo && videoInBackground -> ActiveMiniPlayer.VideoBar
        hasVideo -> if (videoVisible) ActiveMiniPlayer.Video else ActiveMiniPlayer.None
        remoteSession -> ActiveMiniPlayer.Remote
        else -> ActiveMiniPlayer.None
    }

/**
 * What "Play on" may put in the mini player slot: [session], a video on the device the user drives
 * from here; [offered], another device playing on its own.
 */
internal data class RemoteSlot(
    val session: Boolean,
    val offered: Boolean,
) {
    /**
     * Whether the remote bar shows: for the driven device's video, or to offer the other device where
     * nothing here shows, never over the Shorts player.
     */
    fun shows(
        active: ActiveMiniPlayer,
        hasVideo: Boolean,
        onShortsPlayer: Boolean,
    ): Boolean =
        when (active) {
            ActiveMiniPlayer.Remote -> true
            ActiveMiniPlayer.None -> offered && !hasVideo && !onShortsPlayer
            else -> false
        }
}
