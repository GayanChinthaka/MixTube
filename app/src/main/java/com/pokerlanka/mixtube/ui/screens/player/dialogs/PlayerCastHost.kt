package com.pokerlanka.mixtube.ui.screens.player.dialogs

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.data.model.Video
import com.pokerlanka.mixtube.player.EnhancedPlayerManager
import com.pokerlanka.mixtube.player.cast.CastRequest
import com.pokerlanka.mixtube.player.cast.CastSources
import com.pokerlanka.mixtube.ui.screens.player.CastViewModel

/**
 * The Cast device picker for [video]. Devices are searched for only while it is open. Picking one
 * sends the video there from where the phone was, and pauses the phone.
 */
@Composable
internal fun PlayerCastHost(
    video: Video,
    castViewModel: CastViewModel,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val devices by castViewModel.devices.collectAsStateWithLifecycle()
    val searching by castViewModel.searching.collectAsStateWithLifecycle()
    val castingTo by castViewModel.castingTo.collectAsStateWithLifecycle()

    DisposableEffect(castViewModel) {
        castViewModel.startSearch()
        onDispose { castViewModel.stopSearch() }
    }

    CastDevicePickerDialog(
        devices = devices,
        searching = searching,
        castingTo = castingTo,
        title = video.title,
        onDeviceSelected = { device ->
            val playerManager = EnhancedPlayerManager.getInstance()
            val currentPlayerUrl =
                playerManager
                    .getPlayer()
                    ?.currentMediaItem
                    ?.localConfiguration
                    ?.uri
                    ?.toString()
            val (videoOnlyStreams, muxedStreams) = playerManager.getCastVideoStreams().partition { it.isVideoOnly }
            val request =
                CastRequest(
                    title = video.title,
                    thumbnailUrl = video.thumbnailUrl.takeIf { it.isNotBlank() },
                    durationSeconds = playerManager.getDuration() / 1000,
                    positionMs = playerManager.getCurrentPosition(),
                    attempts =
                        CastSources.plan(
                            videoOnlyStreams = videoOnlyStreams,
                            audioStreams = playerManager.getCastAudioStreams(),
                            muxedStreams = muxedStreams,
                            currentPlayerUrl = currentPlayerUrl,
                        ),
                )
            if (castViewModel.cast(device, request)) {
                playerManager.pause()
            } else {
                Toast.makeText(context, R.string.cast_no_stream, Toast.LENGTH_SHORT).show()
            }
            onClose()
        },
        onStopCasting = {
            castViewModel.stop()
            onClose()
        },
        onDismiss = onClose,
    )
}
