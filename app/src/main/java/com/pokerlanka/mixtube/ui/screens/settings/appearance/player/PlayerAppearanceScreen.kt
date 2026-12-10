package com.pokerlanka.mixtube.ui.screens.settings.appearance.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.data.local.DEFAULT_FULLSCREEN_SEEKBAR_PADDING_DP
import com.pokerlanka.mixtube.data.local.DEFAULT_PORTRAIT_SEEKBAR_PADDING_DP
import com.pokerlanka.mixtube.data.local.FullscreenSidePanelWidth
import com.pokerlanka.mixtube.data.local.GestureOverlayStyle
import com.pokerlanka.mixtube.data.local.IdleProgressBar
import com.pokerlanka.mixtube.data.local.MAX_FULLSCREEN_SEEKBAR_PADDING_DP
import com.pokerlanka.mixtube.data.local.MAX_PORTRAIT_SEEKBAR_PADDING_DP
import com.pokerlanka.mixtube.data.local.MiniBarSwipeAction
import com.pokerlanka.mixtube.data.local.ScrubPreviewStyle
import com.pokerlanka.mixtube.data.local.SeekbarPaddingMode
import com.pokerlanka.mixtube.data.local.ShortsPlayerUiMode
import com.pokerlanka.mixtube.data.local.resolveSeekbarHorizontalPaddingDp
import com.pokerlanka.mixtube.ui.components.settings.SettingEntry
import com.pokerlanka.mixtube.ui.components.settings.SettingsGroupScope
import com.pokerlanka.mixtube.ui.components.settings.SettingsPage
import com.pokerlanka.mixtube.ui.components.settings.SettingsPreviewSheet
import com.pokerlanka.mixtube.ui.components.settings.nav
import com.pokerlanka.mixtube.ui.components.settings.slider
import com.pokerlanka.mixtube.ui.components.settings.switch
import com.pokerlanka.mixtube.ui.components.settings.toggleGroup
import com.pokerlanka.mixtube.ui.components.shared.MixTubeToggleOption
import com.pokerlanka.mixtube.ui.components.shared.labelRes
import com.pokerlanka.mixtube.ui.screens.settings.index.PlayerAppearanceIndex
import kotlin.math.roundToInt

private const val SEEKBAR_STEP_DP = 4
private val PortraitSeekbarModes = listOf(SeekbarPaddingMode.SPACED, SeekbarPaddingMode.FULL_WIDTH, SeekbarPaddingMode.CUSTOM)
private val FullscreenSeekbarModes = listOf(SeekbarPaddingMode.FULL_WIDTH, SeekbarPaddingMode.DEFAULT, SeekbarPaddingMode.CUSTOM)

private enum class PreviewSheet {
    GESTURE,
    SWIPE_LEFT,
    SWIPE_RIGHT,
}

/**
 * How the player looks: seek bar, video player surfaces, Shorts overlay and the
 * mini player. What the players do — gestures, speeds, autoplay — lives under Player & playback.
 */
