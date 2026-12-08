package com.pokerlanka.mixtube.data.account

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class WatchReportDedupeTest {
    @Test
    fun `a play is reported once, however often its session reopens`() {
        val dedupe = WatchReportDedupe()

        assertThat(dedupe.shouldReport("aaaaaaaaaaa")).isTrue()
        assertThat(dedupe.shouldReport("aaaaaaaaaaa")).isFalse()
        assertThat(dedupe.shouldReport("aaaaaaaaaaa")).isFalse()
    }

    @Test
    fun `another video in between makes the next one a new play`() {
        val dedupe = WatchReportDedupe()

        assertThat(dedupe.shouldReport("aaaaaaaaaaa")).isTrue()
        assertThat(dedupe.shouldReport("bbbbbbbbbbb")).isTrue()
        assertThat(dedupe.shouldReport("aaaaaaaaaaa")).isTrue()
    }

    @Test
    fun `a blank id is never reported`() {
        assertThat(WatchReportDedupe().shouldReport("")).isFalse()
    }
}
