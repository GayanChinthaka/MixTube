package com.pokerlanka.mixtube.ui.components.videoplayer.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.data.local.SPHERICAL_DRAG_SPEEDS
import com.pokerlanka.mixtube.player.AudioTrackOption
import com.pokerlanka.mixtube.player.QualityOption
import com.pokerlanka.mixtube.player.SubtitleOption
import com.pokerlanka.mixtube.player.state.SubtitleOrigin
import com.pokerlanka.mixtube.player.stream.VideoCodecUtils
import com.pokerlanka.mixtube.ui.components.shared.MediaAudioTrackRow
import com.pokerlanka.mixtube.ui.components.shared.MediaPlaybackSpeedPicker
import com.pokerlanka.mixtube.ui.components.shared.MediaQualitySelectorContent
import com.pokerlanka.mixtube.ui.components.shared.MediaQualitySelectorOption
import com.pokerlanka.mixtube.ui.components.shared.MixTubeNavRow
import com.pokerlanka.mixtube.ui.components.shared.MixTubeRowGroup
import com.pokerlanka.mixtube.ui.components.shared.MixTubeSelectionRow
import com.pokerlanka.mixtube.ui.components.shared.audioTrackFallbackLabel
import com.pokerlanka.mixtube.ui.components.shared.mixTubeRowGroupShape
import com.pokerlanka.mixtube.ui.components.shared.playbackSpeedLabel

@Composable
internal fun PlayerSettingsQualityPage(
    availableQualities: List<QualityOption>,
    currentQuality: Int,
    currentQualityKey: String?,
    useGroupedQualitySelector: Boolean,
    onQualitySelected: (QualityOption) -> Unit,
    focusSelectedOption: Boolean = false,
) {
    val autoLabel = stringResource(R.string.quality_auto)
    val hdrLabel = stringResource(R.string.download_quality_hdr)
    val selectorOptions =
        availableQualities.map { quality ->
            MediaQualitySelectorOption(
                item = quality,
                height = quality.height,
                label = if (quality.height == 0) autoLabel else quality.displayLabel().withHdr(quality, hdrLabel),
                codecKey = quality.codecKey,
                codecLabel =
                    quality.codecKey
                        .takeIf { it.isNotBlank() }
                        ?.let(VideoCodecUtils::codecLabelFromKey)
                        ?.withHdr(quality, hdrLabel)
                        .orEmpty(),
                selected = quality.isSelected(currentQuality, currentQualityKey),
                isHdr = quality.isHdr,
                bitrate = quality.bitrate,
            )
        }

    MediaQualitySelectorContent(
        options = selectorOptions,
        groupedByResolution = useGroupedQualitySelector,
        onOptionSelected = onQualitySelected,
        focusSelectedOption = focusSelectedOption,
    )
}

private fun QualityOption.displayLabel(): String = label.takeIf { it.isNotBlank() } ?: "${height}p"

private fun String.withHdr(
    quality: QualityOption,
    hdrLabel: String,
): String = if (quality.isHdr) "$this $hdrLabel" else this

private fun QualityOption.isSelected(
    currentQuality: Int,
    currentQualityKey: String?,
): Boolean =
    if (height == 0) {
        currentQuality == 0
    } else {
        streamKey != null && streamKey == currentQualityKey
    }

@Composable
internal fun PlayerSettingsSpeedPage(
    currentSpeed: Float,
    onSpeedSelected: (Float) -> Unit,
    onSpeedSelectionFinished: () -> Unit,
    focusSelectedOption: Boolean = false,
) {
    val context = LocalContext.current
    val playerPrefs =
        remember {
            com.pokerlanka.mixtube.data.local
                .PlayerPreferences(context)
        }
    val customSpeedsEnabled by playerPrefs.customSpeedsEnabled.collectAsState(initial = false)
    val customSpeedPresetsRaw by playerPrefs.customSpeedPresets.collectAsState(initial = "")
    val speedSliderEnabled by playerPrefs.speedSliderEnabled.collectAsState(initial = false)

    MediaPlaybackSpeedPicker(
        currentSpeed = currentSpeed,
        sliderEnabled = speedSliderEnabled,
        customSpeedsEnabled = customSpeedsEnabled,
        customSpeedPresetsRaw = customSpeedPresetsRaw,
        onSpeedSelected = onSpeedSelected,
        onSpeedRowSelected = { onSpeedSelectionFinished() },
        focusSelectedOption = focusSelectedOption,
    )
}

@Composable
internal fun PlayerSettingsSphericalDragSpeedPage(
    currentSpeed: Float,
    onSpeedSelected: (Float) -> Unit,
    focusSelectedOption: Boolean = false,
) {
    val hasSelected = SPHERICAL_DRAG_SPEEDS.any { it == currentSpeed }
    val selectedFocusRequester = remember { FocusRequester() }
    LaunchedEffect(focusSelectedOption, hasSelected) {
        if (focusSelectedOption && hasSelected) {
            withFrameNanos { }
            runCatching { selectedFocusRequester.requestFocus() }
        }
    }
    MixTubeRowGroup {
        SPHERICAL_DRAG_SPEEDS.forEachIndexed { index, speed ->
            val selected = speed == currentSpeed
            MixTubeSelectionRow(
                title = playbackSpeedLabel(speed),
                selected = selected,
                shape = mixTubeRowGroupShape(index, SPHERICAL_DRAG_SPEEDS.size),
                onClick = { onSpeedSelected(speed) },
                modifier = if (selected) Modifier.focusRequester(selectedFocusRequester) else Modifier,
            )
        }
    }
}

