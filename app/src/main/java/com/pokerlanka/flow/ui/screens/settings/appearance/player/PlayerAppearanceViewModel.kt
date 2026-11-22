package com.pokerlanka.flow.ui.screens.settings.appearance.player

import dagger.hilt.android.lifecycle.HiltViewModel
import com.pokerlanka.flow.data.local.CoverShape
import com.pokerlanka.flow.data.local.DEFAULT_FULLSCREEN_SEEKBAR_PADDING_DP
import com.pokerlanka.flow.data.local.DEFAULT_PORTRAIT_SEEKBAR_PADDING_DP
import com.pokerlanka.flow.data.local.DefaultCoverShapes
import com.pokerlanka.flow.data.local.DefaultMiniBarButtons
import com.pokerlanka.flow.data.local.FullscreenSidePanelWidth
import com.pokerlanka.flow.data.local.GestureOverlayStyle
import com.pokerlanka.flow.data.local.IdleProgressBar
import com.pokerlanka.flow.data.local.LYRICS_ALIGN_CENTER
import com.pokerlanka.flow.data.local.LyricsAnimationStyle
import com.pokerlanka.flow.data.local.LyricsBackgroundStyle
import com.pokerlanka.flow.data.local.LyricsGlow
import com.pokerlanka.flow.data.local.MiniBarBackground
import com.pokerlanka.flow.data.local.MiniBarButton
import com.pokerlanka.flow.data.local.MiniBarProgress
import com.pokerlanka.flow.data.local.MiniBarSwipeAction
import com.pokerlanka.flow.data.local.MiniCoverMotion
import com.pokerlanka.flow.data.local.MiniCoverShape
import com.pokerlanka.flow.data.local.MiniCoverTap
import com.pokerlanka.flow.data.local.MiniLongPress
import com.pokerlanka.flow.data.local.MusicPlainControlColors
import com.pokerlanka.flow.data.local.MusicPlayerBackgroundStyle
import com.pokerlanka.flow.data.local.PlayerOverlayPreferences
import com.pokerlanka.flow.data.local.PlayerPreferences
import com.pokerlanka.flow.data.local.QueueSwipeAction
import com.pokerlanka.flow.data.local.ScrubPreviewStyle
import com.pokerlanka.flow.data.local.SeekbarPaddingMode
import com.pokerlanka.flow.data.local.ShortsPlayerUiMode
import com.pokerlanka.flow.ui.screens.settings.SettingsViewModel
import javax.inject.Inject

