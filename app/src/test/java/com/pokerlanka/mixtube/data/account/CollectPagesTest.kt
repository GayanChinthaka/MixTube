package com.pokerlanka.mixtube.data.account

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test

class CollectPagesTest {
    @Test
    fun `pages are followed to the last one`() =
        runTest {
            val pages = mapOf(null to (listOf(1, 2) to "b"), "b" to (listOf(3) to "c"), "c" to (listOf(4) to null))
            val asked = mutableListOf<String?>()

            val items = collectPages(maxPages = 10) { token -> pages.getValue(token).also { asked += token } }

            assertThat(items).containsExactly(1, 2, 3, 4).inOrder()
            assertThat(asked).containsExactly(null, "b", "c").inOrder()
        }

    @Test
    fun `a repeated token or the page limit stops the walk`() =
        runTest {
            var requests = 0
            val looped = collectPages(maxPages = 10) { _ -> listOf(++requests) to "same" }
            assertThat(looped).containsExactly(1, 2).inOrder()

            requests = 0
            val capped = collectPages(maxPages = 3) { _ -> listOf(++requests) to "t$requests" }
            assertThat(capped).containsExactly(1, 2, 3).inOrder()
        }
}
