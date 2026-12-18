package com.pokerlanka.mixtube.data.backup

import android.net.Uri
import com.pokerlanka.mixtube.data.local.BackupRepository
import com.pokerlanka.mixtube.data.stats.VideoStatsBackup
import com.pokerlanka.mixtube.data.stats.VideoStatsRecorder
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** The master backup: app data, the recommendation engine and the video stats in one ZIP. */
@Singleton
class MasterBackup
    @Inject
    constructor(
        private val repository: BackupRepository,
        private val videoStats: VideoStatsRecorder,
    ) {
        suspend fun export(uri: Uri): Result<Unit> = repository.exportMasterBackup(uri, videoStatsBytes())

        suspend fun export(file: File): Result<Unit> = export(Uri.fromFile(file))

        suspend fun import(uri: Uri): Result<Unit> = repository.importMasterBackup(uri, onVideoStats = ::restoreVideoStats)

        private suspend fun videoStatsBytes(): ByteArray? =
            runCatching { VideoStatsBackup(video = videoStats.snapshot()).encode() }.getOrNull()

        private suspend fun restoreVideoStats(bytes: ByteArray) {
            val backup = VideoStatsBackup.decode(bytes) ?: return
            backup.video?.let { videoStats.restore(it) }
        }
    }
