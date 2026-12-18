package com.pokerlanka.mixtube.data.stats

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class VideoStatsBackupTest {
    private val now = 1_790_000_000_000L

    @Test
    fun `the ledger round trips through one backup entry`() {
        val video = VideoStatsLedger()
        VideoStatsLedgerOps.recordView(video, now, "v1")
        val backup = VideoStatsBackup(video = video.toSnapshot())
        val restored = VideoStatsBackup.decode(backup.encode())

        assertThat(restored).isEqualTo(backup)
    }

    @Test
    fun `an older backup keeps its view counts and drops the rest`() {
        val older =
            """
            {"version":1,"video":{"months":{"2026-09":{"views":3,"watchedMs":9000,"videoViews":{"v1":2,"v2":1},
            "channelViews":{"UCa":3},"queries":{"cats":1}}},"seedChannels":["UCa"]}}
            """.trimIndent()

        val restored = VideoStatsBackup.decode(older.encodeToByteArray())

        assertThat(
            restored
                ?.video
                ?.months
                ?.get("2026-09")
                ?.videoViews,
        ).containsExactly("v1", 2, "v2", 1)
    }

    @Test
    fun `an unreadable entry restores nothing`() {
        assertThat(VideoStatsBackup.decode("not json".encodeToByteArray())).isNull()
    }
}
