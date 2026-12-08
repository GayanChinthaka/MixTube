package com.pokerlanka.mixtube.player.dlna

/** What a renderer reported when the phone last asked: its transport state and where it was, in ms. */
internal data class CastStatus(
    val state: String,
    val positionMs: Long?,
    val durationMs: Long?,
)
