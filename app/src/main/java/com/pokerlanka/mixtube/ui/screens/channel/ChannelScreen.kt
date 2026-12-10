package com.pokerlanka.mixtube.ui.screens.channel

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.data.model.Video
import com.pokerlanka.mixtube.innertube.pages.channel.ChannelTabKind
import com.pokerlanka.mixtube.ui.components.layout.topbar.MixTubeTopBar
import com.pokerlanka.mixtube.ui.components.shared.ChannelOrganizeTarget
import com.pokerlanka.mixtube.ui.components.shared.MediaPostCommentsSheet
import com.pokerlanka.mixtube.ui.components.shared.MixTubeErrorState
import com.pokerlanka.mixtube.ui.components.shared.MixTubeLoadingIndicator
import com.pokerlanka.mixtube.ui.components.shared.rememberChannelOrganizeActions
import com.pokerlanka.mixtube.ui.components.shared.rememberPostShareAction
import com.pokerlanka.mixtube.ui.youtubeChannelUrl
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelScreen(
    channelUrl: String,
    onVideoClick: (Video) -> Unit,
    onChannelClick: (String) -> Unit,
    onShortClick: (videoId: String, sortIndex: Int) -> Unit,
    onPlaylistClick: (String) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    showShorts: Boolean = true,
    viewModel: ChannelViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val preferences =
        remember(context) {
            com.pokerlanka.mixtube.data.local
                .PlayerPreferences(context)
        }
    val isGridView by preferences.channelIsGridView.collectAsState(initial = false)
    val uiState by viewModel.uiState.collectAsState()
    val communityUiState by viewModel.communityUiState.collectAsState()
    val tabStates by viewModel.tabStates.collectAsStateWithLifecycle()
    val subscribedChannelIds by viewModel.subscribedChannelIds.collectAsStateWithLifecycle()
    val notifyingChannelIds by viewModel.notifyingChannelIds.collectAsStateWithLifecycle()
    val aiVerdict by viewModel.aiVerdict.collectAsStateWithLifecycle()
    val showShortsTab by viewModel.showShortsTab.collectAsStateWithLifecycle()

    // Shelves and posts have their own layout; only the item grids can switch.
    val showLayoutToggle =
        uiState.selectedTab != null &&
            uiState.selectedTab !in setOf(ChannelTabKind.Home, ChannelTabKind.Posts)

    val header = uiState.header
    val organizeTarget =
        remember(header) {
            ChannelOrganizeTarget(
                channelId = header?.id.orEmpty(),
                title = header?.title.orEmpty(),
                avatarUrl = header?.avatarUrl.orEmpty(),
                handle = header?.handle.orEmpty(),
                subscriberCountText = header?.subscriberCountText.orEmpty(),
            )
        }
    val organize = rememberChannelOrganizeActions(organizeTarget, isSubscribed = uiState.isSubscribed)

    LaunchedEffect(channelUrl) { viewModel.loadChannel(channelUrl) }

    var showCollapsedChannelTitle by remember(channelUrl) { mutableStateOf(false) }
    val collapsedChannelTitle = uiState.header?.title.orEmpty()
    val sharePost = rememberPostShareAction()

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
        ) {
            MixTubeTopBar(
                title = {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showCollapsedChannelTitle && collapsedChannelTitle.isNotBlank(),
                    ) {
                        Text(
                            text = collapsedChannelTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                onBack = onBackClick,
                actions = {
                    if (showLayoutToggle) {
                        IconButton(onClick = { coroutineScope.launch { preferences.setChannelIsGridView(!isGridView) } }) {
                            Icon(
                                imageVector = if (isGridView) Icons.Default.ViewList else Icons.Default.GridView,
                                contentDescription =
                                    if (isGridView) {
                                        stringResource(R.string.ui_list_view)
                                    } else {
                                        stringResource(R.string.ui_grid_view)
                                    },
                            )
                        }
                    }
                    IconButton(onClick = {
                        // channelUrl may already be a full URL, so it must be normalized rather than
                        // pasted behind /channel/ — that produced a nested, unopenable share link.
                        val shareUrl = youtubeChannelUrl(uiState.header?.id ?: channelUrl) ?: channelUrl
                        val shareIntent =
                            Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareUrl)
                            }
                        context.startActivity(Intent.createChooser(shareIntent, null))
                    }) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = stringResource(R.string.share),
                        )
                    }
                },
            )

            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    uiState.isLoading -> {
                        MixTubeLoadingIndicator()
                    }

                    uiState.error != null -> {
                        MixTubeErrorState(
                            error = uiState.error ?: stringResource(R.string.failed_to_load_channel),
                            onRetry = { viewModel.loadChannel(channelUrl) },
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }

                    uiState.header != null -> {
                        ChannelContent(
                            uiState = uiState,
                            communityUiState = communityUiState,
                            tabStates = tabStates,
                            showShortsTab = showShorts && showShortsTab,
                            onFilterSelected = viewModel::selectTabFilter,
                            subscribedChannelIds = subscribedChannelIds,
                            notifyingChannelIds = notifyingChannelIds,
                            onChannelNotificationChange = viewModel::setChannelNotifications,
                            aiVerdict = aiVerdict,
                            onShowAiChannel = viewModel::showAiChannel,
                            onSubscribeChannel = viewModel::setChannelSubscription,
                            onVideoClick = onVideoClick,
                            onChannelClick = onChannelClick,
                            onShortClick = { videoId ->
                                onShortClick(videoId, tabStates[ChannelTabKind.Shorts]?.selected?.firstOrNull() ?: 0)
                            },
                            onPlaylistClick = onPlaylistClick,
                            onSubscribeClick = { viewModel.toggleSubscription() },
                            onUnsubscribeClick = { viewModel.unsubscribe() },
                            onNotificationChange = { viewModel.setNotificationState(it) },
                            onManageGroups = organize.onManageGroups,
                            onTabSelected = { viewModel.selectTab(it) },
                            onSearchToggle = { viewModel.setSearchActive(!uiState.searchActive) },
                            onSearchQueryChange = { viewModel.searchInChannel(it) },
                            onCommunityPostComments = viewModel.postComments::open,
                            onCommunityPostShare = sharePost,
                            onLoadMoreCommunityPosts = viewModel::loadMoreCommunityPosts,
                            onRetryCommunityPosts = viewModel::retryCommunityPosts,
                            initialScrollIndex = viewModel.listScrollIndex,
                            initialScrollOffset = viewModel.listScrollOffset,
                            onScrollChanged = { idx, off -> viewModel.saveScrollPosition(idx, off) },
                            onCollapsedTitleVisibilityChange = { showCollapsedChannelTitle = it },
                        )
                    }
                }
            }
        }

        MediaPostCommentsSheet(loader = viewModel.postComments, onAuthorClick = onChannelClick)
    }
}
