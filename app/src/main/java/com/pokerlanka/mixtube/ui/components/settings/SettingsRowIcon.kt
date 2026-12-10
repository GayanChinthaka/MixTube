package com.pokerlanka.mixtube.ui.components.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp

private val ContainerSize = 40.dp
private val IconSize = 22.dp
private const val DISABLED_ICON_ALPHA = 0.38f

/** A settings row's icon, set in a tonal rounded container. */
@Composable
internal fun SettingsRowIcon(
    painter: Painter,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.size(ContainerSize),
        shape = MaterialTheme.shapes.medium,
        color = if (enabled) colors.primaryContainer else colors.surfaceContainerHighest,
        contentColor = if (enabled) colors.onPrimaryContainer else colors.onSurface.copy(alpha = DISABLED_ICON_ALPHA),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painter = painter, contentDescription = null, modifier = Modifier.size(IconSize))
        }
    }
}

/** The leading slot for a row given an [icon] or an [iconPainter], or null when it has neither. */
internal fun settingsRowLeading(
    icon: ImageVector?,
    iconPainter: (@Composable () -> Painter)?,
    enabled: Boolean,
): (@Composable () -> Unit)? =
    when {
        icon != null -> {
            { SettingsRowIcon(rememberVectorPainter(icon), enabled) }
        }

        iconPainter != null -> {
            { SettingsRowIcon(iconPainter(), enabled) }
        }

        else -> {
            null
        }
    }
