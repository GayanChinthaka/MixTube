package com.pokerlanka.mixtube.ui.screens.sync.linked

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.ui.components.shared.MixTubeNavRow
import com.pokerlanka.mixtube.ui.screens.sync.SyncRowGroup
import com.pokerlanka.mixtube.ui.screens.sync.SyncSection

/** The group's rarer action, last on the page: leaving. */
@Composable
internal fun LinkedGroupRows(
    busy: Boolean,
    onLeave: () -> Unit,
) {
    SyncSection(stringResource(R.string.linked_group)) {
        SyncRowGroup(count = 1) { _, shape ->
            MixTubeNavRow(
                title = stringResource(R.string.linked_leave),
                onClick = onLeave,
                leadingIcon = Icons.AutoMirrored.Outlined.Logout,
                showChevron = false,
                destructive = true,
                enabled = !busy,
                shape = shape,
            )
        }
    }
}
