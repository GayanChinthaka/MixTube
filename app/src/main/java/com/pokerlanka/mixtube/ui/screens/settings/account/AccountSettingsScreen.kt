package com.pokerlanka.mixtube.ui.screens.settings.account

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.ui.components.settings.SettingsFootnote
import com.pokerlanka.mixtube.ui.components.settings.SettingsPage
import com.pokerlanka.mixtube.ui.components.settings.nav
import com.pokerlanka.mixtube.ui.components.settings.switch
import com.pokerlanka.mixtube.ui.components.shared.MixTubeConfirmDialog
import com.pokerlanka.mixtube.ui.screens.settings.index.AccountIndex

/**
 * The YouTube account MixTube is signed in with: a card for who it is and how to sign in or out,
 * then Incognito, importing its library and sharing watch history.
 */
@Composable
internal fun AccountSettingsScreen(
    onBack: (() -> Unit)?,
    highlight: String?,
    onSignIn: () -> Unit,
    viewModel: AccountSettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val imports by viewModel.imports.collectAsStateWithLifecycle()
    val advancedLoginRunning by viewModel.advancedLoginRunning.collectAsStateWithLifecycle()
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }
    var showAdvancedLogin by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val importFailedText = stringResource(R.string.youtube_account_import_failed)
    val advancedLoginFailedText = stringResource(R.string.youtube_account_advanced_login_failed)
    LaunchedEffect(viewModel) { viewModel.importFailures.collect { snackbar.showSnackbar(importFailedText) } }
    LaunchedEffect(viewModel) {
        viewModel.advancedLoginResults.collect { signedIn ->
            if (signedIn) showAdvancedLogin = false else snackbar.showSnackbar(advancedLoginFailedText)
        }
    }

    val signedIn = (state as? AccountPageState.SignedIn)?.account

    SettingsPage(
        title = stringResource(R.string.youtube_account_title),
        onBack = onBack,
        highlight = highlight,
        snackbarHostState = snackbar,
    ) {
        // Nothing until the store is read, so a signed-in account never flashes as signed out.
        if (state == AccountPageState.Loading) return@SettingsPage

        item(AccountIndex.PROFILE_KEY) {
            AccountSummaryCard(
                account = signedIn,
                onSignIn = onSignIn,
                onSignOut = { confirmSignOut = true },
                onAdvancedLogin = { showAdvancedLogin = true },
            )
        }
        item("${AccountIndex.PROFILE_KEY}#note") {
            SettingsFootnote(stringResource(R.string.youtube_account_device_note))
        }
        group(key = "account.general", header = R.string.youtube_account_section_general) {
            switch(AccountIndex.incognito, viewModel.incognito, viewModel::setIncognito, icon = Icons.Outlined.VisibilityOff)
        }
        if (signedIn == null) return@SettingsPage

        group(key = "account.library", header = R.string.youtube_account_section_library) {
            nav(
                AccountIndex.importSubscriptions,
                onClick = viewModel::importSubscriptions,
                enabled = !imports.subscriptionsRunning,
                showChevron = false,
                icon = Icons.Outlined.Subscriptions,
                valueText = {
                    importStatus(
                        running = imports.subscriptionsRunning,
                        added = imports.subscriptionsAdded,
                        plural = R.plurals.youtube_account_imported_subscriptions,
                    )
                },
            )
            nav(
                AccountIndex.importLikes,
                onClick = viewModel::importLikedVideos,
                enabled = !imports.likesRunning,
                showChevron = false,
                icon = Icons.Outlined.ThumbUp,
                valueText = {
                    importStatus(
                        running = imports.likesRunning,
                        added = imports.likesAdded,
                        plural = R.plurals.youtube_account_imported_likes,
                    )
                },
            )
        }
        group(key = "account.history", header = R.string.youtube_account_section_history) {
            switch(
                AccountIndex.sendWatchHistory,
                viewModel.sendWatchHistory,
                viewModel::setSendWatchHistory,
                icon = Icons.Outlined.History,
            )
        }
    }

    if (showAdvancedLogin) {
        AdvancedLoginDialog(
            initial =
                signedIn?.let { AdvancedLoginTokens(it.cookie, it.visitorData, it.dataSyncId) }
                    ?: AdvancedLoginTokens.Empty,
            running = advancedLoginRunning,
            onSignIn = viewModel::signInWithTokens,
            onDismiss = { showAdvancedLogin = false },
        )
    }

    if (confirmSignOut) {
        MixTubeConfirmDialog(
            title = stringResource(R.string.youtube_account_sign_out_title),
            text = stringResource(R.string.youtube_account_sign_out_text),
            confirmLabel = stringResource(R.string.youtube_account_sign_out),
            onConfirm = {
                confirmSignOut = false
                viewModel.signOut()
            },
            onDismiss = { confirmSignOut = false },
        )
    }
}

/** While an import runs it says so; after one finished, how many it added; before, the summary. */
@Composable
private fun importStatus(
    running: Boolean,
    added: Int?,
    plural: Int,
): String? =
    when {
        running -> stringResource(R.string.youtube_account_importing)
        added != null -> pluralStringResource(plural, added, added)
        else -> null
    }
