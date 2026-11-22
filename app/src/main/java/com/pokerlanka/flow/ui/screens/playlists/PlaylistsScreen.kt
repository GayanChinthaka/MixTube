package com.pokerlanka.flow.ui.screens.playlists

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokerlanka.flow.R
import com.pokerlanka.flow.data.backup.ExportKind
import com.pokerlanka.flow.data.model.PlaylistInfo
import com.pokerlanka.flow.data.playlist.PlaylistImport
import com.pokerlanka.flow.data.playlist.PlaylistListOrder
import com.pokerlanka.flow.ui.components.layout.LocalFlowBottomInsets
import com.pokerlanka.flow.ui.components.layout.floatAboveBottomChrome
import com.pokerlanka.flow.ui.components.layout.topbar.FlowTopBar
import com.pokerlanka.flow.ui.components.library.PlaylistCreationFabMenu
import com.pokerlanka.flow.ui.components.library.PlaylistLibraryFilterRow
import com.pokerlanka.flow.ui.components.library.PlaylistOwnershipFilter
import com.pokerlanka.flow.ui.components.library.message
import com.pokerlanka.flow.ui.components.shared.CollectionEditDialog
import com.pokerlanka.flow.ui.components.shared.DeleteCollectionDialog
import com.pokerlanka.flow.ui.components.shared.MediaKind
import com.pokerlanka.flow.ui.components.shared.quickactions.sharedQuickActionsViewModel
import com.pokerlanka.flow.utils.PLAYLIST_FILE_MIME_TYPE
import kotlinx.coroutines.launch

private val FabMenuPadding = 16.dp

// Some file pickers label a .json file as plain text or a generic binary.
private val PlaylistFileTypes = arrayOf(PLAYLIST_FILE_MIME_TYPE, ExportKind.PLAYLISTS.mimeType, "text/plain", "application/octet-stream")

