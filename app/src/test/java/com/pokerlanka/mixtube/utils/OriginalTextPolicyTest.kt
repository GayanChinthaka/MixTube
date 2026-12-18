package com.pokerlanka.mixtube.utils

import com.google.common.truth.Truth.assertThat
import com.pokerlanka.mixtube.data.model.Video
import org.junit.Test

class OriginalTextPolicyTest {
    private val original = video(title = "XIAOMI 17T - ПРОСТОЙ, ПРИЯТНЫЙ ФЛАГМАН!", description = "Обзор смартфона")
    private val translated =
        original.copy(
            title = "XIAOMI 17T - A SIMPLE, PLEASANT FLAGSHIP!",
            description = "Smartphone review",
            viewCount = 9,
        )

    @Test
    fun `the player's original title wins over a list's translation`() {
        assertThat(OriginalTextPolicy.streamTitle(original.title, translated.title)).isEqualTo(original.title)
    }

    @Test
    fun `a blank title falls back to the other`() {
        assertThat(OriginalTextPolicy.streamTitle(" ", translated.title)).isEqualTo(translated.title)
        assertThat(OriginalTextPolicy.streamTitle(original.title, "")).isEqualTo(original.title)
        assertThat(OriginalTextPolicy.streamTitle(null, null)).isNull()
    }

    @Test
    fun `the player's description replaces the known one unless it is blank`() {
        assertThat(OriginalTextPolicy.streamDescription("Обзор", "")).isEqualTo("Обзор")
        assertThat(OriginalTextPolicy.streamDescription("  ", "known")).isEqualTo("known")
    }

    @Test
    fun `the watch page adds its counts but keeps the original text (#1230)`() {
        val kept = OriginalTextPolicy.keepOriginalText(translated, original)

        assertThat(kept.title).isEqualTo(original.title)
        assertThat(kept.description).isEqualTo(original.description)
        assertThat(kept.viewCount).isEqualTo(9)
    }

    private fun video(
        title: String,
        description: String,
    ) = Video(
        id = "2BAEyzqxAME",
        title = title,
        channelName = "DimaViper",
        channelId = "UCs2DTZsK_6t6JD-m3yTapxg",
        thumbnailUrl = "",
        duration = 0,
        viewCount = 0,
        uploadDate = "",
        description = description,
    )
}
