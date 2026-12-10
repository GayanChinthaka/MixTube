package com.pokerlanka.mixtube.network

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MixTubeRequestLogTest {
    @Test
    fun `only YouTube API hosts are logged`() {
        assertThat(MixTubeRequestLog.isYouTubeHost("www.youtube.com")).isTrue()
        assertThat(MixTubeRequestLog.isYouTubeHost("music.youtube.com")).isTrue()
        assertThat(MixTubeRequestLog.isYouTubeHost("youtubei.googleapis.com")).isTrue()
        assertThat(MixTubeRequestLog.isYouTubeHost("rr3---sn-abc.googlevideo.com")).isFalse()
        assertThat(MixTubeRequestLog.isYouTubeHost("notyoutube.com")).isFalse()
    }

    @Test
    fun `video id and client name come from the request body`() {
        val line =
            MixTubeRequestLog.describe(
                method = "POST",
                host = "www.youtube.com",
                path = "/youtubei/v1/next",
                clientHeader = "1",
                body = """{"context":{"client":{"clientName":"WEB"}},"videoId":"abcdefghijk"}""",
                videoQuery = null,
            )

        assertThat(line).isEqualTo("POST /youtubei/v1/next WEB www.youtube.com v=abcdefghijk")
    }

    @Test
    fun `continuation requests log a short token prefix`() {
        val line =
            MixTubeRequestLog.describe(
                method = "POST",
                host = "www.youtube.com",
                path = "/youtubei/v1/browse",
                clientHeader = "1",
                body = """{"continuation":"Eg0SC2FiY2RlZmdoaWprGAYyJSIRIgthYmNkZWZnaGlqaw"}""",
                videoQuery = null,
            )

        assertThat(line).isEqualTo("POST /youtubei/v1/browse 1 www.youtube.com c=Eg0SC2FiY2RlZmdo")
    }

    @Test
    fun `a bodiless request falls back to the query video id`() {
        val line =
            MixTubeRequestLog.describe(
                method = "GET",
                host = "www.youtube.com",
                path = "/watch",
                clientHeader = null,
                body = null,
                videoQuery = "abcdefghijk",
            )

        assertThat(line).isEqualTo("GET /watch - www.youtube.com v=abcdefghijk")
    }
}
