package com.pokerlanka.mixtube.ui.screens.sync

import android.hardware.camera2.CameraManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.ui.components.layout.LocalMixTubeBottomInsets
import com.pokerlanka.mixtube.ui.components.layout.topbar.MixTubeGlobalActionsMode
import com.pokerlanka.mixtube.ui.components.layout.topbar.MixTubeTopBar
import com.pokerlanka.mixtube.ui.screens.sync.linked.LinkedDevicesSection

/**
 * Device sync: linking this device to the others on the same Wi-Fi. A device without a camera, such as a TV, types
 * the other device's code instead of scanning it.
 */
@Composable
fun SyncScreen(
    onBack: (() -> Unit)?,
    /** False on a TV, which always types the other device's code. */
    canScan: Boolean = true,
) {
    val context = LocalContext.current
    // A device can declare the camera feature with no camera plugged in, so count the cameras instead.
    val camera =
        remember(context, canScan) {
            canScan && runCatching { context.getSystemService(CameraManager::class.java).cameraIdList.isNotEmpty() }.getOrDefault(false)
        }
    Scaffold(
        // The app shell's Scaffold already pads for WindowInsets.systemBars, so both this Scaffold
        // and the bar itself must consume nothing — otherwise the status-bar inset is applied twice
        // and leaves an empty band above the title.
        contentWindowInsets = WindowInsets(0.dp),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            MixTubeTopBar(
                title = stringResource(R.string.sync_devices_title),
                onBack = onBack,
                globalActions = MixTubeGlobalActionsMode.None,
            )
        },
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp)
                    .padding(bottom = LocalMixTubeBottomInsets.current.contentBottom),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                // Capped so the page stays a readable column on tablets and unfolded devices
                // instead of stretching every card the full width of the display.
                modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                LinkedDevicesSection(camera)
            }
        }
    }
}
