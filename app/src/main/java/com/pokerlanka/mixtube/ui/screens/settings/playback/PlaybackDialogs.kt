package com.pokerlanka.mixtube.ui.screens.settings.playback

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.data.local.SPEED_SWIPE_STEPS
import com.pokerlanka.mixtube.data.local.SpeedSwipeSide
import com.pokerlanka.mixtube.player.stream.CaptionTrackResolver
import com.pokerlanka.mixtube.ui.components.shared.MixTubeChoice
import com.pokerlanka.mixtube.ui.components.shared.MixTubeChoiceDialog
import com.pokerlanka.mixtube.utils.LanguageCatalog
import com.pokerlanka.mixtube.utils.formatMultiplierLabel
import kotlin.math.roundToInt

private val SliderTopPadding = 8.dp

/** Every single-choice picker Player & playback opens, all on the shared choice dialog. */
@Composable
internal fun PlaybackDialogs(
    dialog: PlaybackDialog,
    viewModel: PlaybackSettingsViewModel,
    onDismiss: () -> Unit,
) {
    when (dialog) {
        PlaybackDialog.AUTOPLAY_COUNTDOWN -> {
            val seconds by viewModel.autoplayCountdown.collectAsStateWithLifecycle()
            MixTubeChoiceDialog(
                title = stringResource(R.string.player_settings_autoplay_countdown_title),
                description = stringResource(R.string.player_settings_autoplay_countdown_dialog_body),
                options = AutoplayCountdownOptions.map { MixTubeChoice(it, countdownLabel(it)) },
                selected = seconds,
                onSelect = viewModel::setAutoplayCountdown,
                onDismiss = onDismiss,
            )
        }

        PlaybackDialog.LONG_PRESS_SPEED -> {
            val speed by viewModel.longPressSpeed.collectAsStateWithLifecycle()
            MixTubeChoiceDialog(
                title = stringResource(R.string.player_appearance_long_press_speed_title),
                options = LongPressSpeedOptions.map { MixTubeChoice(it, longPressSpeedLabel(it)) },
                selected = if (speed <= 0f) 0f else speed,
                onSelect = viewModel::setLongPressSpeed,
                onDismiss = onDismiss,
            )
        }

        PlaybackDialog.DOUBLE_TAP_SEEK -> {
            val seconds by viewModel.doubleTapSeek.collectAsStateWithLifecycle()
            MixTubeChoiceDialog(
                title = stringResource(R.string.player_settings_double_tap_seek_dialog_title),
                description = stringResource(R.string.player_settings_double_tap_seek_dialog_body),
                options = DoubleTapSeekOptions.map { MixTubeChoice(it, doubleTapSeekLabel(it)) },
                selected = seconds,
                onSelect = viewModel::setDoubleTapSeek,
                onDismiss = onDismiss,
            )
        }

        PlaybackDialog.SPEED_SWIPE_SIDE -> {
            val side by viewModel.speedSwipeSide.collectAsStateWithLifecycle()
            MixTubeChoiceDialog(
                title = stringResource(R.string.player_settings_speed_swipe),
                description = stringResource(R.string.player_settings_speed_swipe_dialog_body),
                options = SpeedSwipeSide.entries.map { MixTubeChoice(it, speedSwipeSideLabel(it)) },
                selected = side,
                onSelect = viewModel::setSpeedSwipeSide,
                onDismiss = onDismiss,
            )
        }

        PlaybackDialog.SPEED_SWIPE_STEP -> {
            val step by viewModel.speedSwipeStep.collectAsStateWithLifecycle()
            MixTubeChoiceDialog(
                title = stringResource(R.string.player_settings_speed_swipe_step),
                description = stringResource(R.string.player_settings_speed_swipe_step_dialog_body),
                options = SPEED_SWIPE_STEPS.map { MixTubeChoice(it, formatMultiplierLabel(it)) },
                selected = step,
                onSelect = viewModel::setSpeedSwipeStep,
                onDismiss = onDismiss,
            )
        }

        PlaybackDialog.SEEK_ZONE_WIDTH -> {
            val zone by viewModel.seekZone.collectAsStateWithLifecycle()
            val seconds by viewModel.doubleTapSeek.collectAsStateWithLifecycle()
            SeekZoneWidthDialog(
                selected = zone,
                stepSeconds = seconds,
                onSelect = viewModel::setSeekZone,
                onDismiss = onDismiss,
            )
        }

        PlaybackDialog.AUDIO_LANGUAGE -> {
            val code by viewModel.audioLanguage.collectAsStateWithLifecycle()
            MixTubeChoiceDialog(
                title = stringResource(R.string.player_settings_audio_language_dialog_title),
                description = stringResource(R.string.player_settings_audio_language_dialog_body),
                options =
                    listOf(
                        MixTubeChoice(
                            PlaybackSettingsViewModel.ORIGINAL_AUDIO,
                            stringResource(R.string.player_settings_audio_original),
                            stringResource(R.string.player_settings_audio_original_desc),
                        ),
                    ) + languageChoices(),
                selected = code,
                onSelect = viewModel::setAudioLanguage,
                onDismiss = onDismiss,
            )
        }

        PlaybackDialog.SUBTITLE_LANGUAGE -> {
            val code by viewModel.subtitleLanguage.collectAsStateWithLifecycle()
            MixTubeChoiceDialog(
                title = stringResource(R.string.player_settings_subtitle_language_dialog_title),
                description = stringResource(R.string.player_settings_subtitle_language_dialog_body),
                options =
                    listOf(
                        MixTubeChoice(
                            CaptionTrackResolver.NO_PREFERRED_LANGUAGE,
                            stringResource(R.string.player_settings_subtitle_language_none),
                            stringResource(R.string.player_settings_subtitle_language_none_desc),
                        ),
                    ) + languageChoices(),
                selected = code,
                onSelect = viewModel::setSubtitleLanguage,
                onDismiss = onDismiss,
            )
        }

        PlaybackDialog.SHORTS_MODE -> {
            ShortsModeDialog(viewModel = viewModel, onDismiss = onDismiss)
        }
    }
}

