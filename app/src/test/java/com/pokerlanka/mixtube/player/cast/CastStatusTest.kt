package com.pokerlanka.mixtube.player.cast

import com.google.android.gms.cast.MediaStatus
import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** How the Cast receiver's player state shows on the phone, and when it finished the video. */
class CastStatusTest {
    private val sent = CastPlayback(deviceName = "Living room TV", videoId = "abc", buffering = true)

    @Test
    fun `a playing receiver shows as playing, with its duration`() {
        val shown = CastStatus.applied(sent, MediaStatus.PLAYER_STATE_PLAYING, durationMs = 60_000L)

        assertThat(shown).isEqualTo(sent.copy(playing = true, buffering = false, durationMs = 60_000L))
    }

    @Test
    fun `a buffering receiver still counts as playing, so the phone shows pause`() {
        val shown = CastStatus.applied(sent, MediaStatus.PLAYER_STATE_BUFFERING, durationMs = 0L)

        assertThat(shown.playing).isTrue()
        assertThat(shown.buffering).isTrue()
    }

    @Test
    fun `a paused receiver keeps the duration it already reported`() {
        val known = sent.copy(durationMs = 60_000L)

        val shown = CastStatus.applied(known, MediaStatus.PLAYER_STATE_PAUSED, durationMs = -1L)

        assertThat(shown).isEqualTo(known.copy(playing = false, buffering = false))
    }

    @Test
    fun `only an idle receiver that reached the end finished the video`() {
        assertThat(CastStatus.finished(MediaStatus.PLAYER_STATE_IDLE, MediaStatus.IDLE_REASON_FINISHED)).isTrue()
        assertThat(CastStatus.finished(MediaStatus.PLAYER_STATE_IDLE, MediaStatus.IDLE_REASON_ERROR)).isFalse()
        assertThat(CastStatus.finished(MediaStatus.PLAYER_STATE_IDLE, MediaStatus.IDLE_REASON_INTERRUPTED)).isFalse()
        assertThat(CastStatus.finished(MediaStatus.PLAYER_STATE_PAUSED, MediaStatus.IDLE_REASON_NONE)).isFalse()
    }

    @Test
    fun `speeds the Cast framework refuses are brought within its range`() {
        assertThat(CastStatus.supportedRate(0.25f)).isEqualTo(0.5)
        assertThat(CastStatus.supportedRate(1.5f)).isEqualTo(1.5)
        assertThat(CastStatus.supportedRate(3f)).isEqualTo(2.0)
    }
}
