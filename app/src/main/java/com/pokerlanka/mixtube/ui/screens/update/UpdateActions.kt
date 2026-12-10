@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.pokerlanka.mixtube.ui.screens.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.InstallMobile
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.ui.components.shared.MixTubeActionButton

private val ActionSpacing = 10.dp
private const val PERCENT = 100

/** The one action the current stage offers, filling with download or install progress, then "Not now" or Cancel. */
@Composable
internal fun UpdateActions(
    stage: UpdateStage,
    onPrimary: () -> Unit,
    onSecondary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val height = ButtonDefaults.MediumContainerHeight
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ActionSpacing)) {
        val action = stage.action()
        val fill =
            when (stage) {
                is UpdateStage.Downloading -> stage.progress ?: 0f
                is UpdateStage.Installing -> stage.progress ?: 0f
                else -> null
            }
        MixTubeActionButton(
            text = action.label(),
            onClick = onPrimary,
            enabled = action.enabled,
            leading = action.icon,
            progress = fill?.let { { it } },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(
            onClick = onSecondary,
            shapes = ButtonDefaults.shapesFor(height),
            enabled = stage !is UpdateStage.Installing,
            contentPadding = ButtonDefaults.contentPaddingFor(height),
            modifier = Modifier.fillMaxWidth().heightIn(min = height),
        ) {
            Text(stringResource(if (stage is UpdateStage.Downloading) R.string.cancel else R.string.update_not_now))
        }
    }
}

private class StageAction(
    val labelRes: Int,
    val icon: ImageVector?,
    val enabled: Boolean = true,
    val percent: Int? = null,
) {
    @Composable
    fun label(): String = if (percent != null) stringResource(labelRes, percent) else stringResource(labelRes)
}

private fun UpdateStage.action(): StageAction =
    when (this) {
        UpdateStage.Available -> {
            StageAction(R.string.update_action_download, Icons.Outlined.Download)
        }

        is UpdateStage.Downloading -> {
            progress?.let { StageAction(R.string.update_action_downloading_percent, null, percent = (it * PERCENT).toInt()) }
                ?: StageAction(R.string.update_action_downloading, null)
        }

        UpdateStage.Verifying -> {
            StageAction(R.string.update_action_verifying, Icons.Outlined.VerifiedUser, enabled = false)
        }

        UpdateStage.NeedsPermission -> {
            StageAction(R.string.update_action_allow, Icons.AutoMirrored.Outlined.OpenInNew)
        }

        UpdateStage.Ready -> {
            StageAction(R.string.update_action_install, Icons.Outlined.InstallMobile)
        }

        is UpdateStage.Installing -> {
            StageAction(R.string.update_action_installing, null, enabled = false)
        }

        is UpdateStage.Failed -> {
            StageAction(R.string.action_retry, Icons.Outlined.Refresh)
        }
    }