@Composable
private fun languageChoices(): List<MixTubeChoice<String>> =
    remember {
        LanguageCatalog.codes
            .map { code ->
                val localized = LanguageCatalog.displayName(code)
                val native = LanguageCatalog.nativeName(code)
                MixTubeChoice(code, localized, native.takeIf { it != localized })
            }.sortedBy { it.label }
    }

/**
 * Loop, advance, or advance on a timer. The timer's slider sits under the choices and only shows
 * for the timed mode; it commits when the drag ends.
 */
@Composable
private fun ShortsModeDialog(
    viewModel: PlaybackSettingsViewModel,
    onDismiss: () -> Unit,
) {
    val mode by viewModel.shortsPlaybackMode.collectAsStateWithLifecycle()
    val seconds by viewModel.shortsAutoScrollSeconds.collectAsStateWithLifecycle()
    var draft by remember(seconds) { mutableFloatStateOf(seconds.toFloat()) }
    MixTubeChoiceDialog(
        title = stringResource(R.string.player_settings_shorts_playback_mode_dialog_title),
        description = stringResource(R.string.player_settings_shorts_playback_mode_dialog_body),
        options =
            listOf(
                MixTubeChoice(ShortsPlaybackModes.LOOP, stringResource(R.string.player_settings_shorts_playback_mode_loop)),
                MixTubeChoice(ShortsPlaybackModes.AUTO_NEXT, stringResource(R.string.player_settings_shorts_playback_mode_auto_next)),
                MixTubeChoice(
                    ShortsPlaybackModes.AUTO_INTERVAL,
                    stringResource(R.string.player_settings_shorts_playback_mode_auto_interval),
                ),
            ),
        selected = mode,
        onSelect = viewModel::setShortsPlaybackMode,
        onDismiss = onDismiss,
        dismissOnSelect = false,
        footer = {
            if (mode == ShortsPlaybackModes.AUTO_INTERVAL) {
                Column(Modifier.padding(top = SliderTopPadding)) {
                    Text(
                        text =
                            pluralStringResource(
                                R.plurals.player_settings_shorts_auto_scroll_seconds_template,
                                draft.roundToInt(),
                                draft.roundToInt(),
                            ),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Slider(
                        value = draft,
                        onValueChange = { draft = it },
                        onValueChangeFinished = { viewModel.setShortsAutoScrollSeconds(draft.roundToInt()) },
                        valueRange = SHORTS_AUTO_SCROLL_MIN.toFloat()..SHORTS_AUTO_SCROLL_MAX.toFloat(),
                        steps = SHORTS_AUTO_SCROLL_MAX - SHORTS_AUTO_SCROLL_MIN - 1,
                    )
                }
            }
        },
    )
}
