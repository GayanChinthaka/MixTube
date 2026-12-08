package com.pokerlanka.mixtube.innertube.pages.account

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SubscribedChannelsPageTest {
    @Test
    fun `the first page lists its channels and the next page's token`() {
        val page = AccountFixture(AccountFixture.CHANNELS_FIRST_PAGE).toSubscribedChannelsPage()

        assertThat(page.channels.map { it.id })
            .containsExactly(
                "UCAuk798iHprjTtwlClkFxMA",
                "UCgXoUyuT6DHFx9u4firWq2g",
                "UCex2m_wzH-Kl1eXLRw652pA",
                "UCU4mBsWm8ZIi5kN81_Ru2PA",
            ).inOrder()
        assertThat(page.channels.first().name).isEqualTo("Sam Sulek")
        assertThat(page.channels.all { it.thumbnailUrl.startsWith("https://") }).isTrue()
        assertThat(page.continuation).isEqualTo("CHANNELS_PAGE_2")
    }

    @Test
    fun `a continuation lists each channel once and has no further token`() {
        val page = AccountFixture(AccountFixture.CHANNELS_CONTINUATION).toSubscribedChannelsPage()

        assertThat(page.channels.map { it.id }).containsNoDuplicates()
        assertThat(page.channels).hasSize(3)
        assertThat(page.continuation).isNull()
    }
}
