package com.pokerlanka.mixtube.widget.core.component

import androidx.compose.ui.unit.Dp
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import com.pokerlanka.mixtube.widget.core.theme.WidgetDimens

/** Cover size that fills [width] with [columns] covers and the grid's own padding. */
internal fun coverSizeFor(
    width: Dp,
    columns: Int,
): Dp = ((width - WidgetDimens.ContentPadding * 2) / columns - WidgetDimens.SmallGap * 2).coerceAtLeast(WidgetDimens.TouchTarget)
