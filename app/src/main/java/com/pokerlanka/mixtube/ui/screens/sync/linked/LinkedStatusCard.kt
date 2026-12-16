package com.pokerlanka.mixtube.ui.screens.sync.linked

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.ui.screens.sync.SyncCard

private val CardPadding = 16.dp
private val TileSize = 40.dp
private val TileIconSize = 22.dp

/** Where the group syncs, when this device last did, and the page's one button: Sync now. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun LinkedStatusCard(
    state: LinkedUiState,
    onSyncNow: () -> Unit,
) {
    val status =
        when {
            state.syncing -> stringResource(R.string.linked_syncing)
            state.lastSync != null -> stringResource(R.string.linked_synced_at, DateUtils.getRelativeTimeSpanString(state.lastSync.atMs))
            else -> stringResource(R.string.linked_last_sync_never)
        }
    SyncCard {
        Row(
            modifier = Modifier.padding(CardPadding),
            horizontalArrangement = Arrangement.spacedBy(CardPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shape = CircleShape,
                modifier = Modifier.size(TileSize),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Wifi, contentDescription = null, modifier = Modifier.size(TileIconSize))
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.linked_syncs_on_wifi),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilledTonalButton(
                onClick = onSyncNow,
                enabled = !state.busy && !state.syncing,
                shapes = ButtonDefaults.shapes(),
                contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
            ) {
                Icon(Icons.Outlined.Sync, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                Text(stringResource(R.string.linked_sync_now), Modifier.padding(start = ButtonDefaults.IconSpacing))
            }
        }
    }
}
