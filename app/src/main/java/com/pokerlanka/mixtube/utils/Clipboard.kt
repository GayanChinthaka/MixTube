package com.pokerlanka.mixtube.utils

import android.content.ClipData
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard

suspend fun Clipboard.copyPlainText(
    label: String,
    text: String,
) {
    setClipEntry(ClipEntry(ClipData.newPlainText(label, text)))
}
