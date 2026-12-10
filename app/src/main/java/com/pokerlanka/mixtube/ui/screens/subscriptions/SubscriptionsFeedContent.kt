package com.pokerlanka.mixtube.ui.screens.subscriptions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pokerlanka.mixtube.data.local.HomeFeedColumns
import com.pokerlanka.mixtube.data.local.VideoCardStyle
import com.pokerlanka.mixtube.data.model.Channel
import com.pokerlanka.mixtube.data.model.Video
import com.pokerlanka.mixtube.data.shorts.queue.ShortsQueueSource
import com.pokerlanka.mixtube.ui.components.FEED_MAX_AUTO_COLUMNS
import com.pokerlanka.mixtube.ui.components.FeedCardMinWidth
import com.pokerlanka.mixtube.ui.components.layout.mixTubeBottomContentPadding
import com.pokerlanka.mixtube.ui.components.rememberFeedGridLayout
import com.pokerlanka.mixtube.ui.components.shared.MediaShortsShelf
import com.pokerlanka.mixtube.ui.components.shared.MixTubePullToRefreshBox
import com.pokerlanka.mixtube.ui.components.shared.card.MediaVideoCard
import com.pokerlanka.mixtube.ui.components.shared.card.VideoCardLayout
import com.pokerlanka.mixtube.ui.components.shared.dpadFocusGroup
import com.pokerlanka.mixtube.ui.components.shared.rememberFeedGridPlan

private val ShelfSpacing = 8.dp
private val ErrorCardPadding = 4.dp
private val FeedTopPadding = 4.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SubscriptionsFeedContent(
    state: SubscriptionsUiState,
    videos: List<Video>,
    topChannels: List<Channel>,
    gridState: LazyGridState,
    columnPreference: HomeFeedColumns,
    onRefresh: () -> Unit,
    onVideoClick: (Video) -> Unit,
    onShortClick: (ShortsQueueSource) -> Unit,
    onChannelClick: (Channel) -> Unit,
    onViewAllClick: () -> Unit,
    onMusicSubscriptionsClick: () -> Unit,
    onGroupSelected: (String?) -> Unit,
    onManageGroups: () -> Unit,
    onRetryFailedChannels: () -> Unit,
    onDismissFailedChannels: () -> Unit,
    modifier: Modifier = Modifier,
    maxAutoColumns: Int = FEED_MAX_AUTO_COLUMNS,
    minCellWidth: Dp = FeedCardMinWidth,
    cardStyle: VideoCardStyle = VideoCardStyle.ROUNDED,
    showShorts: Boolean = true,
    onPostsClick: (() -> Unit)? = null,
    pinnedCount: Int = 0,
    onTogglePin: ((Channel) -> Unit)? = null,
    topPadding: Dp = 0.dp,
) {
    val pullRefreshState = rememberPullToRefreshState()

    LaunchedEffect(state.isLoading) {
        if (!state.isLoading) {
            pullRefreshState.animateToHidden()
        }
    }

    MixTubePullToRefreshBox(
        isRefreshing = state.isLoading,
        onRefresh = onRefresh,
        state = pullRefreshState,
        indicatorTopPadding = topPadding,
        modifier = modifier.fillMaxSize(),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val feedLayout = rememberFeedGridLayout(maxWidth, columnPreference, maxAutoColumns, minCellWidth, cardStyle)
            val listMode = !state.isFullWidthView
            val plan =
                rememberFeedGridPlan(
                    layout = feedLayout,
                    listMode = listMode,
                    itemCount = videos.size,
                    spansOwnRow = { false },
                    includeLastRun = true,
                    itemsKey = videos,
                    compactRowSpacing = if (listMode) 0.dp else feedLayout.cardSpacing,
                )
            LazyVerticalGrid(
                columns = plan.cells,
                state = gridState,
                modifier = Modifier.fillMaxSize().dpadFocusGroup(),
                contentPadding = plan.contentPadding(top = FeedTopPadding + topPadding, bottom = mixTubeBottomContentPadding()),
                verticalArrangement = Arrangement.spacedBy(plan.rowSpacing),
            ) {
                item(key = "subscriptions_header", contentType = "subscriptions_header", span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        SubscriptionsFeedHeader(
                            state = state,
                            topChannels = topChannels,
                            onChannelClick = onChannelClick,
                            onViewAllClick = onViewAllClick,
                            onMusicSubscriptionsClick = onMusicSubscriptionsClick,
                            onGroupSelected = onGroupSelected,
                            onManageGroups = onManageGroups,
                            onPostsClick = onPostsClick,
                            pinnedCount = pinnedCount,
                            onTogglePin = onTogglePin,
                        )

                        SubscriptionFeedErrorCard(
                            failedChannelNames = state.failedChannelNames,
                            failedChannelIds = state.failedChannelIds,
                            failedChannelReasons = state.failedChannelReasons,
                            onRetry = onRetryFailedChannels,
                            onDismiss = onDismissFailedChannels,
                            modifier =
                                Modifier.padding(
                                    horizontal = GroupRowHorizontalPadding,
                                    vertical = ErrorCardPadding,
                                ),
                        )

                        SubscriptionsRefreshStatus(
                            stage = state.refreshStage,
                            processedChannels = state.refreshProcessedChannels,
                            totalChannels = state.refreshTotalChannels,
                            lastRefreshText = state.lastRefreshText,
                            lastRefreshVideoCount = state.lastRefreshVideoCount,
                            showLastRefreshVideoCount = state.showLastRefreshVideoCount,
                        )
                    }
                }

                if (showShorts && state.isShortsShelfEnabled && state.shorts.isNotEmpty()) {
                    item(key = "subscriptions_shorts", contentType = "subscriptions_shorts", span = { GridItemSpan(maxLineSpan) }) {
                        Column {
                            MediaShortsShelf(
                                shorts = state.shorts,
                                // The shelf shows one reel per channel; the queue behind it is
                                // every subscription reel in date order (#823).
                                onShortClick = { _, tapped ->
                                    onShortClick(ShortsQueueSource.Subscriptions(tapped.id))
                                },
                            )
                            Spacer(modifier = Modifier.height(ShelfSpacing))
                            HorizontalDivider()
                        }
                    }
                }

                itemsIndexed(
                    items = videos,
                    key = { _, video -> video.id },
                    contentType = { index, _ -> if (plan.isListCard(index)) "video_row" else "video_stacked" },
                    span = { index, _ -> plan.span(index, spansOwnRow = false, maxLineSpan = maxLineSpan) },
                ) { index, video ->
                    MediaVideoCard(
                        video = video,
                        layout = if (plan.isListCard(index)) VideoCardLayout.Row else VideoCardLayout.Stacked,
                        onClick = { onVideoClick(video) },
                        useInternalPadding = !feedLayout.cardsBleed,
                        thumbnailWidth = plan.listThumbnailWidth,
                        density = plan.cardDensity,
                        fullBleed = feedLayout.thumbnailsBleed,
                    )
                }
            }
        }
    }
}
