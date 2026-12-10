package com.pokerlanka.mixtube.ui.components.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pokerlanka.mixtube.player.quality.VideoDecoderSupport

data class MediaQualitySelectorOption<T>(
    val item: T,
    val height: Int,
    val label: String,
    val selected: Boolean,
    val supportingText: String? = null,
    val codecKey: String = "",
    val codecLabel: String = "",
    val isHdr: Boolean = false,
    val bitrate: Long = 0L,
)

@Composable
fun <T> MediaQualitySelectorContent(
    options: List<MediaQualitySelectorOption<T>>,
    groupedByResolution: Boolean,
    onOptionSelected: (T) -> Unit,
    focusSelectedOption: Boolean = false,
) {
    if (!groupedByResolution) {
        val collapsed = remember(options) { collapseQualityOptionsByResolution(options) }
        val hasSelected = collapsed.any { it.selected }
        val selectedFocusRequester = remember { FocusRequester() }
        LaunchedEffect(focusSelectedOption, hasSelected, collapsed.size) {
            if (focusSelectedOption && hasSelected) {
                withFrameNanos { }
                runCatching { selectedFocusRequester.requestFocus() }
            }
        }
        MixTubeRowGroup {
            collapsed.forEachIndexed { index, option ->
                MixTubeSelectionRow(
                    title = option.label,
                    supportingText = option.supportingText,
                    selected = option.selected,
                    shape = mixTubeRowGroupShape(index, collapsed.size),
                    onClick = { onOptionSelected(option.item) },
                    modifier = if (option.selected) Modifier.focusRequester(selectedFocusRequester) else Modifier,
                )
            }
        }
        return
    }

    val auto = options.firstOrNull { it.height == 0 }
    val resolutions =
        options
            .filter { it.height != 0 }
            .groupBy { it.height }
            .entries
            .sortedByDescending { it.key }
            .map { it.value }
    val rowCount = resolutions.size + if (auto == null) 0 else 1
    val hasSelectedAuto = auto?.selected == true
    val selectedFocusRequester = remember { FocusRequester() }
    LaunchedEffect(focusSelectedOption, hasSelectedAuto, rowCount) {
        if (focusSelectedOption && hasSelectedAuto) {
            withFrameNanos { }
            runCatching { selectedFocusRequester.requestFocus() }
        }
    }
    MixTubeRowGroup {
        if (auto != null) {
            MixTubeSelectionRow(
                title = auto.label,
                selected = auto.selected,
                shape = mixTubeRowGroupShape(0, rowCount),
                onClick = { onOptionSelected(auto.item) },
                modifier = if (auto.selected) Modifier.focusRequester(selectedFocusRequester) else Modifier,
            )
        }
        resolutions.forEachIndexed { index, group ->
            val rowIndex = index + if (auto == null) 0 else 1
            val codecOptions = group.filter { it.codecKey.isNotBlank() || it.codecLabel.isNotBlank() }
            if (codecOptions.isEmpty()) {
                val option = group.first()
                MixTubeSelectionRow(
                    title = option.label,
                    supportingText = option.supportingText,
                    selected = option.selected,
                    shape = mixTubeRowGroupShape(rowIndex, rowCount),
                    onClick = { onOptionSelected(option.item) },
                )
            } else {
                MediaQualitySelectorCodecRow(
                    qualityLabel = group.first().resolutionLabel(),
                    codecOptions = codecOptions,
                    shape = mixTubeRowGroupShape(rowIndex, rowCount),
                    onOptionSelected = onOptionSelected,
                )
            }
        }
    }
}

/**
 * Collapses multiple codec variants at the same resolution height into a single row (e.g. one
 * "1080p" row instead of separate H264, VP9 and AV1 rows), picking the most bandwidth-efficient
 * codec that this device decodes in hardware (hardware AV1 -> VP9 -> HEVC -> H264).
 */
internal fun <T> collapseQualityOptionsByResolution(
    options: List<MediaQualitySelectorOption<T>>,
    hasHardwareAv1: Boolean = VideoDecoderSupport.hasHardwareDecoder("av1"),
): List<MediaQualitySelectorOption<T>> {
    val auto = options.firstOrNull { it.height == 0 }
    val collapsed =
        options
            .filter { it.height != 0 }
            .groupBy { it.height }
            .entries
            .sortedByDescending { it.key }
            .map { (_, group) ->
                val best =
                    group.minWith(
                        compareBy<MediaQualitySelectorOption<T>> { it.isHdr }
                            .thenBy { efficiencyCodecRank(it.codecKey, hasHardwareAv1) }
                            .thenByDescending { it.bitrate },
                    )
                best.copy(
                    label = best.resolutionLabel(),
                    selected = group.any { it.selected },
                )
            }
    return if (auto != null) listOf(auto) + collapsed else collapsed
}

internal fun efficiencyCodecRank(
    codecKey: String,
    hasHardwareAv1: Boolean,
): Int =
    when (codecKey.lowercase()) {
        "av1" -> if (hasHardwareAv1) 0 else 4
        "vp9" -> 1
        "hevc" -> 2
        "h264" -> 3
        "vp8" -> 5
        "" -> 6
        else -> 7
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> MediaQualitySelectorCodecRow(
    qualityLabel: String,
    codecOptions: List<MediaQualitySelectorOption<T>>,
    shape: Shape,
    onOptionSelected: (T) -> Unit,
) {
    val rowSelected = codecOptions.any { it.selected }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = qualityLabel,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (rowSelected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (rowSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            modifier = Modifier.width(84.dp),
        )
        Spacer(Modifier.width(12.dp))
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            codecOptions.forEach { option ->
                MixTubeFilterChip(
                    label = option.codecLabel.ifBlank { option.label },
                    selected = option.selected,
                    onClick = { onOptionSelected(option.item) },
                )
            }
        }
    }
}

private fun MediaQualitySelectorOption<*>.resolutionLabel(): String =
    if (codecLabel.isNotBlank() && label.endsWith(" $codecLabel")) {
        label.removeSuffix(" $codecLabel")
    } else {
        label
    }
