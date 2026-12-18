package com.pokerlanka.mixtube.innertube

import com.pokerlanka.mixtube.innertube.utils.parseCookieString
import com.pokerlanka.mixtube.innertube.utils.sha1

private const val DATA_SYNC_ID_SEPARATOR = "||"

/**
 * A signed-in youtube.com session, as the browser holds it: the cookie jar, the visitor id the
 * signed-in page was served with, and its `DATASYNC_ID`.
 *
 * Only requests that ask for it carry it. Playback stays anonymous unless the anonymous player was
 * refused a video the account may watch.
 */
class InnerTubeAccount(
    val cookie: String,
    val visitorData: String?,
    val dataSyncId: String?,
) {
    internal val cookies: Map<String, String> = parseCookieString(cookie)

    /** An anonymous visit sets cookies too; only SAPISID proves a sign-in. */
    val isSignedIn: Boolean
        get() = !cookies["SAPISID"].isNullOrBlank()

    /** The brand account requests act for, or null for the Google account itself. */
    val onBehalfOfUser: String?
        get() = delegatedSessionId(dataSyncId)

    // The cookie is a credential: never let a log line or crash report print it.
    override fun toString(): String = "InnerTubeAccount(signedIn=$isSignedIn)"
}

/**
 * `DATASYNC_ID` is `delegated||user` while a brand account is selected and `user||` for the Google
 * account itself; only the delegated id belongs in `context.user.onBehalfOfUser`.
 */
internal fun delegatedSessionId(dataSyncId: String?): String? {
    if (dataSyncId.isNullOrBlank() || DATA_SYNC_ID_SEPARATOR !in dataSyncId) return null
    val delegated = dataSyncId.substringBefore(DATA_SYNC_ID_SEPARATOR)
    val user = dataSyncId.substringAfter(DATA_SYNC_ID_SEPARATOR)
    return delegated.takeIf { it.isNotBlank() && user.isNotBlank() }
}

/**
 * The headers a signed-in browser sends to [origin]'s InnerTube API: the cookie, the SAPISID hash
 * for each API session cookie present, and the account index. Empty when [account] is not signed in.
 */
internal fun accountHeaders(
    account: InnerTubeAccount,
    origin: String,
    nowSeconds: Long = System.currentTimeMillis() / 1000,
): List<Pair<String, String>> {
    val authorization = sapisidAuthorization(account.cookies, origin, nowSeconds) ?: return emptyList()
    return listOf(
        "Cookie" to account.cookie,
        "Authorization" to authorization,
        "X-Goog-AuthUser" to "0",
    )
}

/**
 * `SAPISIDHASH <ts>_<sha1("<ts> <SAPISID> <origin>")>`, followed by the 1P and 3P variants when the
 * jar holds their cookies, as a current browser sends them.
 */
internal fun sapisidAuthorization(
    cookies: Map<String, String>,
    origin: String,
    nowSeconds: Long,
): String? {
    val sapisid = cookies["SAPISID"]?.takeIf(String::isNotBlank) ?: return null
    return listOf(
        "SAPISIDHASH" to sapisid,
        "SAPISID1PHASH" to cookies["__Secure-1PAPISID"],
        "SAPISID3PHASH" to cookies["__Secure-3PAPISID"],
    ).mapNotNull { (scheme, value) ->
        value?.takeIf(String::isNotBlank)?.let { "$scheme ${nowSeconds}_${sha1("$nowSeconds $it $origin")}" }
    }.joinToString(" ")
}