@Composable
internal fun PlayerSettingsAudioPage(
    availableAudioTracks: List<AudioTrackOption>,
    currentAudioTrack: Int,
    onTrackSelected: (Int) -> Unit,
    focusSelectedOption: Boolean = false,
) {
    val hasSelected = currentAudioTrack in availableAudioTracks.indices
    val selectedFocusRequester = remember { FocusRequester() }
    LaunchedEffect(focusSelectedOption, hasSelected, availableAudioTracks.size) {
        if (focusSelectedOption && hasSelected) {
            withFrameNanos { }
            runCatching { selectedFocusRequester.requestFocus() }
        }
    }
    MixTubeRowGroup {
        availableAudioTracks.forEachIndexed { index, track ->
            val selected = index == currentAudioTrack
            MediaAudioTrackRow(
                label = audioTrackDisplayLabel(track, index),
                supportingText = track.language.takeIf { it.isNotBlank() },
                selected = selected,
                shape = mixTubeRowGroupShape(index, availableAudioTracks.size),
                onClick = { onTrackSelected(index) },
                modifier = if (selected) Modifier.focusRequester(selectedFocusRequester) else Modifier,
            )
        }
    }
}

@Composable
internal fun PlayerSettingsSubtitlesPage(
    availableSubtitles: List<SubtitleOption>,
    selectedSubtitleUrl: String?,
    subtitlesEnabled: Boolean,
    onSubtitleSelected: (Int) -> Unit,
    onDisableSubtitles: () -> Unit,
    onShowStyleCustomizer: () -> Unit,
    onAddSubtitleFile: (() -> Unit)? = null,
    subtitleOffsetMs: Long = 0L,
    onSubtitleOffsetChange: ((Long) -> Unit)? = null,
    focusSelectedOption: Boolean = false,
) {
    val rowCount = availableSubtitles.size + 1
    val selectedFocusRequester = remember { FocusRequester() }
    val hasSelected = !subtitlesEnabled || availableSubtitles.any { it.url == selectedSubtitleUrl }
    LaunchedEffect(focusSelectedOption, hasSelected, rowCount) {
        if (focusSelectedOption && hasSelected) {
            withFrameNanos { }
            runCatching { selectedFocusRequester.requestFocus() }
        }
    }
    MixTubeRowGroup {
        MixTubeSelectionRow(
            title = stringResource(R.string.off),
            selected = !subtitlesEnabled,
            shape = mixTubeRowGroupShape(0, rowCount),
            onClick = onDisableSubtitles,
            modifier = if (!subtitlesEnabled) Modifier.focusRequester(selectedFocusRequester) else Modifier,
        )
        availableSubtitles.forEachIndexed { index, subtitle ->
            val selected = subtitle.url == selectedSubtitleUrl && subtitlesEnabled
            MixTubeSelectionRow(
                title = subtitleRowTitle(subtitle, index),
                supportingText =
                    when (subtitle.origin) {
                        SubtitleOrigin.FILE -> {
                            subtitle.detail?.takeIf { it != subtitle.label }
                                ?: stringResource(R.string.subtitle_origin_file)
                        }

                        SubtitleOrigin.EMBEDDED -> {
                            stringResource(R.string.subtitle_origin_embedded)
                        }

                        SubtitleOrigin.ONLINE -> {
                            subtitle.language.takeIf { it.isNotBlank() }
                        }
                    },
                selected = selected,
                shape = mixTubeRowGroupShape(index + 1, rowCount),
                onClick = { onSubtitleSelected(index) },
                modifier = if (selected) Modifier.focusRequester(selectedFocusRequester) else Modifier,
            )
        }
    }
    if (onSubtitleOffsetChange != null && subtitlesEnabled) {
        Spacer(modifier = Modifier.height(SubtitleStyleRowSpacing))
        SubtitleTimingCard(offsetMs = subtitleOffsetMs, onOffsetChange = onSubtitleOffsetChange)
    }
    Spacer(modifier = Modifier.height(SubtitleStyleRowSpacing))
    val navRows = if (onAddSubtitleFile != null) 2 else 1
    MixTubeRowGroup {
        if (onAddSubtitleFile != null) {
            MixTubeNavRow(
                title = stringResource(R.string.subtitle_add_file),
                leadingIcon = Icons.Filled.FileOpen,
                shape = mixTubeRowGroupShape(0, navRows),
                onClick = onAddSubtitleFile,
            )
        }
        MixTubeNavRow(
            title = stringResource(R.string.subtitle_style),
            leadingIcon = Icons.Filled.Tune,
            shape = mixTubeRowGroupShape(navRows - 1, navRows),
            onClick = onShowStyleCustomizer,
        )
    }
}

/** The track's name, with what kind of track it is when that is not a plain authored one. */
@Composable
private fun subtitleRowTitle(
    subtitle: SubtitleOption,
    index: Int,
): String {
    val name = subtitle.label.ifBlank { stringResource(R.string.subtitle_track_number, index + 1) }
    val kind =
        when {
            subtitle.isTranslated -> stringResource(R.string.subtitle_translated)
            subtitle.isAutoGenerated -> stringResource(R.string.quality_auto)
            subtitle.isForced -> stringResource(R.string.subtitle_forced)
            else -> return name
        }
    return stringResource(R.string.subtitle_auto_generated_template, name, kind)
}

private val SubtitleStyleRowSpacing = 12.dp

@Composable
internal fun audioTrackDisplayLabel(
    track: AudioTrackOption?,
    fallbackIndex: Int,
): String = track?.label?.takeIf { it.isNotBlank() } ?: audioTrackFallbackLabel(fallbackIndex)
