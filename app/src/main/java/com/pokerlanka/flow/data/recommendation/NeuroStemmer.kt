/*
 * Copyright (C) 2025-2026 Flow | A-EDev
 *
 * This file is part of Flow (https://github.com/Flow-Tube/Flow).
 */

package com.pokerlanka.flow.data.recommendation

/**
 * Lightweight stemmer stub: words pass through directly as keys without
 * requiring the heavy Snowball stemmer library.
 */
internal object NeuroStemmer {
    const val MIN_STEM = 3

    internal val LatinStemmers = setOf("en", "es", "pt", "fr", "de", "it")
    internal val OtherLatinLanguages = emptySet<String>()
    internal val OtherCyrillicLanguages = emptySet<String>()


    fun key(
        word: String,
        profile: String,
    ): String = word

}
