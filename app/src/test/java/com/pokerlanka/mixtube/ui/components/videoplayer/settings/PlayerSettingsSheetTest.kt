package com.pokerlanka.mixtube.ui.components.videoplayer.settings

import android.app.Application
import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.player.state.EnhancedPlayerState
import com.pokerlanka.mixtube.player.state.QualityOption
import com.pokerlanka.mixtube.ui.components.shared.MediaQualitySelectorOption
import com.pokerlanka.mixtube.ui.components.shared.collapseQualityOptionsByResolution
import com.pokerlanka.mixtube.ui.components.videoplayer.subtitle.SubtitleStyle
import com.pokerlanka.mixtube.ui.screens.player.FIXTURE_QUALITY_720
import com.pokerlanka.mixtube.ui.screens.player.FIXTURE_QUALITY_AUTO
import com.pokerlanka.mixtube.ui.screens.player.fakePlayerState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Pins what each [SettingsMenuDialog] page renders and which callback each row fires, so the
 * settings sheet can be moved onto the shared sheet primitive without changing its contents.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp")
class PlayerSettingsSheetTest {
    @get:Rule
    val rule = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private fun string(id: Int) = context.getString(id)

    private fun speedLabel(value: String) = context.getString(R.string.playback_speed_multiplier, value)

    private fun hasRole(role: Role) = SemanticsMatcher.expectValue(SemanticsProperties.Role, role)

    private class Callbacks {
        var dismissed = false
        var quality: QualityOption? = null
        var audioTrack: Int? = null
        var speed: Float? = null
        var subtitlesDisabled = false
        var sleepTimer = false
        var cast = false
    }

    private fun setMenu(
        initialPage: PlayerSettingsPage = PlayerSettingsPage.Main,
        playerState: EnhancedPlayerState = fakePlayerState(),
        subtitlesEnabled: Boolean = false,
        enableVerticalDismiss: Boolean = true,
        isTvMode: Boolean = false,
    ): Callbacks {
        val callbacks = Callbacks()
        rule.setContent {
            if (isTvMode) {
                val inputMode = LocalInputModeManager.current
                SideEffect { inputMode.requestInputMode(InputMode.Keyboard) }
            }
            MaterialTheme {
                SettingsMenuDialog(
                    playerState = playerState,
                    autoplayEnabled = true,
                    subtitlesEnabled = subtitlesEnabled,
                    onDismiss = { callbacks.dismissed = true },
                    initialPage = initialPage,
                    onQualitySelected = { callbacks.quality = it },
                    onAudioTrackSelected = { callbacks.audioTrack = it },
                    onSpeedSelected = { callbacks.speed = it },
                    onDisableSubtitles = { callbacks.subtitlesDisabled = true },
                    onAutoplayToggle = {},
                    onSkipSilenceToggle = {},
                    onVolumeNormalizationToggle = {},
                    subtitleStyle = SubtitleStyle(),
                    onSubtitleStyleChange = {},
                    onLoopToggle = {},
                    onCastClick = { callbacks.cast = true },
                    onSleepTimerClick = { callbacks.sleepTimer = true },
                    enableVerticalDismiss = enableVerticalDismiss,
                    isTvMode = isTvMode,
                )
            }
        }
        rule.waitForIdle()
        return callbacks
    }

    @Test
    fun mainPageRendersEverySectionAndRow() {
        setMenu()

        rule.onNodeWithText(string(R.string.player_settings)).assertIsDisplayed()
        listOf(
            R.string.video,
            R.string.quality,
            R.string.playback_speed,
            R.string.audio_settings_title,
            R.string.audio_track,
            R.string.captions,
            R.string.filter_subtitles,
            R.string.subtitle_style,
            R.string.player_settings_overlay_controls,
            R.string.cast_to_tv,
            R.string.pip_mode,
            R.string.sleep_timer,
            R.string.loop_video,
            R.string.autoplay_next,
            R.string.audio_effects,
            R.string.equalizer,
            R.string.player_settings_skip_silence,
            R.string.player_settings_normalize_volume,
            R.string.player_settings_display,
            R.string.player_settings_ambient_mode,
        ).forEach { id -> rule.onNodeWithText(string(id)).assertExists() }
    }

    @Test
    fun mainPageShowsThePlaybackHeaderOnce() {
        setMenu()

        // The speed row and the loop/autoplay toggles used to sit under two separate headers with
        // the same title; they are one group now.
        rule.onAllNodesWithText(string(R.string.playback_header)).assertCountEquals(1)
    }

    @Test
    fun qualityPageListsOptionsAndReportsTheTappedOne() {
        val callbacks = setMenu(initialPage = PlayerSettingsPage.Quality)

        rule.onNodeWithText(string(R.string.video_quality_title)).assertIsDisplayed()
        rule.onNodeWithText(string(R.string.quality_auto)).assertExists()
        rule.onNodeWithText("1080p").assertExists()

        rule.onNodeWithText("720p").performScrollTo().performClick()
        rule.waitForIdle()

        assertThat(callbacks.quality).isEqualTo(FIXTURE_QUALITY_720)
        assertThat(callbacks.dismissed).isTrue()
    }

