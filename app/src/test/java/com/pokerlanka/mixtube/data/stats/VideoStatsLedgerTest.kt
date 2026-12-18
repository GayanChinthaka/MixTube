package com.pokerlanka.mixtube.data.stats

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class VideoStatsLedgerTest {
    private val zone: ZoneId = ZoneOffset.UTC
    private val now = at(2026, 9, 14, 21)

    private fun at(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
    ): Long = LocalDateTime.of(year, month, day, hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun VideoStatsLedger.record(
        videoId: String,
        time: Long = now,
    ) = VideoStatsLedgerOps.recordView(this, time, videoId, zone)

    @Test
    fun `a view lands in its local month`() {
        val ledger = VideoStatsLedger()
        ledger.record("v1")

        assertThat(VideoStatsLedgerOps.monthKey(now, zone)).isEqualTo("2026-09")
        assertThat(ledger.months.getValue("2026-09")).containsExactly("v1", 1)
    }

    @Test
    fun `a rewatch counts as a second view of the same video`() {
        val ledger = VideoStatsLedger()
        ledger.record("v1")
        ledger.record("v1")

        assertThat(ledger.months.getValue("2026-09")["v1"]).isEqualTo(2)
    }

    @Test
    fun `a blank video id is ignored`() {
        val ledger = VideoStatsLedger()
        ledger.record("")

        assertThat(ledger.months).isEmpty()
    }

    @Test
    fun `the oldest months fall away past the cap`() {
        val ledger = VideoStatsLedger()
        (0 until VideoStatsParams.MONTHS_MAX + 2).forEach { offset ->
            ledger.record("v1", at(2020 + (offset / 12), (offset % 12) + 1, 1, 12))
        }

        assertThat(ledger.months).hasSize(VideoStatsParams.MONTHS_MAX)
        assertThat(ledger.months.keys).doesNotContain("2020-01")
        assertThat(ledger.months.keys).doesNotContain("2020-02")
    }

    @Test
    fun `the least watched videos fall away past the monthly cap`() {
        val ledger = VideoStatsLedger()
        ledger.record("kept")
        ledger.record("kept")
        (0 until VideoStatsParams.VIDEOS_PER_MONTH).forEach { ledger.record("v$it") }

        val month = ledger.months.getValue("2026-09")
        assertThat(month).hasSize(VideoStatsParams.VIDEOS_PER_MONTH)
        assertThat(month["kept"]).isEqualTo(2)
    }

    @Test
    fun `pruning a restored ledger applies every cap`() {
        val snapshot =
            VideoStatsSnapshot(
                months =
                    mapOf(
                        "2026-09" to
                            VideoMonthRecord(
                                videoViews = (0..VideoStatsParams.VIDEOS_PER_MONTH).associate { "v$it" to it + 1 },
                            ),
                    ),
            )
        val ledger = snapshot.toLedger()
        VideoStatsLedgerOps.prune(ledger)

        assertThat(ledger.months.getValue("2026-09")).hasSize(VideoStatsParams.VIDEOS_PER_MONTH)
        assertThat(ledger.months.getValue("2026-09")).doesNotContainKey("v0")
    }
}