/** The video playlists: the ones made here and the ones saved from YouTube. */
@Composable
fun PlaylistsScreen(
    onBackClick: () -> Unit,
    onVideoPlaylistClick: (PlaylistInfo) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PlaylistsViewModel = hiltViewModel(),
) {
    val videoState by viewModel.uiState.collectAsStateWithLifecycle()
    val listOrder by viewModel.listOrder.collectAsStateWithLifecycle()
    val compact by viewModel.compactLayout.collectAsStateWithLifecycle()
    val contentKind = MediaKind.Videos
    var ownershipFilter by rememberSaveable { mutableStateOf(PlaylistOwnershipFilter.All) }
    var reordering by rememberSaveable { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    var videoToDelete by remember { mutableStateOf<PlaylistInfo?>(null) }

    val ownedPlaylists = videoState.playlists
    val savedPlaylists = videoState.savedPlaylists
    val visiblePlaylists =
        remember(ownedPlaylists, savedPlaylists, ownershipFilter, listOrder) {
            orderedPlaylists(ownedPlaylists, savedPlaylists, ownershipFilter, listOrder)
        }
    val isLoading = videoState.isLoading
    val isReordering = reordering && listOrder == PlaylistListOrder.CUSTOM

    val context = LocalContext.current
    val quickActions = sharedQuickActionsViewModel()
    val scope = rememberCoroutineScope()
    val importLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (uris.isEmpty()) return@rememberLauncherForActivityResult
            scope.launch {
                val result = viewModel.importPlaylists(uris, context.getString(R.string.imported_playlist_default_name))
                quickActions.announce(result.message(context))
                if (result is PlaylistImport.Imported) {
                    val info =
                        PlaylistInfo(
                            id = result.playlistId,
                            name = result.name,
                            description = "",
                            videoCount = result.videoCount,
                            thumbnailUrl = "",
                            isPrivate = true,
                            createdAt = System.currentTimeMillis(),
                        )
                    onVideoPlaylistClick(info)
                }
            }
        }
    val exportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportKind.PLAYLISTS.mimeType)) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                val count = viewModel.exportAll(uri)
                quickActions.announce(
                    if (count == null) {
                        context.getString(R.string.playlists_export_failed)
                    } else {
                        context.resources.getQuantityString(R.plurals.playlists_exported, count, count)
                    },
                )
            }
        }

    BackHandler(enabled = isReordering) { reordering = false }

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
            FlowTopBar(
                title =
                    stringResource(
                        if (isReordering) R.string.playlists_reorder else R.string.library_playlists_label,
                    ),
                onBack = if (isReordering) ({ reordering = false }) else onBackClick,
                actions = {
                    if (isReordering) {
                        TextButton(onClick = { reordering = false }) { Text(stringResource(R.string.done)) }
                    } else {
                        if (listOrder == PlaylistListOrder.CUSTOM) {
                            IconButton(onClick = { reordering = true }) {
                                Icon(Icons.Rounded.SwapVert, contentDescription = stringResource(R.string.playlists_reorder))
                            }
                        }
                        IconButton(onClick = { viewModel.setCompactLayout(!compact) }) {
                            Icon(
                                imageVector = if (compact) Icons.Rounded.GridView else Icons.Rounded.ViewAgenda,
                                contentDescription =
                                    stringResource(if (compact) R.string.playlists_show_grid else R.string.playlists_show_list),
                            )
                        }
                    }
                },
            )
        },
    ) { paddingValues ->
        Box(
            modifier =
                modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(paddingValues),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (!isReordering) {
                    PlaylistLibraryFilterRow(
                        selectedKind = contentKind,
                        onKindSelected = {},
                        showKinds = false,
                        selectedOwnership = ownershipFilter,
                        onOwnershipSelected = { ownershipFilter = it },
                        selectedOrder = listOrder,
                        onOrderSelected = viewModel::setListOrder,
                    )
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    when {
                        isLoading -> {
                            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        }

                        isReordering -> {
                            PlaylistsReorderList(
                                playlists =
                                    remember(ownedPlaylists, savedPlaylists) {
                                        orderedPlaylists(
                                            ownedPlaylists,
                                            savedPlaylists,
                                            PlaylistOwnershipFilter.All,
                                            PlaylistListOrder.CUSTOM,
                                        )
                                    },
                                isMusic = false,
                                onOrderChanged = viewModel::reorderPlaylists,
                            )
                        }

                        else -> {
                            PlaylistsGrid(
                                playlists = visiblePlaylists,
                                compact = compact,
                                actions =
                                    remember(onVideoPlaylistClick) {
                                        PlaylistsGridActions(
                                            onVideoClick = onVideoPlaylistClick,
                                            onVideoDelete = { videoToDelete = it },
                                        )
                                    },
                            )
                        }
                    }
                }
            }

            if (!isReordering) {
                PlaylistCreationFabMenu(
                    onCreateVideo = { creating = true },
                    onImport = { importLauncher.launch(PlaylistFileTypes) },
                    onExportAll = { exportLauncher.launch(ExportKind.PLAYLISTS.fileName()) },
                    modifier =
                        Modifier
                            .align(Alignment.BottomEnd)
                            .floatAboveBottomChrome(LocalFlowBottomInsets.current)
                            .padding(FabMenuPadding),
                )
            }
        }
    }

    if (creating) {
        CollectionEditDialog(
            title = stringResource(R.string.create_new_playlist),
            confirmLabel = stringResource(R.string.create),
            icon = Icons.Default.VideoLibrary,
            onDismiss = { creating = false },
            onConfirm = { name, description ->
                viewModel.createPlaylist(name, description)
                creating = false
            },
        )
    }

    videoToDelete?.let { playlist ->
        DeleteCollectionDialog(
            collectionName = playlist.name,
            onDismiss = { videoToDelete = null },
            onConfirm = {
                viewModel.deletePlaylist(playlist.id)
                videoToDelete = null
            },
        )
    }
}
