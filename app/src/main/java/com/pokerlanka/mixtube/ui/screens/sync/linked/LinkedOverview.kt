package com.pokerlanka.mixtube.ui.screens.sync.linked

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.sync2.service.LinkedError
import com.pokerlanka.mixtube.ui.components.settings.SettingsNotice
import com.pokerlanka.mixtube.ui.screens.sync.SyncActionRow
import com.pokerlanka.mixtube.ui.screens.sync.SyncStepHeader

/**
 * A linked device's group, laid out like a Settings page: a failed step, when it last synced, the devices, and
 * leaving last.
 */
@Composable
internal fun LinkedOverview(
    state: LinkedUiState,
    camera: Boolean,
    onSyncNow: () -> Unit,
    onShowCode: () -> Unit,
    onEnterCode: () -> Unit,
    onRename: (id: String, name: String) -> Unit,
    onRemove: (id: String, also: List<String>) -> Unit,
    addedBy: suspend (String) -> List<String>,
    onLeave: () -> Unit,
    onForget: () -> Unit,
    onLoadContest: () -> Unit,
    onKeepSide: (String) -> Unit,
    /** Each device's remembered playback answer: true allowed, false not, absent asks. */
    consent: Map<String, Boolean>,
    onConsent: (id: String, allowed: Boolean?) -> Unit,
    /** How this device itself syncs. */
    thisDevice: @Composable () -> Unit,
) {
    if (groupGone(state, onForget, onLoadContest, onKeepSide)) return

    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    state.error?.let { error ->
        SettingsNotice(text = error.message(), icon = Icons.Outlined.ErrorOutline, isWarning = true)
    }
    LinkedStatusCard(state, onSyncNow)
    LinkedDeviceRows(
        devices = state.devices.orEmpty(),
        presence = state.presence,
        nearby = state.nearby,
        kinds = state.kinds,
        busy = state.busy,
        consent = consent,
        camera = camera,
        onShowCode = onShowCode,
        onEnterCode = onEnterCode,
        onRename = onRename,
        onRemove = onRemove,
        addedBy = addedBy,
        onConsent = onConsent,
    )
    thisDevice()
    LinkedGroupRows(busy = state.busy, onLeave = { confirmLeave = true })

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text(stringResource(R.string.linked_leave_title)) },
            text = { Text(stringResource(R.string.linked_leave_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    onLeave()
                }) { Text(stringResource(R.string.linked_leave)) }
            },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text(stringResource(R.string.linked_cancel)) } },
        )
    }
}

/**
 * The states where this device is no longer part of the group as it stands, each a whole page of
 * its own. Returns true when it drew one.
 */
@Composable
private fun groupGone(
    state: LinkedUiState,
    onForget: () -> Unit,
    onLoadContest: () -> Unit,
    onKeepSide: (String) -> Unit,
): Boolean {
    val contested = state.error == LinkedError.CONTESTED || state.contest.isNotEmpty()
    val (title, body) =
        when {
            state.error == LinkedError.REMOVED -> R.string.linked_removed_title to R.string.linked_removed_body
            state.error == LinkedError.REMOVAL_UNCONFIRMED -> R.string.linked_unconfirmed_title to R.string.linked_unconfirmed_body
            contested -> R.string.linked_contest_title to R.string.linked_contest_body
            else -> return false
        }
    SyncStepHeader(
        icon = Icons.Outlined.ErrorOutline,
        title = stringResource(title),
        body = stringResource(body),
        containerColor = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    )
    if (contested) {
        LaunchedEffect(Unit) { onLoadContest() }
        for (side in state.contest) {
            Text(stringResource(R.string.linked_contest_removes, side.removes.joinToString()))
            SyncActionRow(
                confirmLabel = stringResource(R.string.linked_contest_keep, side.device),
                onConfirm = { onKeepSide(side.entry) },
                confirmEnabled = !state.busy,
            )
        }
    } else {
        SyncActionRow(confirmLabel = stringResource(R.string.linked_forget), onConfirm = onForget, confirmEnabled = !state.busy)
    }
    return true
}

/**
 * A leave that couldn't tell the other devices, for [reason]: forget the group here anyway, as a
 * leave would, or keep it. The other devices can remove this one themselves.
 */
@Composable
internal fun LeaveAnyway(
    reason: LinkedError,
    busy: Boolean,
    onForget: () -> Unit,
    onKeep: () -> Unit,
) {
    SyncStepHeader(
        icon = Icons.Outlined.ErrorOutline,
        title = stringResource(R.string.linked_leave_failed_title),
        body = stringResource(R.string.linked_leave_failed_body, reason.message()),
        containerColor = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    )
    SyncActionRow(
        confirmLabel = stringResource(R.string.linked_forget_anyway),
        onConfirm = onForget,
        confirmEnabled = !busy,
        dismissLabel = stringResource(R.string.linked_keep_group),
        onDismiss = onKeep,
    )
}