    @Test
    fun audioPageListsTracksAndReportsTheTappedIndex() {
        val callbacks = setMenu(initialPage = PlayerSettingsPage.Audio)

        rule.onNodeWithText(string(R.string.audio_track)).assertIsDisplayed()
        rule.onNodeWithText("English").assertExists()

        rule.onNodeWithText("Deutsch").performScrollTo().performClick()
        rule.waitForIdle()

        assertThat(callbacks.audioTrack).isEqualTo(1)
    }

    @Test
    fun speedPageListsPresetsAndReportsTheTappedSpeed() {
        val callbacks = setMenu(initialPage = PlayerSettingsPage.Speed)

        rule.onNodeWithText(string(R.string.playback_speed)).assertIsDisplayed()
        rule.onNodeWithText(string(R.string.normal)).assertExists()

        // The speed rows now render through the shared `playback_speed_multiplier` resource, so the
        // label carries a multiplication sign rather than the literal "x" the page used to build.
        rule.onNodeWithText(speedLabel("1.5")).performScrollTo().performClick()
        rule.waitForIdle()

        assertThat(callbacks.speed).isEqualTo(1.5f)
        assertThat(callbacks.dismissed).isTrue()
    }

    @Test
    fun speedRowsAreRadioButtonsAndTheCurrentSpeedIsSelected() {
        setMenu(initialPage = PlayerSettingsPage.Speed)

        rule
            .onNode(hasText(speedLabel("1.5")) and hasRole(Role.RadioButton))
            .assertIsNotSelected()
        rule
            .onNode(hasText(string(R.string.normal)) and hasRole(Role.RadioButton))
            .assertIsSelected()
    }

    @Test
    fun qualityRowsAreRadioButtons() {
        setMenu(initialPage = PlayerSettingsPage.Quality)

        rule.onNode(hasText("720p") and hasRole(Role.RadioButton)).assertExists()
    }

    @Test
    fun mainPageTogglesAreSwitchesThatReportTheirState() {
        setMenu()

        rule
            .onNode(hasText(string(R.string.loop_video)) and hasRole(Role.Switch))
            .performScrollTo()
            .assertIsOff()
    }

    @Test
    fun autoplayToggleIsDisabledWhileLooping() {
        setMenu(playerState = fakePlayerState().copy(isLooping = true))

        rule
            .onNode(hasText(string(R.string.autoplay_next)) and hasRole(Role.Switch))
            .performScrollTo()
            .assertIsNotEnabled()
    }

    @Test
    fun subtitlesPageOffRowDisablesSubtitles() {
        val callbacks = setMenu(initialPage = PlayerSettingsPage.Subtitles, subtitlesEnabled = true)

        rule.onNodeWithText(string(R.string.filter_subtitles)).assertIsDisplayed()
        rule.onNodeWithText("English").assertExists()

        rule.onNodeWithText(string(R.string.off)).performScrollTo().performClick()
        rule.waitForIdle()

        assertThat(callbacks.subtitlesDisabled).isTrue()
        assertThat(callbacks.dismissed).isTrue()
    }

    @Test
    fun sleepTimerRowFiresAfterTheSheetDismisses() {
        val callbacks = setMenu()

        rule.onNodeWithText(string(R.string.sleep_timer)).performScrollTo().performClick()
        rule.waitForIdle()

        assertThat(callbacks.sleepTimer).isTrue()
        assertThat(callbacks.dismissed).isTrue()
    }

    @Test
    fun castRowFiresAfterTheSheetDismisses() {
        val callbacks = setMenu()

        rule.onNodeWithText(string(R.string.cast_to_tv)).performScrollTo().performClick()
        rule.waitForIdle()

        assertThat(callbacks.cast).isTrue()
        assertThat(callbacks.dismissed).isTrue()
    }

    @Test
    fun sleepTimerRowInAPanelHostFiresWithoutDismissing() {
        val callbacks = setMenu(enableVerticalDismiss = false)

        rule.onNodeWithText(string(R.string.sleep_timer)).performScrollTo().performClick()
        rule.waitForIdle()

        assertThat(callbacks.sleepTimer).isTrue()
        assertThat(callbacks.dismissed).isFalse()
    }

    @Test
    fun subtitleStyleOpensAsAPageAndBackReturnsToMain() {
        val callbacks = setMenu()

        rule.onNodeWithText(string(R.string.subtitle_style)).performScrollTo().performClick()
        rule.waitForIdle()

        rule.onNodeWithText(string(R.string.subtitle_customization_title)).assertExists()
        assertThat(callbacks.dismissed).isFalse()

        rule.onNodeWithContentDescription(string(R.string.back)).performClick()
        rule.waitForIdle()

        rule.onNodeWithText(string(R.string.player_settings)).assertIsDisplayed()
    }

