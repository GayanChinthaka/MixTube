package com.pokerlanka.mixtube.innertube.pages.account

import com.pokerlanka.mixtube.innertube.pages.renderer.findRenderers
import com.pokerlanka.mixtube.innertube.pages.renderer.largestImageUrl
import com.pokerlanka.mixtube.innertube.pages.youtubeText
import kotlinx.serialization.json.JsonElement

/** Who the signed-in account is, as its account menu names it. */
data class AccountInfo(
    val name: String,
    val email: String?,
    val channelHandle: String?,
    val avatarUrl: String?,
)

/**
 * The account in an `account/account_menu` response: the menu popup's
 * `activeAccountHeaderRenderer`. Null when the menu names nobody, which is what a session that is
 * not signed in gets back.
 */
internal fun JsonElement.toAccountInfo(): AccountInfo? {
    val header = findRenderers("activeAccountHeaderRenderer")["activeAccountHeaderRenderer"] ?: return null
    val name = header["accountName"].youtubeText()?.takeIf(String::isNotBlank) ?: return null
    return AccountInfo(
        name = name,
        email = header["email"].youtubeText()?.takeIf(String::isNotBlank),
        channelHandle = header["channelHandle"].youtubeText()?.takeIf(String::isNotBlank),
        avatarUrl = header["accountPhoto"].largestImageUrl(),
    )
}
