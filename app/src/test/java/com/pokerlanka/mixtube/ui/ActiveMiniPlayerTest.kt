package com.pokerlanka.mixtube.ui

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ActiveMiniPlayerTest {
    private fun resolve(
        hasVideo: Boolean = false,
        videoVisible: Boolean = false,
        videoInBackground: Boolean = false,
        onShortsPlayer: Boolean = false,
        remoteSession: Boolean = false,
    ) = resolveActiveMiniPlayer(hasVideo, videoVisible, videoInBackground, onShortsPlayer, remoteSession)

    @Test
    fun `a video on the controlled device shows the remote bar`() {
        assertThat(resolve(remoteSession = true)).isEqualTo(ActiveMiniPlayer.Remote)
        assertThat(resolve(remoteSession = true, hasVideo = true, videoVisible = true)).isEqualTo(ActiveMiniPlayer.Video)
    }

    @Test
    fun `nothing playing shows nothing`() {
        assertThat(resolve()).isEqualTo(ActiveMiniPlayer.None)
    }

    @Test
    fun `a visible video shows the video player`() {
        assertThat(resolve(hasVideo = true, videoVisible = true)).isEqualTo(ActiveMiniPlayer.Video)
    }

    @Test
    fun `a video in the background shows the bar`() {
        assertThat(resolve(hasVideo = true, videoInBackground = true)).isEqualTo(ActiveMiniPlayer.VideoBar)
    }

    @Test
    fun `a video collapsed to the audio bar shows the bar, not the hidden video player`() {
        assertThat(resolve(hasVideo = true, videoVisible = false, videoInBackground = true)).isEqualTo(ActiveMiniPlayer.VideoBar)
        assertThat(resolve(hasVideo = true, videoVisible = true, videoInBackground = true)).isEqualTo(ActiveMiniPlayer.VideoBar)
    }

    @Test
    fun `the Shorts player hides the video bar`() {
        assertThat(resolve(hasVideo = true, videoInBackground = true, onShortsPlayer = true)).isEqualTo(ActiveMiniPlayer.None)
    }

    private fun shows(
        active: ActiveMiniPlayer,
        session: Boolean = false,
        offered: Boolean = true,
        hasVideo: Boolean = false,
        onShortsPlayer: Boolean = false,
    ) = RemoteSlot(session, offered).shows(active, hasVideo, onShortsPlayer)

    @Test
    fun `another device playing is offered only where nothing here shows`() {
        assertThat(shows(ActiveMiniPlayer.None)).isTrue()
        assertThat(shows(ActiveMiniPlayer.None, hasVideo = true)).isFalse()
        assertThat(shows(ActiveMiniPlayer.None, onShortsPlayer = true)).isFalse()
        assertThat(shows(ActiveMiniPlayer.VideoBar, hasVideo = true)).isFalse()
        assertThat(shows(ActiveMiniPlayer.None, offered = false)).isFalse()
    }

    @Test
    fun `the driven device's video always shows the remote bar`() {
        assertThat(shows(ActiveMiniPlayer.Remote, session = true, offered = false)).isTrue()
    }
}
