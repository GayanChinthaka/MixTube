package com.pokerlanka.mixtube.ui.screens.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.ui.components.layout.mixTubeBottomContentPadding
import com.pokerlanka.mixtube.ui.components.layout.topbar.MixTubeTopBar
import com.pokerlanka.mixtube.ui.components.shared.MixTubeMaxContentWidth

private val HorizontalPadding = 16.dp
private val TopPadding = 8.dp
private val BottomPadding = 24.dp
private val CardSpacing = 16.dp

/**
 * A new release and the path to installing it. Downloads keep going when the page is closed, so
 * reopening it shows where the download got to.
 */
@Composable
fun UpdateScreen(
    onClose: () -> Unit,
    viewModel: UpdateViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }
    val release = state.release

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
            MixTubeTopBar(
                title = stringResource(R.string.update_screen_title),
                onBack = onClose,
                actions = {
                    if (release != null) {
                        UpdateMenu(
                            enabled = state.stage !is UpdateStage.Installing,
                            onSkip = {
                                viewModel.skip()
                                onClose()
                            },
                            onOpenGitHub = { uriHandler.openUri(release.pageUrl) },
                        )
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier.widthIn(max = MixTubeMaxContentWidth).fillMaxWidth(),
                contentPadding =
                    PaddingValues(
                        start = HorizontalPadding,
                        top = TopPadding,
                        end = HorizontalPadding,
                        bottom = mixTubeBottomContentPadding(BottomPadding),
                    ),
                verticalArrangement = Arrangement.spacedBy(CardSpacing),
            ) {
                item(key = "status") {
                    if (release == null) {
                        UpdateStatusCard(
                            checking = state.loading,
                            failed = state.checkFailed,
                            onCheck = viewModel::checkForUpdates,
                        )
                    } else {
                        UpdateStatusCard(
                            release = release,
                            stage = state.stage,
                            onPrimary = {
                                if (state.stage == UpdateStage.NeedsPermission) {
                                    runCatching { context.startActivity(viewModel.installPermissionIntent()) }
                                } else {
                                    viewModel.primaryAction()
                                }
                            },
                            onSecondary = { if (state.stage is UpdateStage.Downloading) viewModel.cancelDownload() else onClose() },
                        )
                    }
                }
                state.notes?.let { notes -> item(key = "notes") { ReleaseNotesCard(notes) } }
            }
        }
    }
}

@Composable
private fun UpdateMenu(
    enabled: Boolean,
    onSkip: () -> Unit,
    onOpenGitHub: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, enabled = enabled) {
            Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more_options))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.update_skip_version)) },
                leadingIcon = { Icon(Icons.Outlined.NotificationsOff, contentDescription = null) },
                onClick = {
                    open = false
                    onSkip()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.update_open_github)) },
                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null) },
                onClick = {
                    open = false
                    onOpenGitHub()
                },
            )
        }
    }
}
