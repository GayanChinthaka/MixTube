package com.pokerlanka.mixtube.innertube.pages.account

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class WebHomeFeedPageTest {
    @Test
    fun `the first page reads the grid in order, once each, and its continuation`() {
        val page = AccountFixture(AccountFixture.HOME_FIRST_PAGE).toWebHomeFeedPage()

        assertThat(page.videos.map { it.id })
            .containsExactly("3PGKMwgjla0", "pvSdeU13hKc", "i_nj_vkD03g", "VfQdPRyqQW4")
            .inOrder()
        assertThat(page.videos.none { it.isShort }).isTrue()
        assertThat(page.continuation).isEqualTo("HOME_PAGE_2")
    }

    @Test
    fun `reels in a shelf go to shorts, not the grid`() {
        val page = AccountFixture(AccountFixture.HOME_FIRST_PAGE).toWebHomeFeedPage()

        assertThat(page.shorts).hasSize(3)
        assertThat(page.shorts.all { it.isShort }).isTrue()
        assertThat(page.shorts.map { it.id }).containsNoneIn(page.videos.map { it.id })
    }

    @Test
    fun `a continuation reads the appended items and ends without a token`() {
        val page = AccountFixture(AccountFixture.HOME_CONTINUATION).toWebHomeFeedPage()

        assertThat(page.videos.map { it.id }).containsExactly("pvSdeU13hKc", "mLeBcqYINw8").inOrder()
        assertThat(page.shorts).hasSize(2)
        assertThat(page.continuation).isNull()
    }

    @Test
    fun `a signed-out feed holding only a nudge is empty`() {
        val page = AccountFixture(AccountFixture.HOME_SIGNED_OUT).toWebHomeFeedPage()

        assertThat(page.videos).isEmpty()
        assertThat(page.shorts).isEmpty()
        assertThat(page.continuation).isNull()
    }
}
