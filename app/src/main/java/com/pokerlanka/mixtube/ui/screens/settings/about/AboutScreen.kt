package com.pokerlanka.mixtube.ui.screens.settings.about

import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.SettingsRemote
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.PackageInfoCompat
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.ui.components.settings.SettingEntry
import com.pokerlanka.mixtube.ui.components.settings.SettingsDestination
import com.pokerlanka.mixtube.ui.components.settings.SettingsListScope
import com.pokerlanka.mixtube.ui.components.settings.SettingsPage
import com.pokerlanka.mixtube.ui.components.settings.SettingsTarget
import com.pokerlanka.mixtube.ui.components.shared.MixTubeLogo
import com.pokerlanka.mixtube.ui.screens.settings.index.AboutIndex
import com.pokerlanka.mixtube.ui.screens.settings.index.DestinationIndex

private enum class AboutDialog { DEVICE, NOTICES }

private const val GITHUB_URL = "https://github.com/GayanChinthaka/MixTube"

private val LogoWidth = 96.dp
private val HeaderTopPadding = 20.dp
private val HeaderBottomPadding = 24.dp
private val LogoNameSpacing = 20.dp
private val NameVersionSpacing = 4.dp
private val CardGap = 12.dp
private val CardPadding = 16.dp
private val CardContentSpacing = 16.dp
private val LeadingSize = 44.dp
private val LeadingIconSize = 24.dp

/** The app's version, where to find and reach the project, and its licences; on a TV, the remote's key guide. */
@Composable
internal fun AboutScreen(
    onBack: (() -> Unit)?,
    highlight: String?,
    onNavigate: (SettingsTarget) -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    var dialog by rememberSaveable { mutableStateOf<AboutDialog?>(null) }
    val open = { url: String -> runCatching { uriHandler.openUri(url) } }

    SettingsPage(
        title = stringResource(R.string.settings_item_about_mixtube),
        onBack = onBack,
        highlight = highlight,
    ) {
        item("about.header") { AboutHeader() }
        infoCard(
            entry = DestinationIndex.entry(SettingsDestination.REMOTE_GUIDE),
            label = R.string.section_app,
            leading = { rememberVectorPainter(Icons.Outlined.SettingsRemote) },
            onClick = { onNavigate(SettingsTarget(SettingsDestination.REMOTE_GUIDE)) },
        )
        infoCard(
            entry = AboutIndex.github,
            label = R.string.section_contact,
            leading = { painterResource(R.drawable.ic_github) },
            onClick = { open(GITHUB_URL) },
        )
        infoCard(
            entry = AboutIndex.notices,
            label = R.string.section_legal,
            leading = { rememberVectorPainter(Icons.Outlined.Gavel) },
            onClick = { dialog = AboutDialog.NOTICES },
        )
        infoCard(
            entry = AboutIndex.deviceInfo,
            label = R.string.section_device,
            value = "${Build.MANUFACTURER} ${Build.MODEL}",
            leading = { rememberVectorPainter(Icons.Outlined.Smartphone) },
            onClick = { dialog = AboutDialog.DEVICE },
        )
    }

    when (dialog) {
        AboutDialog.DEVICE -> DeviceInfoDialog(onDismiss = { dialog = null })
        AboutDialog.NOTICES -> NoticesDialog(onDismiss = { dialog = null })
        null -> Unit
    }
}

/**
 * One card per option, each its own single-row group so a search result flashes the card in its
 * own shape. A [value] replaces the entry's title and drops its summary.
 */
private fun SettingsListScope.infoCard(
    entry: SettingEntry,
    @StringRes label: Int,
    leading: @Composable () -> Painter,
    onClick: () -> Unit,
    value: String? = null,
) {
    if (!entry.availability.shownOn(onTv)) return
    item("${entry.key}#gap") { Spacer(Modifier.height(CardGap)) }
    group(key = entry.key) {
        row(entry.key) { shape ->
            AboutInfoCard(
                label = stringResource(label),
                value = value ?: stringResource(entry.title),
                supportingText = if (value == null) entry.summary?.let { stringResource(it) } else null,
                leading = leading(),
                shape = shape,
                onClick = onClick,
            )
        }
    }
}

@Composable
private fun AboutHeader() {
    val context = LocalContext.current
    val unknown = stringResource(R.string.unknown)
    val version =
        remember {
            runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }
                .getOrNull()
                ?.let { it.versionName to PackageInfoCompat.getLongVersionCode(it).toString() }
        }
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = HeaderTopPadding, bottom = HeaderBottomPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MixTubeLogo(Modifier.width(LogoWidth))
        Spacer(Modifier.height(LogoNameSpacing))
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(NameVersionSpacing))
        Text(
            text = stringResource(R.string.v_version_template, version?.first ?: unknown, version?.second ?: "0"),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AboutInfoCard(
    label: String,
    value: String,
    supportingText: String?,
    leading: Painter,
    shape: Shape,
    onClick: () -> Unit,
) {
    ElevatedCard(onClick = onClick, shape = shape, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(CardPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CardContentSpacing),
        ) {
            Surface(
                modifier = Modifier.size(LeadingSize),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Icon(
                    painter = leading,
                    contentDescription = null,
                    modifier = Modifier.padding((LeadingSize - LeadingIconSize) / 2),
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                supportingText?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
