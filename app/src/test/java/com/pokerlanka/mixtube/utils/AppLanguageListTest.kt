package com.pokerlanka.mixtube.utils

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class AppLanguageListTest {
    private val tags = AppLanguageManager.getSupportedLanguages(Locale.ENGLISH).map { it.tag }

    @Test
    fun `the picker lists English, the only shipped language`() {
        assertEquals(listOf("en"), tags)
    }

    @Test
    fun `every listed tag is a well-formed language tag`() {
        tags.forEach { tag -> assertEquals(tag, Locale.forLanguageTag(tag).toLanguageTag()) }
    }
}
