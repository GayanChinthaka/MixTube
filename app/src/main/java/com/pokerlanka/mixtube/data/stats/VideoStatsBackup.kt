package com.pokerlanka.mixtube.data.stats

import kotlinx.serialization.Serializable

/**
 * The video ledger as one master-backup entry. A restore replaces what the device holds rather
 * than adding to it: restoring a device's own backup must not double every count.
 */
@Serializable
internal data class VideoStatsBackup(
    val version: Int = VERSION,
    val video: VideoStatsSnapshot? = null,
) {
    fun encode(): ByteArray = LedgerJson.encodeToString(serializer(), this).encodeToByteArray()

    companion object {
        const val VERSION = 1

        fun decode(bytes: ByteArray): VideoStatsBackup? =
            runCatching { LedgerJson.decodeFromString(serializer(), bytes.decodeToString()) }.getOrNull()
    }
}
