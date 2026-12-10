package com.pokerlanka.mixtube.ui.screens.playon

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.SpeakerGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.sync2.live.LiveMessage
import com.pokerlanka.mixtube.ui.components.shared.MediaPlaybackControls
import com.pokerlanka.mixtube.ui.components.shared.MediaSeekBar
import com.pokerlanka.mixtube.ui.components.shared.MixTubeEmptyState
import com.pokerlanka.mixtube.ui.components.shared.deviceKindIcon
import com.pokerlanka.mixtube.utils.formatDuration
import kotlinx.coroutines.delay

private val CardPadding = 16.dp
private val ArtHeight = 72.dp
private val PlaceIconSize = 18.dp
private const val POSITION_TICK_MS = 1_000L

/**
 * What plays on the active device: where it plays, its art, title and artist, the seek bar when
 * duration is known, the transport controls and the device's volume. [buffering] spins play/pause
 * while a handoff is on its way.
 */
@Composable
internal fun PlayOnNowCard(
    session: PlayOnSession,
    buffering: Boolean,
    onControl: (cmd: String, pos: Long?, vol: Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val now = session.now
    val playing = now.state == LiveMessage.PLAYING
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = modifier,
    ) {
        Column(Modifier.padding(CardPadding), verticalArrangement = Arrangement.spacedBy(CardPadding)) {
            SessionPlace(session.device, playing)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(CardPadding)) {
                SessionArtwork(now, MaterialTheme.shapes.medium, Modifier.height(ArtHeight), byHeight = true)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        now.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (now.by.isNotEmpty()) {
                        Text(
                            now.by,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (now.dur > 0L) {
                RemoteSeekSection(
                    session = session,
                    playing = playing,
                    onSeek = { targetMs -> onControl("seek", targetMs, null) },
                )
            }
            MediaPlaybackControls(
                isPlaying = playing,
                isBuffering = buffering,
                onPreviousClick = { onControl("previous", null, null) },
                onPlayPauseToggle = { onControl(if (playing) "pause" else "play", null, null) },
                onNextClick = { onControl("next", null, null) },
            )
            VolumeBar(session.device.did, now.vol) { onControl("volume", null, it) }
        }
    }
}

@Composable
private fun RemoteSeekSection(
    session: PlayOnSession,
    playing: Boolean,
    onSeek: (Long) -> Unit,
) {
    val durationMs = session.now.dur.coerceAtLeast(1L)
    val lifecycleOwner = LocalLifecycleOwner.current
    var clockMs by remember(session.device.did, session.now.video, session.now.pos, session.nowAt, playing) {
        mutableLongStateOf(System.currentTimeMillis())
    }
    var draggingFraction by remember(session.device.did, session.now.video) {
        mutableStateOf<Float?>(null)
    }

    LaunchedEffect(session.device.did, session.now.video, playing, draggingFraction != null, lifecycleOwner) {
        if (!playing || draggingFraction != null) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(POSITION_TICK_MS)
                clockMs = System.currentTimeMillis()
            }
        }
    }

    val livePositionMs = session.estimatedPositionAt(clockMs)
    val displayedPositionMs =
        draggingFraction?.let { (it * durationMs).toLong().coerceIn(0L, durationMs) } ?: livePositionMs

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        MediaSeekBar(
            value = {
                draggingFraction ?: (livePositionMs.toFloat() / durationMs).coerceIn(0f, 1f)
            },
            onValueChange = { fraction -> draggingFraction = fraction.coerceIn(0f, 1f) },
            onValueChangeFinished = {
                val targetMs =
                    ((draggingFraction ?: 0f) * durationMs).toLong().coerceIn(0L, durationMs)
                draggingFraction = null
                onSeek(targetMs)
            },
            duration = durationMs,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatDuration((displayedPositionMs / 1_000L).toInt().coerceAtLeast(0)),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = formatDuration((durationMs / 1_000L).toInt().coerceAtLeast(0)),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** "Playing on" or "Paused on" the session's device, behind its icon. */
@Composable
private fun SessionPlace(
    device: PlayOnDevice,
    playing: Boolean,
) {
    val text =
        when {
            device.thisDevice && playing -> stringResource(R.string.play_on_playing_here)
            device.thisDevice -> stringResource(R.string.play_on_paused_here)
            playing -> stringResource(R.string.play_on_playing_on, device.name)
            else -> stringResource(R.string.play_on_paused_on, device.name)
        }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(
            deviceKindIcon(device.kind),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(PlaceIconSize),
        )
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The device's volume; it follows the device unless being dragged. */
@Composable
private fun VolumeBar(
    did: String,
    volume: Int,
    onChange: (Int) -> Unit,
) {
    var dragging by remember(did) { mutableStateOf(false) }
    var dragged by remember(did) { mutableFloatStateOf(volume / 100f) }
    val description = stringResource(R.string.play_on_volume)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(
            Icons.AutoMirrored.Rounded.VolumeDown,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Slider(
            value = if (dragging) dragged else volume / 100f,
            onValueChange = {
                dragging = true
                dragged = it
            },
            onValueChangeFinished = {
                dragging = false
                onChange((dragged * 100).toInt())
            },
            valueRange = 0f..1f,
            modifier = Modifier.weight(1f).semantics { contentDescription = description },
        )
        Icon(
            Icons.AutoMirrored.Rounded.VolumeUp,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** The card's place when nothing plays on any device. */
@Composable
internal fun PlayOnNothingCard(modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = modifier,
    ) {
        MixTubeEmptyState(
            title = stringResource(R.string.play_on_nothing),
            subtitle = stringResource(R.string.play_on_nothing_hint),
            icon = Icons.Outlined.SpeakerGroup,
        )
    }
}

/** "This phone" and the like for this device, its own name for another one. */
@Composable
internal fun deviceName(device: PlayOnDevice): String {
    if (!device.thisDevice) return device.name
    return stringResource(
        when (device.kind) {
            "tv" -> R.string.play_on_this_tv
            "tablet" -> R.string.play_on_this_tablet
            else -> R.string.play_on_this_phone
        },
    )
}