@Composable
internal fun PlayerAppearanceScreen(
    onBack: (() -> Unit)?,
    highlight: String?,
    viewModel: PlayerAppearanceViewModel = hiltViewModel(),
) {
    val portraitMode by viewModel.portraitSeekbarMode.collectAsStateWithLifecycle()
    val portraitCustom by viewModel.portraitSeekbarCustom.collectAsStateWithLifecycle()
    val fullscreenMode by viewModel.fullscreenSeekbarMode.collectAsStateWithLifecycle()
    val fullscreenCustom by viewModel.fullscreenSeekbarCustom.collectAsStateWithLifecycle()
    val idleProgressBar by viewModel.idleProgressBar.collectAsStateWithLifecycle()
    val scrubPreview by viewModel.scrubPreview.collectAsStateWithLifecycle()
    val frameStep by viewModel.frameStepButtons.collectAsStateWithLifecycle()
    val adaptiveSize by viewModel.adaptivePlayerSize.collectAsStateWithLifecycle()
    val scrollAway by viewModel.playerScrollAway.collectAsStateWithLifecycle()
    val ambientMode by viewModel.ambientMode.collectAsStateWithLifecycle()
    val ambientGlow by viewModel.ambientGlow.collectAsStateWithLifecycle()
    val immersiveGlow by viewModel.immersiveGlow.collectAsStateWithLifecycle()
    val videoArtworkColors by viewModel.videoArtworkColors.collectAsStateWithLifecycle()
    val paidPromotion by viewModel.paidPromotionLabel.collectAsStateWithLifecycle()
    val groupedQuality by viewModel.groupedQualitySelector.collectAsStateWithLifecycle()
    val gestureOverlay by viewModel.gestureOverlay.collectAsStateWithLifecycle()
    val shortsUi by viewModel.shortsUiMode.collectAsStateWithLifecycle()
    val miniPlayerScale by viewModel.miniPlayerScale.collectAsStateWithLifecycle()
    val miniPlayerSkip by viewModel.miniPlayerSkip.collectAsStateWithLifecycle()
    val miniPlayerNextPrev by viewModel.miniPlayerNextPrev.collectAsStateWithLifecycle()
    val miniBarSwipeLeft by viewModel.miniBarSwipeLeft.collectAsStateWithLifecycle()
    val miniBarSwipeRight by viewModel.miniBarSwipeRight.collectAsStateWithLifecycle()
    var sheet by rememberSaveable { mutableStateOf<PreviewSheet?>(null) }

    val portraitPadding =
        resolveSeekbarHorizontalPaddingDp(
            portraitMode,
            portraitCustom,
            DEFAULT_PORTRAIT_SEEKBAR_PADDING_DP,
            MAX_PORTRAIT_SEEKBAR_PADDING_DP,
        )
    val fullscreenPadding =
        resolveSeekbarHorizontalPaddingDp(
            fullscreenMode,
            fullscreenCustom,
            DEFAULT_FULLSCREEN_SEEKBAR_PADDING_DP,
            MAX_FULLSCREEN_SEEKBAR_PADDING_DP,
        )
    val portraitOptions = PortraitSeekbarModes.map { MixTubeToggleOption(it, stringResource(seekbarModeLabel(it))) }
    val fullscreenOptions = FullscreenSeekbarModes.map { MixTubeToggleOption(it, stringResource(seekbarModeLabel(it))) }
    val idleProgressOptions =
        listOf(
            MixTubeToggleOption(IdleProgressBar.ON_VIDEO, stringResource(R.string.player_appearance_idle_progress_on_video)),
            MixTubeToggleOption(IdleProgressBar.BELOW_VIDEO, stringResource(R.string.player_appearance_idle_progress_below)),
            MixTubeToggleOption(IdleProgressBar.OFF, stringResource(R.string.player_appearance_idle_progress_off)),
        )
    val scrubOptions =
        listOf(
            MixTubeToggleOption(ScrubPreviewStyle.STRIP, stringResource(R.string.player_appearance_scrub_preview_strip)),
            MixTubeToggleOption(ScrubPreviewStyle.FRAME, stringResource(R.string.player_appearance_scrub_preview_frame)),
        )
    val shortsOptions = ShortsPlayerUiMode.entries.map { MixTubeToggleOption(it, stringResource(shortsUiModeLabel(it))) }
    val ambientMotionOptions =
        listOf(
            MixTubeToggleOption(false, stringResource(R.string.player_settings_ambient_motion_smooth)),
            MixTubeToggleOption(true, stringResource(R.string.player_settings_ambient_motion_responsive)),
        )
    val sidePanelOptions = FullscreenSidePanelWidth.entries.map { MixTubeToggleOption(it, stringResource(sidePanelWidthLabel(it))) }
    val miniPlayerOptions = MiniPlayerSize.entries.map { MixTubeToggleOption(it, stringResource(miniPlayerSizeLabel(it))) }
    val portraitSummary = stringResource(R.string.player_fullscreen_seekbar_width_subtitle, portraitPadding)
    val fullscreenSummary = stringResource(R.string.player_fullscreen_seekbar_width_subtitle, fullscreenPadding)
    val gestureLabel = stringResource(gestureOverlayLabel(gestureOverlay))
    val swipeLeftLabel = stringResource(miniBarSwipeLeft.labelRes)
    val swipeRightLabel = stringResource(miniBarSwipeRight.labelRes)

    SettingsPage(
        title = stringResource(R.string.player_appearance_title),
        onBack = onBack,
        highlight = highlight,
    ) {
        group(key = "player_appearance.seek_bar", header = R.string.settings_section_seek_bar) {
            toggleGroup(
                PlayerAppearanceIndex.portraitWidth,
                portraitOptions,
                portraitMode,
                viewModel::setPortraitSeekbarMode,
                summary = portraitSummary,
                preview = { SeekbarWidthPreview(portraitPadding.dp) },
            )
            if (portraitMode == SeekbarPaddingMode.CUSTOM) {
                seekbarSlider(
                    PlayerAppearanceIndex.portraitCustom,
                    portraitCustom,
                    MAX_PORTRAIT_SEEKBAR_PADDING_DP,
                    viewModel::setPortraitSeekbarCustom,
                )
            }
            toggleGroup(
                PlayerAppearanceIndex.fullscreenWidth,
                fullscreenOptions,
                fullscreenMode,
                viewModel::setFullscreenSeekbarMode,
                summary = fullscreenSummary,
                preview = { SeekbarWidthPreview(fullscreenPadding.dp) },
            )
            if (fullscreenMode == SeekbarPaddingMode.CUSTOM) {
                seekbarSlider(
                    PlayerAppearanceIndex.fullscreenCustom,
                    fullscreenCustom,
                    MAX_FULLSCREEN_SEEKBAR_PADDING_DP,
                    viewModel::setFullscreenSeekbarCustom,
                )
            }
            toggleGroup(PlayerAppearanceIndex.idleProgressBar, idleProgressOptions, idleProgressBar, viewModel::setIdleProgressBar)
            toggleGroup(PlayerAppearanceIndex.scrubPreview, scrubOptions, scrubPreview, viewModel::setScrubPreview)
            switch(PlayerAppearanceIndex.frameStep, frameStep, viewModel::setFrameStepButtons)
        }
        group(key = "player_appearance.video", header = R.string.settings_section_video_player) {
            switch(PlayerAppearanceIndex.adaptiveSize, adaptiveSize, viewModel::setAdaptivePlayerSize)
            switch(PlayerAppearanceIndex.fullscreenZoomToFill, viewModel.fullscreenZoomToFill, viewModel::setFullscreenZoomToFill)
            switch(PlayerAppearanceIndex.scrollAway, scrollAway, viewModel::setPlayerScrollAway)
            switch(PlayerAppearanceIndex.ambientMode, ambientMode, viewModel::setAmbientMode)
            switch(PlayerAppearanceIndex.ambientGlow, ambientGlow, viewModel::setAmbientGlow)
            switch(PlayerAppearanceIndex.immersiveGlow, immersiveGlow, viewModel::setImmersiveGlow, enabled = ambientGlow)
            switch(
                PlayerAppearanceIndex.immersiveScrollDim,
                viewModel.immersiveScrollDim,
                viewModel::setImmersiveScrollDim,
                enabled = ambientGlow && immersiveGlow,
            )
            switch(
                PlayerAppearanceIndex.glowInBatterySaver,
                viewModel.glowInBatterySaver,
                viewModel::setGlowInBatterySaver,
                enabled = ambientGlow,
            )
            toggleGroup(
                PlayerAppearanceIndex.ambientMotion,
                ambientMotionOptions,
                viewModel.ambientResponsive,
                viewModel::setAmbientResponsive,
                enabled = ambientMode || ambientGlow,
            )
            switch(PlayerAppearanceIndex.videoArtworkColors, videoArtworkColors, viewModel::setVideoArtworkColors)
            switch(PlayerAppearanceIndex.groupedQuality, groupedQuality, viewModel::setGroupedQualitySelector)
            switch(PlayerAppearanceIndex.paidPromotion, paidPromotion, viewModel::setPaidPromotionLabel)
            nav(PlayerAppearanceIndex.gestureOverlay, value = gestureLabel, onClick = { sheet = PreviewSheet.GESTURE })
            toggleGroup(
                PlayerAppearanceIndex.sidePanelWidth,
                sidePanelOptions,
                viewModel.fullscreenSidePanelWidth,
                viewModel::setFullscreenSidePanelWidth,
            )
        }
        group(key = "player_appearance.shorts", header = R.string.content_settings_header_shorts) {
            toggleGroup(PlayerAppearanceIndex.shortsUi, shortsOptions, shortsUi, viewModel::setShortsUiMode)
        }
        group(key = "player_appearance.mini_player", header = R.string.settings_section_mini_player) {
            toggleGroup(
                PlayerAppearanceIndex.miniPlayerSize,
                miniPlayerOptions,
                MiniPlayerSize.nearest(miniPlayerScale),
                viewModel::setMiniPlayerSize,
            )
            switch(PlayerAppearanceIndex.miniPlayerSkip, miniPlayerSkip, viewModel::setMiniPlayerSkip)
            switch(PlayerAppearanceIndex.miniPlayerNextPrev, miniPlayerNextPrev, viewModel::setMiniPlayerNextPrev)
            nav(
                PlayerAppearanceIndex.miniBarSwipeLeft,
                value = swipeLeftLabel,
                onClick = { sheet = PreviewSheet.SWIPE_LEFT },
            )
            nav(
                PlayerAppearanceIndex.miniBarSwipeRight,
                value = swipeRightLabel,
                onClick = { sheet = PreviewSheet.SWIPE_RIGHT },
            )
        }
    }

    when (sheet) {
        PreviewSheet.GESTURE -> {
            SettingsPreviewSheet(
                title = stringResource(R.string.player_appearance_gesture_overlay_title),
                subtitle = stringResource(R.string.player_appearance_gesture_overlay_subtitle),
                options = GestureOverlayStyle.entries,
                selected = gestureOverlay,
                label = { stringResource(gestureOverlayLabel(it)) },
                onSelect = viewModel::setGestureOverlay,
                onDismiss = { sheet = null },
                preview = { GestureOverlayPreview(it) },
            )
        }

        PreviewSheet.SWIPE_LEFT, PreviewSheet.SWIPE_RIGHT -> {
            val left = sheet == PreviewSheet.SWIPE_LEFT
            SettingsPreviewSheet(
                title = stringResource(if (left) R.string.mini_bar_swipe_left else R.string.mini_bar_swipe_right),
                subtitle = stringResource(R.string.mini_bar_swipe_subtitle),
                options = MiniBarSwipeAction.entries,
                selected = if (left) miniBarSwipeLeft else miniBarSwipeRight,
                label = { stringResource(it.labelRes) },
                onSelect = { action -> if (left) viewModel.setMiniBarSwipeLeft(action) else viewModel.setMiniBarSwipeRight(action) },
                onDismiss = { sheet = null },
                preview = { MiniBarSwipePreview(it, towardsLeft = left) },
            )
        }

        null -> {
            Unit
        }
    }
}

private fun SettingsGroupScope.seekbarSlider(
    entry: SettingEntry,
    value: Int,
    max: Int,
    onCommit: (Int) -> Unit,
) = slider(
    entry = entry,
    value = value.toFloat(),
    onValueCommitted = { committed ->
        onCommit(((committed / SEEKBAR_STEP_DP).roundToInt() * SEEKBAR_STEP_DP).coerceIn(0, max))
    },
    valueRange = 0f..max.toFloat(),
    steps = max / SEEKBAR_STEP_DP - 1,
    valueLabel = { stringResource(R.string.player_fullscreen_seekbar_width_value, it.roundToInt()) },
)
