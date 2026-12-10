package com.pokerlanka.mixtube.ui.screens.settings.account

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.data.account.YouTubeAccount
import com.pokerlanka.mixtube.ui.components.settings.SettingsPage
import com.pokerlanka.mixtube.ui.components.settings.nav
import com.pokerlanka.mixtube.ui.components.settings.switch
import com.pokerlanka.mixtube.ui.components.shared.ChannelAvatarImage
import com.pokerlanka.mixtube.ui.components.shared.MixTubeConfirmDialog
import com.pokerlanka.mixtube.ui.screens.settings.index.AccountIndex

private val AvatarSize = 40.dp

/** The YouTube account MixTube is signed in with: sign in or out, Incognito, import its library, share watch history. */
@Composable
internal fun AccountSettingsScreen(
    onBack: (() -> Unit)?,
    highlight: String?,
    onSignIn: () -> Unit,
    viewModel: AccountSettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val imports by viewModel.imports.collectAsStateWithLifecycle()
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val failedText = stringResource(R.string.youtube_account_import_failed)
    LaunchedEffect(viewModel) { viewModel.importFailures.collect { snackbar.showSnackbar(failedText) } }

    SettingsPage(
        title = stringResource(R.string.youtube_account_title),
        onBack = onBack,
        highlight = highlight,
        snackbarHostState = snackbar,
    ) {
        when (val current = state) {
            AccountPageState.SignedOut -> {
                group(
                    key = "account.signed_out",
                    header = R.string.youtube_account_section,
                    footer = R.string.youtube_account_device_note,
                ) {
                    nav(AccountIndex.signIn, onClick = onSignIn, icon = Icons.Outlined.AccountCircle)
                    switch(AccountIndex.incognito, viewModel.incognito, viewModel::setIncognito, icon = Icons.Outlined.VisibilityOff)
                }
            }

            is AccountPageState.SignedIn -> {
                group(key = "account.profile", header = R.string.youtube_account_section, footer = R.string.youtube_account_device_note) {
                    row("account.profile.card") { shape -> AccountProfileRow(current.account, shape) }
                    switch(AccountIndex.incognito, viewModel.incognito, viewModel::setIncognito, icon = Icons.Outlined.VisibilityOff)
                    nav(
                        AccountIndex.signOut,
                        onClick = { confirmSignOut = true },
                        icon = Icons.AutoMirrored.Outlined.Logout,
                        showChevron = false,
                    )
                }
                group(key = "account.library", header = R.string.youtube_account_section_library) {
                    nav(
                        AccountIndex.importSubscriptions,
                        onClick = viewModel::importSubscriptions,
                        enabled = !imports.subscriptionsRunning,
                        showChevron = false,
                        icon = Icons.Outlined.Subscriptions,
                        valueText = {
                            importStatus(
                                running = imports.subscriptionsRunning,
                                added = imports.subscriptionsAdded,
                                plural = R.plurals.youtube_account_imported_subscriptions,
                            )
                        },
                    )
                    nav(
                        AccountIndex.importLikes,
                        onClick = viewModel::importLikedVideos,
                        enabled = !imports.likesRunning,
                        showChevron = false,
                        icon = Icons.Outlined.ThumbUp,
                        valueText = {
                            importStatus(
                                running = imports.likesRunning,
                                added = imports.likesAdded,
                                plural = R.plurals.youtube_account_imported_likes,
                            )
                        },
                    )
                }
                group(key = "account.history", header = R.string.youtube_account_section_history) {
                    switch(
                        AccountIndex.sendWatchHistory,
                        viewModel.sendWatchHistory,
                        viewModel::setSendWatchHistory,
                        icon = Icons.Outlined.History,
                    )
                }
            }

            // Nothing until the store is read, so a signed-in account never flashes the sign-in row.
            AccountPageState.Loading -> {}
        }
    }

    if (confirmSignOut) {
        MixTubeConfirmDialog(
            title = stringResource(R.string.youtube_account_sign_out_title),
            text = stringResource(R.string.youtube_account_sign_out_text),
            confirmLabel = stringResource(R.string.youtube_account_sign_out),
            onConfirm = {
                confirmSignOut = false
                viewModel.signOut()
            },
            onDismiss = { confirmSignOut = false },
        )
    }
}

/** While an import runs it says so; after one finished, how many it added; before, the summary. */
@Composable
private fun importStatus(
    running: Boolean,
    added: Int?,
    plural: Int,
): String? =
    when {
        running -> stringResource(R.string.youtube_account_importing)
        added != null -> pluralStringResource(plural, added, added)
        else -> null
    }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AccountProfileRow(
    account: YouTubeAccount,
    shape: Shape,
) {
    SegmentedListItem(
        verticalAlignment = Alignment.CenterVertically,
        shapes = ListItemDefaults.shapes(shape = shape),
        colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        leadingContent = {
            ChannelAvatarImage(
                url = account.avatarUrl,
                contentDescription = null,
                modifier = Modifier.size(AvatarSize).clip(CircleShape),
            )
        },
        supportingContent =
            listOfNotNull(account.email, account.channelHandle)
                .takeIf { it.isNotEmpty() }
                ?.let { lines -> { Text(lines.joinToString("\n")) } },
    ) {
        Text(account.name)
    }
}
