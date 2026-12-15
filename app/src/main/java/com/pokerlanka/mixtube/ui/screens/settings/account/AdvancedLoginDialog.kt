package com.pokerlanka.mixtube.ui.screens.settings.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.ui.components.shared.MixTubeAlertDialog

private const val TOKEN_FIELD_MAX_LINES = 12

/**
 * Signs in with a pasted cookie and tokens instead of the Google sign-in pages. [initial] fills the
 * field, so a signed-in account's tokens can be copied out too.
 */
@Composable
internal fun AdvancedLoginDialog(
    initial: AdvancedLoginTokens,
    running: Boolean,
    onSignIn: (AdvancedLoginTokens) -> Unit,
    onDismiss: () -> Unit,
    initialAccountName: String = "",
    initialAccountEmail: String = "",
    initialAccountChannelHandle: String = "",
) {
    // Held in memory only: rememberSaveable would copy the session cookie into saved instance state.
    var text by remember {
        mutableStateOf(
            initial.format(
                accountName = initialAccountName,
                accountEmail = initialAccountEmail,
                accountChannelHandle = initialAccountChannelHandle,
            ),
        )
    }
    val tokens = remember(text) { AdvancedLoginTokens.parse(text) }

    MixTubeAlertDialog(
        onDismissRequest = { if (!running) onDismiss() },
        title = { Text(stringResource(R.string.youtube_account_advanced_login)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.youtube_account_advanced_login_hint))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !running,
                    label = { Text(stringResource(R.string.youtube_account_advanced_login_field)) },
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    maxLines = TOKEN_FIELD_MAX_LINES,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { tokens?.let(onSignIn) },
                enabled = tokens != null && !running,
            ) {
                Text(
                    stringResource(
                        if (running) R.string.youtube_account_signing_in else R.string.youtube_account_sign_in_button,
                    ),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !running) { Text(stringResource(R.string.cancel)) }
        },
    )
}
