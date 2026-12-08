package com.pokerlanka.mixtube.widget.core.component

import android.app.PendingIntent
import android.os.Build
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.size
import com.pokerlanka.mixtube.R

/** The resting shape of a pressable button; each squares off further while it is pressed. */
enum class WidgetButtonShape(
    @DrawableRes val background: Int,
) {
    ROUND(R.drawable.widget_button_round),
    SQUARE(R.drawable.widget_button_square),
}

/**
 * A button the launcher draws as a platform view, so its shape tightens under the finger the way
 * M3 Expressive buttons do. Before Android 12 a platform view cannot take a theme tint, so it falls
 * back to a plain Glance button.
 */
@Composable
internal fun WidgetPressButton(
    @DrawableRes icon: Int,
    contentDescription: String,
    pendingIntent: PendingIntent,
    fallback: Action,
    modifier: GlanceModifier,
    filled: Boolean = false,
    shape: WidgetButtonShape = WidgetButtonShape.ROUND,
    iconSize: Dp = 24.dp,
) {
    val context = LocalContext.current
    val container = if (filled) GlanceTheme.colors.primary else GlanceTheme.colors.secondaryContainer
    val content = if (filled) GlanceTheme.colors.onPrimary else GlanceTheme.colors.onSecondaryContainer
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val views =
            RemoteViews(context.packageName, R.layout.widget_playback_button).apply {
                setInt(R.id.widget_button, "setBackgroundResource", shape.background)
                setColorProvider(R.id.widget_button, "setBackgroundTintList", container, context)
                setImageViewResource(R.id.widget_button_icon, icon)
                setColorProvider(R.id.widget_button_icon, "setImageTintList", content, context)
                setViewLayoutWidth(R.id.widget_button_icon, iconSize.value, TypedValue.COMPLEX_UNIT_DIP)
                setViewLayoutHeight(R.id.widget_button_icon, iconSize.value, TypedValue.COMPLEX_UNIT_DIP)
                setContentDescription(R.id.widget_button, contentDescription)
                setOnClickPendingIntent(R.id.widget_button, pendingIntent)
            }
        AndroidRemoteViews(views, modifier)
    } else {
        Box(modifier = modifier.background(container).clickable(fallback), contentAlignment = Alignment.Center) {
            Image(
                provider = ImageProvider(icon),
                contentDescription = contentDescription,
                modifier = GlanceModifier.size(iconSize),
                colorFilter = ColorFilter.tint(content),
            )
        }
    }
}
