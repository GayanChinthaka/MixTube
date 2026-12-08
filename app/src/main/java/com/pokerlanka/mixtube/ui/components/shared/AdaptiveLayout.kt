/*
 * Copyright (C) 2025-2026 Flow | A-EDev
 *
 * This file is part of MixTube (https://github.com/GayanChinthaka/MixTube).
 */

package com.pokerlanka.mixtube.ui.components.shared

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pokerlanka.mixtube.ui.utils.LocalWindowSizeClass
import com.pokerlanka.mixtube.ui.utils.isExpandedWidth
import com.pokerlanka.mixtube.ui.utils.isMediumWidth

/** Widest a single column of rows grows, so it stays readable on a tablet or an unfolded foldable. */
val FlowMaxContentWidth: Dp = 720.dp

@Composable
fun flowGridColumns(
    compact: Int,
    medium: Int,
    expanded: Int,
): Int {
    val windowSizeClass = LocalWindowSizeClass.current
    return when {
        windowSizeClass.isExpandedWidth -> expanded
        windowSizeClass.isMediumWidth -> medium
        else -> compact
    }
}
