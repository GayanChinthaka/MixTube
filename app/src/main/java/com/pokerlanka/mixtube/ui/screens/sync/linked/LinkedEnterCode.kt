package com.pokerlanka.mixtube.ui.screens.sync.linked

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.sync2.crypto.PAIRING_CODE_DIGITS
import com.pokerlanka.mixtube.sync2.crypto.isPairingCode
import com.pokerlanka.mixtube.sync2.crypto.normalizePairingCode
import com.pokerlanka.mixtube.ui.screens.sync.SyncActionRow
import com.pokerlanka.mixtube.ui.screens.sync.SyncScanContent
import com.pokerlanka.mixtube.ui.screens.sync.SyncSection
import com.pokerlanka.mixtube.ui.screens.sync.SyncStepHeader

/** The device that reads the other's code: scans its QR code with the [camera], or types its six digits. */
@Composable
internal fun LinkedEnterCode(
    camera: Boolean,
    onScanned: (String) -> Unit,
    onTyped: (String) -> Unit,
    onBack: () -> Unit,
) {
    var typed by rememberSaveable { mutableStateOf("") }
    val code = normalizePairingCode(typed)
    val ready = isPairingCode(code)
    val field: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CodeField(typed, ready, onChange = { typed = it }, onGo = { onTyped(code) })
            SyncActionRow(
                confirmLabel = stringResource(R.string.linked_link),
                onConfirm = { onTyped(code) },
                confirmEnabled = ready,
                dismissLabel = stringResource(R.string.linked_back),
                onDismiss = onBack,
            )
        }
    }
    if (camera) {
        SyncScanContent(prompt = stringResource(R.string.linked_scan_prompt), onScanned = onScanned)
        SyncSection(stringResource(R.string.linked_type_code_instead)) { field() }
    } else {
        SyncStepHeader(
            icon = Icons.Outlined.Password,
            title = stringResource(R.string.linked_type_code_title),
            body = stringResource(R.string.linked_same_wifi),
        )
        field()
    }
}

@Composable
private fun CodeField(
    typed: String,
    ready: Boolean,
    onChange: (String) -> Unit,
    onGo: () -> Unit,
) {
    OutlinedTextField(
        value = typed,
        onValueChange = { value -> if (normalizePairingCode(value).length <= PAIRING_CODE_DIGITS) onChange(value) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.linked_code_field)) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { if (ready) onGo() }),
        singleLine = true,
    )
}
