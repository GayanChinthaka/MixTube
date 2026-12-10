package com.pokerlanka.mixtube.ui.screens.settings.account

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AdvancedLoginTokensTest {
    private val cookie = "HSID=a; SAPISID=b; SID=c"

    @Test
    fun `formatted tokens parse back unchanged`() {
        val tokens = AdvancedLoginTokens(cookie = cookie, visitorData = "visitor", dataSyncId = "sync||")
        assertEquals(tokens, AdvancedLoginTokens.parse(tokens.format()))
    }

    @Test
    fun `reads the form Mixora exports and ignores its account lines`() {
        val text =
            """
            ***INNERTUBE COOKIE*** =$cookie
            ***VISITOR DATA*** =visitor
            ***DATASYNC ID*** =
            ***PO TOKEN*** =
            ***ACCOUNT NAME*** =Someone
            ***ACCOUNT EMAIL*** =someone@example.com
            ***ACCOUNT CHANNEL HANDLE*** =@someone
            """.trimIndent()
        assertEquals(AdvancedLoginTokens(cookie, "visitor", null), AdvancedLoginTokens.parse(text))
    }

    @Test
    fun `a bare cookie pasted on its own signs in without tokens`() {
        assertEquals(AdvancedLoginTokens(cookie, null, null), AdvancedLoginTokens.parse("  $cookie\n"))
    }

    @Test
    fun `a cookie without a session is refused`() {
        assertNull(AdvancedLoginTokens.parse("***INNERTUBE COOKIE*** =HSID=a; SID=c"))
        assertNull(AdvancedLoginTokens.parse(AdvancedLoginTokens.Empty.format()))
        assertNull(AdvancedLoginTokens.parse(""))
    }
}