    @Test
    fun subtitleStyleFromTheSubtitlesPageReturnsToTheSubtitlesPage() {
        setMenu(initialPage = PlayerSettingsPage.Subtitles, subtitlesEnabled = true)

        rule.onNodeWithText(string(R.string.subtitle_style)).performScrollTo().performClick()
        rule.waitForIdle()

        rule.onNodeWithText(string(R.string.subtitle_customization_title)).assertExists()

        rule.onNodeWithContentDescription(string(R.string.back)).performClick()
        rule.waitForIdle()

        rule.onNodeWithText(string(R.string.filter_subtitles)).assertIsDisplayed()
    }

    @Test
    fun closeButtonDismissesAfterTheExitAnimation() {
        val callbacks = setMenu()

        rule.onNodeWithContentDescription(string(R.string.close)).performClick()
        rule.waitForIdle()

        assertThat(callbacks.dismissed).isTrue()
    }

    @Test
    fun tvModeHidesAudioTrackCastToTvAndPipRows() {
        setMenu(enableVerticalDismiss = false, isTvMode = true)

        rule.onNodeWithText(string(R.string.audio_track)).assertDoesNotExist()
        rule.onNodeWithText(string(R.string.cast_to_tv)).assertDoesNotExist()
        rule.onNodeWithText(string(R.string.pip_mode)).assertDoesNotExist()
        rule.onNodeWithText(string(R.string.sleep_timer)).assertExists()
    }

    @Test
    fun tvModeQualityPageFocusesSelectedResolution() {
        setMenu(
            initialPage = PlayerSettingsPage.Quality,
            playerState =
                fakePlayerState(currentQuality = 720).copy(
                    currentQualityKey = FIXTURE_QUALITY_720.streamKey,
                ),
            enableVerticalDismiss = false,
            isTvMode = true,
        )

        rule.onNode(hasText("720p") and hasRole(Role.RadioButton)).assertIsFocused()
    }

    @Test
    fun tvModeSpeedPageFocusesSelectedSpeed() {
        setMenu(
            initialPage = PlayerSettingsPage.Speed,
            playerState = fakePlayerState(playbackSpeed = 1.5f),
            enableVerticalDismiss = false,
            isTvMode = true,
        )

        rule.onNode(hasText(speedLabel("1.5")) and hasRole(Role.RadioButton)).assertIsFocused()
    }

    @Test
    fun qualityPageCollapsesMultipleCodecsToOneRowPerResolution() {
        val h264 = QualityOption(1080, "1080p H264", 4_500_000L, "h264", "1080_h264")
        val vp9 = QualityOption(1080, "1080p60 VP9", 3_800_000L, "vp9", "1080_vp9")
        val av1 = QualityOption(1080, "1080p AV1", 3_000_000L, "av1", "1080_av1")

        setMenu(
            initialPage = PlayerSettingsPage.Quality,
            playerState =
                fakePlayerState(
                    currentQuality = 1080,
                    availableQualities = listOf(FIXTURE_QUALITY_AUTO, h264, vp9, av1, FIXTURE_QUALITY_720),
                ).copy(currentQualityKey = h264.streamKey),
        )

        rule.onNodeWithText("1080p H264").assertDoesNotExist()
        rule.onNodeWithText("1080p AV1").assertDoesNotExist()
        rule.onNodeWithText("1080p60").assertExists()
        rule.onNode(hasText("1080p60") and hasRole(Role.RadioButton)).assertIsSelected()
    }

    @Test
    fun collapsingCodecsPrefersHardwareAv1OverVp9AndFallsBackToVp9WithoutHardwareAv1() {
        val options =
            listOf(
                MediaQualitySelectorOption("auto", 0, "Auto", selected = false),
                MediaQualitySelectorOption(
                    "h264",
                    1080,
                    "1080p H264",
                    selected = false,
                    codecKey = "h264",
                    codecLabel = "H264",
                    bitrate = 4_500_000L,
                ),
                MediaQualitySelectorOption(
                    "vp9",
                    1080,
                    "1080p VP9",
                    selected = false,
                    codecKey = "vp9",
                    codecLabel = "VP9",
                    bitrate = 3_800_000L,
                ),
                MediaQualitySelectorOption(
                    "av1",
                    1080,
                    "1080p AV1",
                    selected = true,
                    codecKey = "av1",
                    codecLabel = "AV1",
                    bitrate = 3_000_000L,
                ),
            )

        val withHwAv1 = collapseQualityOptionsByResolution(options, hasHardwareAv1 = true)
        assertThat(withHwAv1.map { it.label }).containsExactly("Auto", "1080p").inOrder()
        assertThat(withHwAv1[1].item).isEqualTo("av1")
        assertThat(withHwAv1[1].selected).isTrue()

        val withoutHwAv1 = collapseQualityOptionsByResolution(options, hasHardwareAv1 = false)
        assertThat(withoutHwAv1[1].item).isEqualTo("vp9")
        assertThat(withoutHwAv1[1].selected).isTrue()
    }
}
