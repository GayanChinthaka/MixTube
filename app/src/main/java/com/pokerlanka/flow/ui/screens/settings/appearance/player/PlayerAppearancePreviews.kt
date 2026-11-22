package com.pokerlanka.flow.ui.screens.settings.appearance.player

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pokerlanka.flow.R
import com.pokerlanka.flow.data.local.GestureOverlayStyle
import com.pokerlanka.flow.data.local.MiniBarBackground
import com.pokerlanka.flow.data.local.MiniBarSwipeAction
import com.pokerlanka.flow.data.local.MusicPlayerBackgroundStyle
import com.pokerlanka.flow.data.local.QueueSwipeAction
import com.pokerlanka.flow.data.local.SliderStyle
import com.pokerlanka.flow.ui.components.shared.GestureLevelHudPreview
import com.pokerlanka.flow.ui.components.shared.MediaMiniBarDefaults
import com.pokerlanka.flow.ui.components.shared.MediaMiniBarSwipeReveal
import com.pokerlanka.flow.ui.components.shared.MiniBarReveal
import com.pokerlanka.flow.ui.components.shared.icon
import com.pokerlanka.flow.ui.components.shared.isDestructive
import com.pokerlanka.flow.ui.components.shared.labelRes
import com.pokerlanka.flow.ui.theme.PlayerGround
import kotlinx.coroutines.delay

private const val PREVIEW_PROGRESS = 0.4f
private const val PREVIEW_DURATION = 100f
private const val PREVIEW_WAVE_MILLIS = 2_400L
private const val SEEKBAR_PREVIEW_PROGRESS = 0.36f
private val SeekbarPreviewHeight = 44.dp
private val SeekbarPreviewInset = 8.dp
private val SeekbarTrackHeight = 4.dp
private val GesturePreviewHeight = 184.dp

/**
 * A seek bar inside a stand-in for the video, inset by [padding] on each side. The inset animates
 * with an effects spec, which never overshoots — a spring would push the padding below zero.
 */
@Composable
internal fun SeekbarWidthPreview(padding: Dp) {
    val animated by animateDpAsState(
        targetValue = padding,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "seekbarWidthPreview",
    )
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(SeekbarPreviewHeight)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .padding(horizontal = SeekbarPreviewInset),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = animated.coerceAtLeast(0.dp))
                    .height(SeekbarTrackHeight)
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(MaterialTheme.colorScheme.outlineVariant),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth(SEEKBAR_PREVIEW_PROGRESS)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

/** The volume and brightness read-out in [style], over the player's own backdrop. */
@Composable
internal fun GestureOverlayPreview(style: GestureOverlayStyle) {
    GestureLevelHudPreview(
        style = style,
        modifier =
            Modifier
                .fillMaxWidth()
                .height(GesturePreviewHeight)
                .clip(MaterialTheme.shapes.large)
                .background(PlayerGround),
    )
}

/** What a mini bar swipe set to [action] uncovers, as the bar shows it mid-swipe towards that side. */
@Composable
internal fun MiniBarSwipePreview(
    action: MiniBarSwipeAction,
    towardsLeft: Boolean,
) {
    val reveal =
        MiniBarReveal(
            icon = action.icon,
            label = stringResource(action.labelRes),
            destructive = action.isDestructive,
        )
    Box(modifier = Modifier.fillMaxWidth().height(MediaMiniBarDefaults.Height)) {
        MediaMiniBarSwipeReveal(
            offset = { if (towardsLeft) -Float.MAX_VALUE else Float.MAX_VALUE },
            towardsLeft = reveal,
            towardsRight = reveal,
            shape = RoundedCornerShape(MediaMiniBarDefaults.CornerRadius),
        )
    }
}
