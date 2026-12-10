package com.pokerlanka.mixtube.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.data.local.VideoHistoryEntry
import com.pokerlanka.mixtube.data.model.Video
import com.pokerlanka.mixtube.ui.components.FeedGridLayout
import com.pokerlanka.mixtube.ui.components.home.ContinueWatchingShelf
import com.pokerlanka.mixtube.ui.components.home.ContinueWatchingShelfDefaults
import com.pokerlanka.mixtube.ui.components.layout.mixTubeBottomContentPadding
import com.pokerlanka.mixtube.ui.components.shared.MediaShortsShelf
import com.pokerlanka.mixtube.ui.components.shared.MixTubeFeedProgress
import com.pokerlanka.mixtube.ui.components.shared.card.MediaVideoCard
import com.pokerlanka.mixtube.ui.components.shared.card.VideoCardLayout
import com.pokerlanka.mixtube.ui.components.shared.dpadFocusGroup
import com.pokerlanka.mixtube.ui.components.shared.feedStripCardWidth
import com.pokerlanka.mixtube.ui.components.shared.rememberFeedGridPlan

private const val FEED_FOOTER_MIN_VIDEOS = 100
private val FeedTopPadding = 4.dp

@Composable
internal fun HomeFeedGrid(
    uiState: HomeUiState,
    feedLayout: FeedGridLayout,
    isListView: Boolean,
    gridState: LazyGridState,
    onVideoClick: (Video) -> Unit,
    onEnrichChannelMetadata: ((Video) -> Unit)?,
    onContinueWatchingClick: (VideoHistoryEntry) -> Unit,
    onContinueWatchingRemove: (String) -> Unit,
    onShortClick: (List<Video>, Video) -> Unit,
    onSeeAllHistory: () -> Unit,
    onOpenShortsFeed: () -> Unit,
    onShortsShown: (ids: List<String>) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    onRetryLoadMore: () -> Unit = {},
    footerMinVideos: Int = FEED_FOOTER_MIN_VIDEOS,
    showShorts: Boolean = true,
    topPadding: Dp = 0.dp,
) {
    val videos = uiState.videos
    val channelMemoryReason = stringResource(R.string.home_reason_channel_memory)
    val rows =
        remember(videos, feedLayout.columns, uiState.continueWatchingVideos.isNotEmpty(), showShorts && uiState.shorts.isNotEmpty()) {
            homeFeedRows(
                videos = videos,
                columns = feedLayout.columns,
                showContinueWatching = uiState.continueWatchingVideos.isNotEmpty(),
                showShorts = showShorts && uiState.shorts.isNotEmpty(),
            )
        }
    val plan =
        rememberFeedGridPlan(
            layout = feedLayout,
            listMode = isListView,
            itemCount = rows.size,
            spansOwnRow = { rows[it].spansRow },
            includeLastRun = !uiState.hasMorePages,
            itemsKey = rows,
            compactRowSpacing = if (isListView) 0.dp else feedLayout.cardSpacing,
        )
    val stripCardWidth = feedStripCardWidth(feedLayout.rowWidth, ContinueWatchingShelfDefaults.CardWidth)

    LazyVerticalGrid(
        columns = plan.cells,
        modifier =
            modifier
                .fillMaxSize()
                .dpadFocusGroup()
                .testTag("home_feed"),
        state = gridState,
        contentPadding = plan.contentPadding(top = FeedTopPadding + topPadding, bottom = mixTubeBottomContentPadding()),
        verticalArrangement = Arrangement.spacedBy(plan.rowSpacing),
    ) {
        itemsIndexed(
            items = rows,
            key = { _, row -> row.key },
            contentType = { index, row ->
                when (row) {
                    is HomeFeedRow.VideoCard -> if (plan.isListCard(index)) HomeContentType.VideoRow else HomeContentType.VideoStacked
                    HomeFeedRow.ContinueWatching -> HomeContentType.ContinueWatching
                    HomeFeedRow.Shorts -> HomeContentType.Shorts
                }
            },
            span = { index, row -> plan.span(index, row.spansRow, maxLineSpan) },
        ) { index, row ->
            when (row) {
                is HomeFeedRow.VideoCard -> {
                    if (onEnrichChannelMetadata != null) {
                        LaunchedEffect(row.video.id, row.video.channelId, row.video.channelThumbnailUrl) {
                            onEnrichChannelMetadata(row.video)
                        }
                    }
                    MediaVideoCard(
                        video = row.video,
                        layout = if (plan.isListCard(index)) VideoCardLayout.Row else VideoCardLayout.Stacked,
                        onClick = { onVideoClick(row.video) },
                        useInternalPadding = !feedLayout.cardsBleed,
                        thumbnailWidth = plan.listThumbnailWidth,
                        density = plan.cardDensity,
                        fullBleed = feedLayout.thumbnailsBleed,
                        reason = channelMemoryReason.takeIf { uiState.origins[row.video.id]?.kind == HomeCardOrigin.Kind.CHANNEL_MEMORY },
                        whyShown = uiState.origins[row.video.id]?.label(),
                        modifier = Modifier.testTag("home_video_card"),
                    )
                }

                HomeFeedRow.ContinueWatching -> {
                    ContinueWatchingShelf(
                        entries = uiState.continueWatchingVideos,
                        onVideoClick = { videoId ->
                            uiState.continueWatchingVideos
                                .find { it.videoId == videoId }
                                ?.let(onContinueWatchingClick)
                        },
                        onRemove = onContinueWatchingRemove,
                        onSeeAllClick = onSeeAllHistory,
                        cardWidth = stripCardWidth,
                        modifier = Modifier.testTag("home_continue_watching_shelf"),
                    )
                }

                HomeFeedRow.Shorts -> {
                    MediaShortsShelf(
                        shorts = uiState.shorts,
                        onShortClick = onShortClick,
                        onSeeAllClick = onOpenShortsFeed,
                        onShortsShown = onShortsShown,
                        modifier = Modifier.testTag("home_shorts_shelf"),
                    )
                }
            }
        }

        if (uiState.isLoadingMore) {
            item(
                key = "loading_indicator",
                contentType = HomeContentType.LoadingMore,
                span = { GridItemSpan(maxLineSpan) },
            ) {
                MixTubeFeedProgress()
            }
        }

        if (uiState.loadMoreFailed && !uiState.isLoadingMore) {
            item(
                key = "load_more_failed",
                contentType = HomeContentType.LoadMoreFailed,
                span = { GridItemSpan(maxLineSpan) },
            ) {
                HomeLoadMoreFailed(onRetry = onRetryLoadMore)
            }
        }

        if (!uiState.hasMorePages && videos.size > footerMinVideos && !uiState.isLoadingMore) {
            item(
                key = "feed_footer",
                contentType = HomeContentType.EndFooter,
                span = { GridItemSpan(maxLineSpan) },
            ) {
                MixTubeFeedFooter(
                    videoCount = videos.size,
                    onRefresh = onRefresh,
                )
            }
        }
    }
}

// A row-layout card and a stacked one have different trees, so each gets its own reuse pool.
private enum class HomeContentType { VideoRow, VideoStacked, ContinueWatching, Shorts, LoadingMore, LoadMoreFailed, EndFooter }
