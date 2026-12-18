package com.pokerlanka.mixtube.data.stats

import kotlinx.serialization.Serializable

class VideoStatsLedger {
    /** Month key ("2026-09") to video id to the views that counted that month. */
    val months: MutableMap<String, MutableMap<String, Int>> = HashMap()
}

object VideoStatsParams {
    const val MONTHS_MAX = 36
    const val VIDEOS_PER_MONTH = 300
}

@Serializable
data class VideoMonthRecord(
    val videoViews: Map<String, Int> = emptyMap(),
)

/** An immutable copy of the whole video ledger, for Watch again and for backup. */
@Serializable
data class VideoStatsSnapshot(
    val months: Map<String, VideoMonthRecord> = emptyMap(),
)

fun VideoStatsLedger.toSnapshot(): VideoStatsSnapshot = VideoStatsSnapshot(months = months.mapValues { VideoMonthRecord(it.value.toMap()) })

fun VideoStatsSnapshot.toLedger(): VideoStatsLedger =
    VideoStatsLedger().also { ledger ->
        months.forEach { (key, record) -> ledger.months[key] = HashMap(record.videoViews) }
    }
