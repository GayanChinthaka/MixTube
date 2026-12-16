package com.pokerlanka.mixtube.ui.screens.sync

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import com.pokerlanka.mixtube.R

/** The camera step: asks for the camera, then reads the other device's QR code. */
@Composable
internal fun SyncScanContent(
    prompt: String,
    onScanned: (String) -> Unit,
) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            hasPermission = granted
        }
    LaunchedEffect(Unit) {
        if (!hasPermission) launcher.launch(Manifest.permission.CAMERA)
    }

    if (hasPermission) {
        SyncStepHeader(
            icon = Icons.Outlined.QrCodeScanner,
            title = prompt,
            body = stringResource(R.string.sync_scanning_hint),
        )
        QrScannerView(
            onQrScanned = onScanned,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(MaterialTheme.shapes.extraLarge),
        )
    } else {
        SyncStepHeader(
            icon = Icons.Outlined.CameraAlt,
            title = stringResource(R.string.sync_grant_camera),
            body = stringResource(R.string.sync_camera_permission_rationale),
        )
        SyncActionRow(
            confirmLabel = stringResource(R.string.sync_grant_camera),
            onConfirm = { launcher.launch(Manifest.permission.CAMERA) },
        )
    }
}
