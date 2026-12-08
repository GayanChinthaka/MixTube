package com.pokerlanka.mixtube.innertube.pages.account

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.Json
import org.junit.Test
import kotlin.random.Random

class PlaybackTrackingPingTest {
    @Test
    fun `the playback url is read from the tracking block`() {
        val response =
            Json.parseToJsonElement(
                """{"playbackTracking":{"videostatsPlaybackUrl":{"baseUrl":"https://s.youtube.com/api/stats/playback?cl=1&docid=abc"}}}""",
            )

        assertThat(response.videostatsPlaybackUrl()).isEqualTo("https://s.youtube.com/api/stats/playback?cl=1&docid=abc")
        assertThat(Json.parseToJsonElement("""{"playabilityStatus":{"status":"OK"}}""").videostatsPlaybackUrl()).isNull()
    }

    @Test
    fun `the ping adds the web player's parameters`() {
        val url = playbackPingUrl("https://s.youtube.com/api/stats/playback?docid=abc", cpn = "AAAAAAAAAAAAAAAA", clientVersion = "2.2026")

        assertThat(url).isEqualTo("https://s.youtube.com/api/stats/playback?docid=abc&ver=2&cpn=AAAAAAAAAAAAAAAA&c=WEB&cver=2.2026")
    }

    @Test
    fun `a playback nonce is sixteen url-safe characters`() {
        val cpn = newClientPlaybackNonce(Random(7))

        assertThat(cpn).hasLength(16)
        assertThat(cpn).matches("[A-Za-z0-9_-]{16}")
    }
}
