package com.pokerlanka.mixtube.ui.screens.settings.index

import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.ui.components.settings.SettingAvailability
import com.pokerlanka.mixtube.ui.components.settings.SettingEntry
import com.pokerlanka.mixtube.ui.components.settings.SettingsDestination

/** The YouTube account page. Phones only: TV has no sign-in. */
internal object AccountIndex {
    private val page = SettingsDestination.ACCOUNT

    /** The account card at the top of the page, which holds the sign-in, sign-out and advanced login buttons. */
    const val PROFILE_KEY = "account.profile"

    private fun entry(
        key: String,
        title: Int,
        summary: Int,
        section: Int,
        onCard: Boolean = false,
    ) = SettingEntry(
        key = "account.$key",
        title = title,
        summary = summary,
        section = section,
        destination = page,
        revealVia = PROFILE_KEY.takeIf { onCard },
        availability = SettingAvailability.NotOnTv,
    )

    val signIn =
        entry(
            "sign_in",
            R.string.youtube_account_sign_in,
            R.string.youtube_account_sign_in_summary,
            R.string.youtube_account_section,
            onCard = true,
        )
    val advancedLogin =
        entry(
            "advanced_login",
            R.string.youtube_account_advanced_login,
            R.string.youtube_account_advanced_login_summary,
            R.string.youtube_account_section,
            onCard = true,
        )
    val signOut =
        entry(
            "sign_out",
            R.string.youtube_account_sign_out,
            R.string.youtube_account_sign_out_summary,
            R.string.youtube_account_section,
            onCard = true,
        )
    val autoSync =
        entry(
            "auto_sync",
            R.string.youtube_account_auto_sync,
            R.string.youtube_account_auto_sync_summary,
            R.string.youtube_account_section_library,
        )
    val syncNow =
        entry(
            "sync_now",
            R.string.youtube_account_sync_now,
            R.string.youtube_account_sync_now_summary,
            R.string.youtube_account_section_library,
        )

    val all = listOf(signIn, advancedLogin, autoSync, syncNow, signOut)
}
