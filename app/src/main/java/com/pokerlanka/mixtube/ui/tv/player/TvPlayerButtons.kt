package com.pokerlanka.mixtube.ui.tv.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.ui.components.shared.FocusLiftDefaults
import com.pokerlanka.mixtube.ui.components.shared.focusLift
import com.pokerlanka.mixtube.ui.theme.PlayerScrim
import com.pokerlanka.mixtube.ui.theme.PlayerScrimAffordance
import com.pokerlanka.mixtube.ui.theme.PlayerScrimContent

internal val TvPlayerButtonSize = 56.dp
private val TvPlayerIconSize = 28.dp
private val PlayPauseSize = 72.dp

/** How far the smaller buttons sit below the play/pause top, so every icon shares one centre line. */
internal val TvPlayerButtonInset = (PlayPauseSize - TvPlayerButtonSize) / 2
private val PlayPauseIconSize = 40.dp
private val BufferingSize = 36.dp
private val LabelGap = 6.dp

/** The player's own focus look: a bare icon over the scrim at rest, a white disc with a dark icon when focused. */
@Composable
internal fun tvPlayerButtonColors(
    focused: Boolean,
    checked: Boolean = false,
): Pair<Color, Color> {
    val effects = MaterialTheme.motionScheme.fastEffectsSpec<Color>()
    val container by animateColorAsState(
        targetValue =
            when {
                focused -> PlayerScrimContent
                checked -> PlayerScrimAffordance
                else -> Color.Transparent
            },
        animationSpec = effects,
        label = "tvPlayerButtonContainer",
    )
    val content by animateColorAsState(
        targetValue = if (focused) PlayerScrim else PlayerScrimContent,
        animationSpec = effects,
        label = "tvPlayerButtonContent",
    )
    return container to content
}

/** A round player button that names itself beneath while focused, so the row stays icons only. */
@Composable
internal fun TvPlayerIconButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    checked: Boolean = false,
    size: Dp = TvPlayerButtonSize,
    showLabel: Boolean = true,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val (container, contentColor) = tvPlayerButtonColors(focused, checked)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledIconButton(
            onClick = onClick,
            shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = container, contentColor = contentColor),
            interactionSource = interactionSource,
            modifier =
                modifier
                    .focusLift(interactionSource, FocusLiftDefaults.SMALL_SCALE)
                    .size(size),
        ) {
            content()
        }
        if (showLabel) {
            Text(
                text = if (focused) label else "",
                style = MaterialTheme.typography.labelMedium,
                color = PlayerScrimContent,
                maxLines = 1,
                modifier = Modifier.padding(top = LabelGap),
            )
        }
    }
}

@Composable
internal fun TvPlayerIconButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    checked: Boolean = false,
) {
    TvPlayerIconButton(label = label, onClick = onClick, modifier = modifier, checked = checked) {
        Icon(imageVector = icon, contentDescription = label, modifier = Modifier.size(TvPlayerIconSize))
    }
}

/** Previous, play/pause and next, with play/pause the larger target the player opens on. */
@Composable
internal fun TvPlayerTransport(
    isPlaying: Boolean,
    isBuffering: Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    playPauseFocusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        TvPlayerIconButton(
            icon = Icons.Rounded.SkipPrevious,
            label = stringResource(R.string.previous),
            onClick = onPrevious,
            modifier = Modifier.padding(top = TvPlayerButtonInset),
        )
        val playPauseLabel = stringResource(if (isPlaying) R.string.pause else R.string.play)
        TvPlayerIconButton(
            label = playPauseLabel,
            onClick = onPlayPause,
            size = PlayPauseSize,
            modifier = Modifier.focusRequester(playPauseFocusRequester),
        ) {
            if (isBuffering) {
                CircularProgressIndicator(
                    color = LocalContentColor.current,
                    modifier = Modifier.size(BufferingSize),
                )
            } else {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = playPauseLabel,
                    modifier = Modifier.size(PlayPauseIconSize),
                )
            }
        }
        TvPlayerIconButton(
            icon = Icons.Rounded.SkipNext,
            label = stringResource(R.string.next),
            onClick = onNext,
            modifier = Modifier.padding(top = TvPlayerButtonInset),
        )
    }
}
