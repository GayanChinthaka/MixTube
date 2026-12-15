package com.pokerlanka.mixtube.ui.screens.settings.account

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.data.account.YouTubeSyncStatus
import com.pokerlanka.mixtube.ui.components.settings.SettingsFootnote
import com.pokerlanka.mixtube.ui.components.settings.SettingsPage
import com.pokerlanka.mixtube.ui.components.settings.nav
import com.pokerlanka.mixtube.ui.components.settings.switch
import com.pokerlanka.mixtube.ui.components.shared.MixTubeAlertDialog
import com.pokerlanka.mixtube.ui.screens.settings.index.AccountIndex

/**
 * The YouTube account MixTube is signed in with: a card for who it is and how to sign in or out,
 * then Incognito, two-way library sync and sharing watch history.
 */
@Composable
internal fun AccountSettingsScreen(
    onBack: (() -> Unit)?,
    highlight: String?,
    onSignIn: () -> Unit,
    viewModel: AccountSettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val lastFullSyncEpochSec by viewModel.lastFullSyncEpochSec.collectAsStateWithLifecycle()
    val pendingCount by viewModel.pendingCount.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val advancedLoginRunning by viewModel.advancedLoginRunning.collectAsStateWithLifecycle()
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }
    var removeSyncedDataOnSignOut by rememberSaveable { mutableStateOf(false) }
    var showAdvancedLogin by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val syncFailedText = stringResource(R.string.youtube_account_sync_failed)
    val advancedLoginFailedText = stringResource(R.string.youtube_account_advanced_login_failed)
    LaunchedEffect(syncStatus) {
        if (syncStatus is YouTubeSyncStatus.Error) {
            snackbar.showSnackbar(syncFailedText)
        }
    }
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
                onSignOut = {
                    removeSyncedDataOnSignOut = false
                    confirmSignOut = true
                },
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
            switch(
                AccountIndex.autoSync,
                viewModel.autoSyncEnabled,
                viewModel::setAutoSyncEnabled,
                icon = Icons.Outlined.Sync,
            )
            nav(
                AccountIndex.syncNow,
                onClick = viewModel::syncNow,
                enabled = !isSyncing,
                showChevron = false,
                icon = Icons.Outlined.Sync,
                valueText = {
                    syncStatusText(
                        syncing = isSyncing,
                        lastSyncEpochSec = lastFullSyncEpochSec,
                        pendingCount = pendingCount,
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
            initialAccountName = signedIn?.name.orEmpty(),
            initialAccountEmail = signedIn?.email.orEmpty(),
            initialAccountChannelHandle = signedIn?.channelHandle.orEmpty(),
        )
    }

    if (confirmSignOut) {
        SignOutConfirmDialog(
            removeSyncedData = removeSyncedDataOnSignOut,
            onRemoveSyncedDataChange = { removeSyncedDataOnSignOut = it },
            onConfirm = {
                confirmSignOut = false
                viewModel.signOut(clearSyncedData = removeSyncedDataOnSignOut)
            },
            onDismiss = { confirmSignOut = false },
        )
    }
}

@Composable
private fun SignOutConfirmDialog(
    removeSyncedData: Boolean,
    onRemoveSyncedDataChange: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    MixTubeAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.youtube_account_sign_out_title)) },
        text = {
            Column {
                Text(stringResource(R.string.youtube_account_sign_out_text))
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = removeSyncedData,
                                role = Role.Checkbox,
                                onValueChange = onRemoveSyncedDataChange,
                            ).padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Checkbox(
                        checked = removeSyncedData,
                        onCheckedChange = null,
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.youtube_account_sign_out_remove_data),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = stringResource(R.string.youtube_account_sign_out_remove_data_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.youtube_account_sign_out))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun syncStatusText(
    syncing: Boolean,
    lastSyncEpochSec: Long,
    pendingCount: Int,
): String? {
    if (syncing) return stringResource(R.string.youtube_account_syncing)
    if (pendingCount > 0) {
        return pluralStringResource(R.plurals.youtube_account_sync_pending, pendingCount, pendingCount)
    }
    if (lastSyncEpochSec <= 0L) return null
    val nowMs = System.currentTimeMillis()
    val lastMs = lastSyncEpochSec * 1_000L
    if (nowMs - lastMs < DateUtils.MINUTE_IN_MILLIS) {
        return stringResource(R.string.youtube_account_sync_just_now)
    }
    val relative =
        DateUtils
            .getRelativeTimeSpanString(lastMs, nowMs, DateUtils.MINUTE_IN_MILLIS)
            .toString()
    return stringResource(R.string.youtube_account_sync_last, relative)
}
