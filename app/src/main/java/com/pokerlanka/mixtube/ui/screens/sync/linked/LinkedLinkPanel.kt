package com.pokerlanka.mixtube.ui.screens.sync.linked

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.sync2.service.LinkPhase
import com.pokerlanka.mixtube.ui.components.shared.LocalDpadNavigation
import com.pokerlanka.mixtube.ui.components.shared.MixTubeSpinner
import com.pokerlanka.mixtube.ui.screens.sync.QrCodeImage
import com.pokerlanka.mixtube.ui.screens.sync.SyncActionRow
import com.pokerlanka.mixtube.ui.screens.sync.SyncCard
import com.pokerlanka.mixtube.ui.screens.sync.SyncStepHeader
import com.pokerlanka.mixtube.ui.screens.sync.dpadQrPlate

/** Linking a device: the codes to show, the wait, and the outcome. */
@Composable
internal fun LinkedLinkPanel(
    phase: LinkPhase,
    onClose: () -> Unit,
) {
    when (phase) {
        LinkPhase.Idle -> {}

        is LinkPhase.Showing -> {
            ShowingCodes(phase.qr, phase.code, onClose)
        }

        LinkPhase.Linking -> {
            Busy(stringResource(R.string.linked_linking))
            SyncActionRow(confirmLabel = stringResource(R.string.linked_cancel), onConfirm = onClose)
        }

        // Said with a toast by the section, which then closes the panel.
        LinkPhase.Done -> {}

        is LinkPhase.Failed -> {
            SyncStepHeader(
                icon = Icons.Outlined.ErrorOutline,
                title = stringResource(R.string.linked_failed_title),
                body = phase.error.message(),
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            )
            SyncActionRow(confirmLabel = stringResource(R.string.linked_try_again), onConfirm = onClose)
        }
    }
}

/**
 * The QR code for a device with a camera and the same code as six digits to type, while this device waits. Where a
 * remote drives the page, as on a TV, it is the wait, the two codes side by side, then Cancel, so the screen holds all.
 */
@Composable
private fun ShowingCodes(
    qr: String,
    code: String,
    onCancel: () -> Unit,
) {
    val cancel: @Composable () -> Unit = {
        SyncActionRow(confirmLabel = stringResource(R.string.linked_cancel), onConfirm = onCancel)
    }
    if (LocalDpadNavigation.current) {
        Busy(stringResource(R.string.linked_waiting))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QrPlate(qr, Modifier.weight(1f))
            CodeCard(code, Modifier.weight(1f))
        }
        cancel()
    } else {
        SyncStepHeader(
            icon = Icons.Outlined.QrCode2,
            title = stringResource(R.string.linked_show_code_title),
            body = stringResource(R.string.linked_show_code_body),
        )
        QrPlate(qr, Modifier.fillMaxWidth())
        CodeCard(code, Modifier.fillMaxWidth())
        Busy(stringResource(R.string.linked_waiting))
        cancel()
    }
}

@Composable
private fun QrPlate(
    qr: String,
    modifier: Modifier,
) {
    SyncCard(
        modifier = modifier.dpadQrPlate(bringIntoView = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        QrCodeImage(qr, Modifier.fillMaxWidth().aspectRatio(1f).padding(16.dp))
    }
}

/** The six digits, grouped in threes to read out, and spoken one by one. */
@Composable
private fun CodeCard(
    code: String,
    modifier: Modifier,
) {
    SyncCard(modifier = modifier) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.linked_or_type_code),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val spoken = code.toList().joinToString(" ")
            Text(
                text = code.chunked(3).joinToString(" "),
                style = MaterialTheme.typography.displaySmall,
                modifier = Modifier.semantics { contentDescription = spoken },
            )
        }
    }
}

@Composable
private fun Busy(label: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MixTubeSpinner()
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
