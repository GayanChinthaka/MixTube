package com.pokerlanka.mixtube.data.stats

import kotlinx.serialization.Serializable

/** The music half of a recap, which the aggregates still take; nothing records it any more, so it is always empty. */
internal object MusicRecapStats {
    @Serializable
    data class SerializableMonth(
        val plays: Int = 0,
        val sessions: Int = 0,
        val listenedMs: Long = 0L,
        val artistPlays: Map<String, Int> = emptyMap(),
        val artistNames: Map<String, String> = emptyMap(),
        val trackPlays: Map<String, Int> = emptyMap(),
        val trackTitles: Map<String, String> = emptyMap(),
        val genrePlays: Map<String, Int> = emptyMap(),
        val discoveredArtists: List<String> = emptyList(),
        val dayPlays: Map<Int, Int> = emptyMap(),
        val hourPlays: Map<Int, Int> = emptyMap(),
        val dayMs: Map<Int, Long> = emptyMap(),
        val trackSkips: Map<String, Int> = emptyMap(),
        val artistSkips: Map<String, Int> = emptyMap(),
        val dislikedArtists: Map<String, Long> = emptyMap(),
        val blockedArtists: Map<String, Long> = emptyMap(),
        val trackArt: Map<String, String> = emptyMap(),
        val artistArt: Map<String, String> = emptyMap(),
    )

    @Serializable
    data class SerializableStats(
        val schemaVersion: Int = SCHEMA_VERSION,
        val months: Map<String, SerializableMonth> = emptyMap(),
    )

    private const val SCHEMA_VERSION = 1
}