@HiltViewModel
class PlayerAppearanceViewModel
    @Inject
    constructor(
        private val preferences: PlayerPreferences,
    ) : SettingsViewModel() {
        private val overlayDefaults = PlayerOverlayPreferences()

        val portraitSeekbarMode = preferences.portraitSeekbarPaddingMode.asState(SeekbarPaddingMode.FULL_WIDTH)
        val portraitSeekbarCustom = preferences.portraitSeekbarCustomPaddingDp.asState(DEFAULT_PORTRAIT_SEEKBAR_PADDING_DP)
        val fullscreenSeekbarMode = preferences.fullscreenSeekbarPaddingMode.asState(SeekbarPaddingMode.DEFAULT)
        val fullscreenSeekbarCustom = preferences.fullscreenSeekbarCustomPaddingDp.asState(DEFAULT_FULLSCREEN_SEEKBAR_PADDING_DP)
        val idleProgressBar = preferences.idleProgressBar.asState(overlayDefaults.idleProgressBar)
        val scrubPreview = preferences.scrubPreviewStyle.asState(overlayDefaults.scrubPreviewStyle)
        val frameStepButtons = preferences.frameStepButtonsEnabled.asState(overlayDefaults.frameStepButtonsEnabled)
        val adaptivePlayerSize = preferences.adaptivePlayerSizeEnabled.asState(true)
        val playerScrollAway = preferences.playerScrollAwayEnabled.asState(false)
        val ambientMode = preferences.videoAmbientModeEnabled.asState(false)
        val ambientGlow = preferences.videoAmbientGlowEnabled.asState(false)
        val immersiveGlow = preferences.videoAmbientImmersiveEnabled.asState(false)
        val immersiveScrollDim = preferences.videoAmbientImmersiveScrollDim.asState(true)
        val glowInBatterySaver = preferences.videoAmbientGlowInBatterySaver.asState(false)
        val ambientResponsive = preferences.videoAmbientResponsive.asState(false)
        val videoArtworkColors = preferences.videoArtworkColors.asState(true)
        val groupedQualitySelector = preferences.groupedQualitySelectorEnabled.asState(false)
        val paidPromotionLabel = preferences.paidPromotionLabel.asState(false)
        val gestureOverlay = preferences.gestureOverlayStyle.asState(GestureOverlayStyle.CIRCULAR)
        val fullscreenSidePanelWidth = preferences.fullscreenSidePanelWidth.asState(FullscreenSidePanelWidth.DEFAULT)
        val fullscreenZoomToFill = preferences.fullscreenZoomToFill.asState(false)
        val shortsUiMode = preferences.shortsPlayerUiMode.asState(ShortsPlayerUiMode.DEFAULT)
        val miniPlayerScale = preferences.miniPlayerScale.asState(MiniPlayerSize.NORMAL.scale)
        val miniPlayerSkip = preferences.miniPlayerShowSkipControls.asState(false)
        val miniPlayerNextPrev = preferences.miniPlayerShowNextPrevControls.asState(false)
        val miniBarSwipeLeft = preferences.miniBarSwipeLeftAction.asState(MiniBarSwipeAction.CLOSE)
        val miniBarSwipeRight = preferences.miniBarSwipeRightAction.asState(MiniBarSwipeAction.CLOSE)

        fun setPortraitSeekbarMode(value: SeekbarPaddingMode) = write { preferences.setPortraitSeekbarPaddingMode(value) }

        fun setPortraitSeekbarCustom(value: Int) = write { preferences.setPortraitSeekbarCustomPaddingDp(value) }

        fun setFullscreenSeekbarMode(value: SeekbarPaddingMode) = write { preferences.setFullscreenSeekbarPaddingMode(value) }

        fun setFullscreenSeekbarCustom(value: Int) = write { preferences.setFullscreenSeekbarCustomPaddingDp(value) }

        fun setIdleProgressBar(value: IdleProgressBar) = write { preferences.setIdleProgressBar(value) }

        fun setScrubPreview(value: ScrubPreviewStyle) = write { preferences.setScrubPreviewStyle(value) }

        fun setFrameStepButtons(value: Boolean) = write { preferences.setFrameStepButtonsEnabled(value) }

        /** Adds or removes [shape]; the last one left can't be removed. */
        fun setAdaptivePlayerSize(value: Boolean) = write { preferences.setAdaptivePlayerSizeEnabled(value) }

        fun setPlayerScrollAway(value: Boolean) = write { preferences.setPlayerScrollAwayEnabled(value) }

        fun setAmbientMode(value: Boolean) = write { preferences.setVideoAmbientModeEnabled(value) }

        fun setAmbientGlow(value: Boolean) = write { preferences.setVideoAmbientGlowEnabled(value) }

        fun setImmersiveGlow(value: Boolean) = write { preferences.setVideoAmbientImmersiveEnabled(value) }

        fun setImmersiveScrollDim(value: Boolean) = write { preferences.setVideoAmbientImmersiveScrollDim(value) }

        fun setGlowInBatterySaver(value: Boolean) = write { preferences.setVideoAmbientGlowInBatterySaver(value) }

        fun setAmbientResponsive(value: Boolean) = write { preferences.setVideoAmbientResponsive(value) }

        fun setVideoArtworkColors(value: Boolean) = write { preferences.setVideoArtworkColors(value) }

        fun setGroupedQualitySelector(value: Boolean) = write { preferences.setGroupedQualitySelectorEnabled(value) }

        fun setPaidPromotionLabel(value: Boolean) = write { preferences.setPaidPromotionLabel(value) }

        fun setGestureOverlay(value: GestureOverlayStyle) = write { preferences.setGestureOverlayStyle(value) }

        fun setFullscreenSidePanelWidth(value: FullscreenSidePanelWidth) = write { preferences.setFullscreenSidePanelWidth(value) }

        fun setFullscreenZoomToFill(value: Boolean) = write { preferences.setFullscreenZoomToFill(value) }

        fun setShortsUiMode(value: ShortsPlayerUiMode) = write { preferences.setShortsPlayerUiMode(value) }

        fun setMiniPlayerSize(value: MiniPlayerSize) = write { preferences.setMiniPlayerScale(value.scale) }

        fun setMiniPlayerSkip(value: Boolean) = write { preferences.setMiniPlayerShowSkipControls(value) }

        fun setMiniPlayerNextPrev(value: Boolean) = write { preferences.setMiniPlayerShowNextPrevControls(value) }

        fun setMiniBarSwipeLeft(value: MiniBarSwipeAction) = write { preferences.setMiniBarSwipeLeftAction(value) }

        fun setMiniBarSwipeRight(value: MiniBarSwipeAction) = write { preferences.setMiniBarSwipeRightAction(value) }
    }

/** The three mini player sizes the setting offers, stored as the player's scale factor. */
enum class MiniPlayerSize(
    val scale: Float,
) {
    SMALL(0.35f),
    NORMAL(0.45f),
    LARGE(0.55f),
    ;

    companion object {
        fun nearest(scale: Float): MiniPlayerSize = entries.minBy { kotlin.math.abs(it.scale - scale) }
    }
}
