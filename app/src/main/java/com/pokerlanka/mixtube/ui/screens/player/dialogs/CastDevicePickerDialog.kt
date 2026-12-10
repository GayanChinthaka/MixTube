package com.pokerlanka.mixtube.ui.screens.player.dialogs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.player.cast.CastTarget
import com.pokerlanka.mixtube.ui.components.shared.MixTubeAlertDialog

/** The Cast devices to send [title] to, or the one it plays on with Stop while [castingTo] names it. */
@Composable
internal fun CastDevicePickerDialog(
    devices: List<CastTarget>,
    searching: Boolean,
    castingTo: String?,
    title: String,
    onDeviceSelected: (CastTarget) -> Unit,
    onStopCasting: () -> Unit,
    onDismiss: () -> Unit,
) {
    MixTubeAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(if (castingTo != null) R.string.cast_connected else R.string.cast_to_tv))
                if (searching && castingTo == null) {
                    Spacer(Modifier.width(8.dp))
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                }
            }
        },
        text = {
            Column {
                when {
                    castingTo != null -> {
                        Text(
                            text = stringResource(R.string.cast_now_casting, title, castingTo),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }

                    devices.isEmpty() -> {
                        Text(
                            text = stringResource(if (searching) R.string.cast_searching else R.string.cast_no_devices),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }

                    else -> {
                        LazyColumn {
                            items(devices, key = { it.id }) { device ->
                                CastDeviceRow(device, onClick = { onDeviceSelected(device) })
                                HorizontalDivider()
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (castingTo != null) {
                TextButton(onClick = onStopCasting) { Text(stringResource(R.string.cast_stop)) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun CastDeviceRow(
    device: CastTarget,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.Cast,
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(16.dp))
        Column {
            Text(text = device.name, style = MaterialTheme.typography.bodyLarge)
            device.description?.takeIf { it.isNotBlank() }?.let {
                Text(text = it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
