package com.pokerlanka.flow.data.backup

import android.net.Uri
import com.pokerlanka.flow.data.local.BackupRepository
import com.pokerlanka.flow.data.stats.RecapBackup
import com.pokerlanka.flow.data.stats.VideoStatsRecorder
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** The master backup: app data, the recommendation engine and the recap ledger in one ZIP. */
@Singleton
class MasterBackup
    @Inject
    constructor(
        private val repository: BackupRepository,
        private val videoStats: VideoStatsRecorder,
    ) {
        suspend fun export(uri: Uri): Result<Unit> = repository.exportMasterBackup(uri, recapBytes())

        suspend fun export(file: File): Result<Unit> = export(Uri.fromFile(file))

        suspend fun exportToFolder(folder: Uri): Result<Unit> = repository.exportMasterToFolder(folder, recapBytes())

        suspend fun import(uri: Uri): Result<Unit> = repository.importMasterBackup(uri, onRecap = ::restoreRecap)

        private suspend fun recapBytes(): ByteArray? = runCatching { RecapBackup(video = videoStats.snapshot()).encode() }.getOrNull()

        private suspend fun restoreRecap(bytes: ByteArray) {
            val backup = RecapBackup.decode(bytes) ?: return
            backup.video?.let { videoStats.restore(it) }
        }
    }
