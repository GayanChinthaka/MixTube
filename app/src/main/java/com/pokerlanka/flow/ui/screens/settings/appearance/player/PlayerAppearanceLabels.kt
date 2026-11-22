package com.pokerlanka.flow.ui.screens.settings.appearance.player

import androidx.annotation.StringRes
import com.pokerlanka.flow.R
import com.pokerlanka.flow.data.local.FullscreenSidePanelWidth
import com.pokerlanka.flow.data.local.GestureOverlayStyle
import com.pokerlanka.flow.data.local.MiniBarBackground
import com.pokerlanka.flow.data.local.MusicPlayerBackgroundStyle
import com.pokerlanka.flow.data.local.SeekbarPaddingMode
import com.pokerlanka.flow.data.local.ShortsPlayerUiMode

@StringRes
internal fun shortsUiModeLabel(mode: ShortsPlayerUiMode): Int =
    when (mode) {
        ShortsPlayerUiMode.DEFAULT -> R.string.shorts_player_ui_default
        ShortsPlayerUiMode.SIMPLE -> R.string.shorts_player_ui_simple
        ShortsPlayerUiMode.IMPRESSIVE -> R.string.shorts_player_ui_impressive
    }

@StringRes
internal fun gestureOverlayLabel(style: GestureOverlayStyle): Int =
    when (style) {
        GestureOverlayStyle.CIRCULAR -> R.string.gesture_overlay_style_circular
        GestureOverlayStyle.VERTICAL -> R.string.gesture_overlay_style_vertical
        GestureOverlayStyle.HORIZONTAL -> R.string.gesture_overlay_style_horizontal
        GestureOverlayStyle.MINIMAL -> R.string.gesture_overlay_style_minimal
    }

@StringRes
internal fun seekbarModeLabel(mode: SeekbarPaddingMode): Int =
    when (mode) {
        SeekbarPaddingMode.FULL_WIDTH -> R.string.player_fullscreen_seekbar_width_full
        SeekbarPaddingMode.SPACED -> R.string.player_portrait_seekbar_width_spaced
        SeekbarPaddingMode.DEFAULT -> R.string.player_fullscreen_seekbar_width_default
        SeekbarPaddingMode.CUSTOM -> R.string.player_fullscreen_seekbar_width_custom
    }

@StringRes
internal fun sidePanelWidthLabel(width: FullscreenSidePanelWidth): Int =
    when (width) {
        FullscreenSidePanelWidth.NARROW -> R.string.player_side_panel_width_narrow
        FullscreenSidePanelWidth.SMALL -> R.string.player_side_panel_width_small
        FullscreenSidePanelWidth.DEFAULT -> R.string.player_side_panel_width_default
        FullscreenSidePanelWidth.WIDE -> R.string.player_side_panel_width_wide
    }

@StringRes
internal fun miniPlayerSizeLabel(size: MiniPlayerSize): Int =
    when (size) {
        MiniPlayerSize.SMALL -> R.string.mini_player_small
        MiniPlayerSize.NORMAL -> R.string.mini_player_normal
        MiniPlayerSize.LARGE -> R.string.mini_player_large
    }
