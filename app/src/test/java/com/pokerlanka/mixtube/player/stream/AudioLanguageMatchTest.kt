package com.pokerlanka.mixtube.player.stream

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioLanguageMatchTest {
    @Test
    fun `a tag matches its own language and its regional forms`() {
        assertTrue(AudioStreamSelector.languageMatches("en", "en"))
        assertTrue(AudioStreamSelector.languageMatches("en-US", "en"))
        assertTrue(AudioStreamSelector.languageMatches("pt-BR", "pt-br"))
    }

    @Test
    fun `a tag never matches a different language that shares letters`() {
        assertFalse(AudioStreamSelector.languageMatches("fr-FR", "en"))
        assertFalse(AudioStreamSelector.languageMatches("zh", "hi"))
        assertFalse(AudioStreamSelector.languageMatches("pt", "pt-BR"))
        assertFalse(AudioStreamSelector.languageMatches(null, "en"))
        assertFalse(AudioStreamSelector.languageMatches("en", ""))
    }
}
