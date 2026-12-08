package com.pokerlanka.mixtube.ui.screens.home

import com.google.common.truth.Truth.assertThat
import com.pokerlanka.mixtube.data.model.Video
import com.pokerlanka.mixtube.innertube.pages.account.WebHomeFeedPage
import org.junit.Test

class HomeAccountCardsTest {
    private fun video(
        id: String,
        channelId: String = "UC$id",
        isShort: Boolean = false,
    ) = Video(
        id = id,
        title = id,
        channelName = channelId,
        channelId = channelId,
        thumbnailUrl = "",
        duration = 0,
        viewCount = 0L,
        uploadDate = "",
        isShort = isShort,
    )

    private val page =
        WebHomeFeedPage(
            videos = listOf(video("a"), video("b", channelId = "UChidden"), video("c")),
            shorts = listOf(video("s1", isShort = true), video("s2", isShort = true)),
            continuation = "next",
        )

    @Test
    fun `watched videos and hidden channels stay off Home`() {
        val cards =
            page.toHomeCards(
                watchedVideoIds = setOf("c"),
                watchedShortIds = setOf("s2"),
                hides = { it.channelId == "UChidden" },
                shortsShelfEnabled = true,
            )

        assertThat(cards.videos.map { it.id }).containsExactly("a")
        assertThat(cards.shorts.map { it.id }).containsExactly("s1")
    }

    @Test
    fun `no shorts reach Home while the shelf is off`() {
        val cards = page.toHomeCards(emptySet(), emptySet(), hides = { false }, shortsShelfEnabled = false)

        assertThat(cards.videos).hasSize(3)
        assertThat(cards.shorts).isEmpty()
    }
}
