package com.pokerlanka.mixtube.data.stats

import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/** Pure mutations of the video ledger, called under the recorder's lock. No I/O, no Android. */
object VideoStatsLedgerOps {
    /** The local month [nowMs] falls in, as "2026-09", sortable as text. */
    fun monthKey(
        nowMs: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val month = YearMonth.from(Instant.ofEpochMilli(nowMs).atZone(zone))
        return "%04d-%02d".format(month.year, month.monthValue)
    }

    fun recordView(
        ledger: VideoStatsLedger,
        nowMs: Long,
        videoId: String,
        zone: ZoneId = ZoneId.systemDefault(),
    ) {
        if (videoId.isBlank()) return
        val month = ledger.months.getOrPut(monthKey(nowMs, zone)) { HashMap() }
        month[videoId] = (month[videoId] ?: 0) + 1
        capMonths(ledger)
        capVideos(month)
    }

    /** Applies every cap to every month; recording only tidies the month it touched. */
    fun prune(ledger: VideoStatsLedger) {
        capMonths(ledger)
        ledger.months.values.forEach(::capVideos)
    }

    private fun capMonths(ledger: VideoStatsLedger) {
        val excess = ledger.months.size - VideoStatsParams.MONTHS_MAX
        if (excess <= 0) return
        ledger.months.keys
            .sorted()
            .take(excess)
            .forEach { ledger.months.remove(it) }
    }

    private fun capVideos(month: MutableMap<String, Int>) {
        val excess = month.size - VideoStatsParams.VIDEOS_PER_MONTH
        if (excess <= 0) return
        month.entries
            .sortedBy { it.value }
            .take(excess)
            .map { it.key }
            .forEach { month.remove(it) }
    }
}
