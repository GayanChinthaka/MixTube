package com.pokerlanka.mixtube.ui.screens.settings.account

import androidx.compose.runtime.Immutable
import com.pokerlanka.mixtube.innertube.InnerTubeAccount

private const val COOKIE_LABEL = "***INNERTUBE COOKIE*** ="
private const val VISITOR_DATA_LABEL = "***VISITOR DATA*** ="
private const val DATA_SYNC_ID_LABEL = "***DATASYNC ID*** ="

/**
 * The tokens an advanced login signs in with, in the labelled text form Mixora's Advanced Login
 * edits, so tokens copied from one app paste into the other. Lines for a PO token or the account's
 * name, email and handle are accepted and ignored: YouTube is asked who the account is instead.
 */
@Immutable
internal data class AdvancedLoginTokens(
    val cookie: String,
    val visitorData: String?,
    val dataSyncId: String?,
) {
    fun format(): String =
        listOf(
            COOKIE_LABEL + cookie,
            VISITOR_DATA_LABEL + visitorData.orEmpty(),
            DATA_SYNC_ID_LABEL + dataSyncId.orEmpty(),
        ).joinToString("\n")

    override fun toString(): String = "AdvancedLoginTokens(cookie=<redacted>)"

    companion object {
        val Empty = AdvancedLoginTokens(cookie = "", visitorData = null, dataSyncId = null)

        /**
         * Reads the labelled form, or a bare cookie pasted on its own. Null when there is no
         * session cookie to sign in with.
         */
        fun parse(text: String): AdvancedLoginTokens? {
            val lines = text.lines().map(String::trim)
            val labelled = lines.any { it.startsWith(COOKIE_LABEL) }
            val cookie =
                if (labelled) {
                    lines.valueOf(COOKIE_LABEL)
                } else {
                    text.trim().takeIf { '\n' !in it }
                }
            if (cookie.isNullOrBlank() || !InnerTubeAccount(cookie = cookie, visitorData = null, dataSyncId = null).isSignedIn) return null
            return AdvancedLoginTokens(
                cookie = cookie,
                visitorData = lines.valueOf(VISITOR_DATA_LABEL),
                dataSyncId = lines.valueOf(DATA_SYNC_ID_LABEL),
            )
        }

        private fun List<String>.valueOf(label: String): String? =
            firstOrNull { it.startsWith(label) }
                ?.removePrefix(label)
                ?.trim()
                ?.takeIf(String::isNotEmpty)
    }
}
