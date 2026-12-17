@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.pokerlanka.mixtube.ui.screens.update

import android.text.format.Formatter
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pokerlanka.mixtube.BuildConfig
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.data.update.AppRelease
import com.pokerlanka.mixtube.data.update.AppVersions
import com.pokerlanka.mixtube.data.update.UpdateFailure
import com.pokerlanka.mixtube.ui.components.shared.MixTubeActionButton
import com.pokerlanka.mixtube.ui.components.shared.MixTubeSpinner
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val CardPadding = 24.dp
private val BadgeSize = 72.dp
private val BadgeIconSize = 36.dp
private val SpinnerSize = 44.dp
private val TitleSpacing = 16.dp
private val LineSpacing = 6.dp
private val ActionsSpacing = 20.dp
private val NoticePadding = 12.dp
private val NoticeSpacing = 10.dp

/** The update hero while the latest release is still being fetched, or when there is nothing newer. */
@Composable
internal fun UpdateStatusCard(
    checking: Boolean,
    failed: Boolean,
    onCheck: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    HeroCard(containerColor = colors.surfaceContainerHigh, modifier = modifier) {
        Surface(shape = CircleShape, color = colors.secondaryContainer, modifier = Modifier.size(BadgeSize)) {
            Box(contentAlignment = Alignment.Center) {
                if (checking) {
                    MixTubeSpinner(Modifier.size(SpinnerSize), color = colors.onSecondaryContainer)
                } else {
                    Icon(
                        imageVector = if (failed) Icons.Outlined.ErrorOutline else Icons.Outlined.Verified,
                        contentDescription = null,
                        tint = colors.onSecondaryContainer,
                        modifier = Modifier.size(BadgeIconSize),
                    )
                }
            }
        }
        val title =
            when {
                checking -> R.string.checking_for_updates
                failed -> R.string.update_check_failed
                else -> R.string.mixtube_is_up_to_date
            }
        HeroTitle(stringResource(title), colors.onSurface)
        HeroLine(stringResource(R.string.update_installed_version, installedVersion()), colors.onSurfaceVariant)
        MixTubeActionButton(
            text = stringResource(R.string.update_action_check),
            onClick = onCheck,
            enabled = !checking,
            leading = Icons.Outlined.Refresh,
            modifier = Modifier.fillMaxWidth().padding(top = ActionsSpacing - LineSpacing),
        )
    }
}

/** The update hero for a newer release: what it is, what changes, any notice for the stage, and its actions. */
@Composable
internal fun UpdateStatusCard(
    release: AppRelease,
    stage: UpdateStage,
    onPrimary: () -> Unit,
    onSecondary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    HeroCard(containerColor = colors.primaryContainer, modifier = modifier) {
        Surface(shape = CircleShape, color = colors.primary, modifier = Modifier.size(BadgeSize)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(stage.heroIcon(), contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(BadgeIconSize))
            }
        }
        HeroTitle(stringResource(R.string.update_title, release.version), colors.onPrimaryContainer)
        HeroLine(stringResource(R.string.update_version_change, installedVersion(), release.version), colors.onPrimaryContainer)
        releaseFacts(release)?.let { HeroLine(it, colors.onPrimaryContainer) }
        StageNotice(stage)
        UpdateActions(
            stage = stage,
            onPrimary = onPrimary,
            onSecondary = onSecondary,
            modifier = Modifier.padding(top = ActionsSpacing - LineSpacing),
        )
    }
}

@Composable
private fun HeroCard(
    containerColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    ElevatedCard(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.elevatedCardColors(containerColor = containerColor),
        modifier = modifier.fillMaxWidth().animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(CardPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(LineSpacing),
            content = content,
        )
    }
}

@Composable
private fun HeroTitle(
    text: String,
    color: Color,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = color,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = TitleSpacing - LineSpacing),
    )
}

@Composable
private fun HeroLine(
    text: String,
    color: Color,
) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = color, textAlign = TextAlign.Center)
}

@Composable
private fun StageNotice(stage: UpdateStage) {
    val (icon, text) =
        when (stage) {
            UpdateStage.NeedsPermission -> Icons.Outlined.Shield to R.string.update_permission_notice
            is UpdateStage.Failed -> Icons.Outlined.ErrorOutline to stage.reason.messageRes()
            else -> return
        }
    val failed = stage is UpdateStage.Failed
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (failed) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
        contentColor = if (failed) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth().padding(top = TitleSpacing - LineSpacing),
    ) {
        Row(Modifier.padding(NoticePadding), horizontalArrangement = Arrangement.spacedBy(NoticeSpacing)) {
            Icon(icon, contentDescription = null)
            Text(stringResource(text), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private fun installedVersion(): String = AppVersions.installedLabel(BuildConfig.VERSION_NAME, BuildConfig.NIGHTLY_RUN)

@Composable
private fun releaseFacts(release: AppRelease): String? {
    val context = LocalContext.current
    val dateFormatter = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
    val facts =
        listOfNotNull(
            release.apk
                ?.sizeBytes
                ?.takeIf { it > 0 }
                ?.let { Formatter.formatShortFileSize(context, it) },
            release.publishedAt
                ?.atZone(ZoneId.systemDefault())
                ?.toLocalDate()
                ?.format(dateFormatter),
        )
    return facts.takeIf { it.isNotEmpty() }?.joinToString(stringResource(R.string.list_separator_dot))
}

private fun UpdateStage.heroIcon(): ImageVector =
    when (this) {
        UpdateStage.NeedsPermission -> Icons.Outlined.Shield
        is UpdateStage.Failed -> Icons.Outlined.ErrorOutline
        else -> Icons.Outlined.Update
    }

private fun UpdateFailure.messageRes(): Int =
    when (this) {
        UpdateFailure.NETWORK -> R.string.update_failed_network
        UpdateFailure.STORAGE -> R.string.update_failed_storage
        UpdateFailure.CHECKSUM -> R.string.update_failed_checksum
        UpdateFailure.PACKAGE -> R.string.update_failed_package
        UpdateFailure.INSTALL -> R.string.update_failed_install
    }
