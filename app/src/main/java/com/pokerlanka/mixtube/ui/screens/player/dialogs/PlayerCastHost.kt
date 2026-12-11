package com.pokerlanka.mixtube.ui.screens.player.dialogs

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.data.model.Video
import com.pokerlanka.mixtube.ui.screens.player.CastViewModel

/**
 * The Cast device picker for [video]. Devices are searched for only while it is open. Picking one
 * sends the video there from where the phone was, and the phone's player becomes its remote.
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
            if (!castViewModel.cast(device, video)) {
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
