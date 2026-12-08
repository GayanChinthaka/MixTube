package com.pokerlanka.mixtube.innertube.pages.account

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/**
 * Signed-in responses, which cannot be captured without an account. The renderers inside them are
 * real captures (search, channel Videos and Shorts tabs); only the envelopes around them, and the
 * account menu, are assembled to the shapes YouTube's web client receives. Re-capture them from a
 * signed-in session when one is available.
 */
internal object AccountFixture {
    const val HOME_FIRST_PAGE = "home_first_page"
    const val HOME_CONTINUATION = "home_continuation"
    const val HOME_SIGNED_OUT = "home_signed_out"
    const val CHANNELS_FIRST_PAGE = "channels_first_page"
    const val CHANNELS_CONTINUATION = "channels_continuation"
    const val ACCOUNT_MENU = "account_menu"
    const val ACCOUNT_MENU_SIGNED_OUT = "account_menu_signed_out"

    operator fun invoke(name: String): JsonElement {
        val stream =
            requireNotNull(AccountFixture::class.java.getResourceAsStream("/account/$name.json")) {
                "missing fixture account/$name.json"
            }
        return Json.parseToJsonElement(stream.bufferedReader().use { it.readText() })
    }
}
