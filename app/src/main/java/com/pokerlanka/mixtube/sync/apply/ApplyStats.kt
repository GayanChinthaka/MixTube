package com.pokerlanka.mixtube.sync.apply

/** What merging one received collection did to the local data. */
data class ApplyStats(
    val added: Int = 0,
    val updated: Int = 0,
    val skipped: Int = 0,
    val tombstoned: Int = 0,
)
