package com.pokerlanka.mixtube.ui.screens.subscriptions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.data.model.Channel
import com.pokerlanka.mixtube.ui.components.layout.mixTubeBottomContentPadding
import com.pokerlanka.mixtube.ui.components.shared.MixTubeConnectedToggleGroup
import com.pokerlanka.mixtube.ui.components.shared.MixTubeToggleOption

private val ContentHorizontalPadding = 16.dp
private val SelectorVerticalPadding = 8.dp
private val ListItemSpacing = 12.dp

/**
 * Manage mode: pick video or music subscriptions, then act on each channel. The video/music choice
 * is an M3 Expressive connected button group rather than a segmented row.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SubscriptionsManageContent(
    channels: List<Channel>,
    searchQuery: String,
    notificationStates: Map<String, Boolean>,
    excludedShortsChannelIds: Set<String>,
    onChannelClick: (Channel) -> Unit,
    onNotificationChange: (String, Boolean) -> Unit,
    onShortsExcludeChange: (String, Boolean) -> Unit,
    onUnsubscribe: (Channel) -> Unit,
    modifier: Modifier = Modifier,
    showsMusic: Boolean = false,
    onShowsMusicChange: (Boolean) -> Unit = {},
    pinnedIds: List<String> = emptyList(),
    onTogglePin: ((String) -> Unit)? = null,
    onPinnedOrderChanged: (List<String>) -> Unit = {},
) {
    val selectedTabIndex = if (showsMusic) 1 else 0

    val activeList =
        remember(channels, selectedTabIndex) {
            if (selectedTabIndex == 0) {
                channels.filterNot { it.isMusic }
            } else {
                channels.filter { it.isMusic }
            }
        }

    val filteredChannels =
        remember(activeList, searchQuery) {
            if (searchQuery.isBlank()) {
                activeList
            } else {
                activeList.filter { it.name.contains(searchQuery, ignoreCase = true) }
            }
        }

    val pinnedInList =
        remember(activeList, pinnedIds, searchQuery) {
            if (searchQuery.isNotBlank()) return@remember emptyList()
            val byId = activeList.associateBy(Channel::id)
            pinnedIds.mapNotNull(byId::get)
        }
    val listState = rememberLazyListState()
    val pinnedReorder = rememberPinnedReorder(listState, pinnedInList, onPinnedOrderChanged)

    @Composable
    fun ManagerRow(
        channel: Channel,
        dragHandle: (@Composable () -> Unit)? = null,
    ) = SubscriptionManagerItem(
        channel = channel,
        onClick = { onChannelClick(channel) },
        onUnsubscribe = { onUnsubscribe(channel) },
        isNotificationsEnabled = notificationStates[channel.id] ?: false,
        areShortsExcluded = channel.id in excludedShortsChannelIds,
        onNotificationChange = { enabled -> onNotificationChange(channel.id, enabled) },
        onShortsExcludeChange = { excluded -> onShortsExcludeChange(channel.id, excluded) },
        isPinned = channel.id in pinnedIds,
        onTogglePin = onTogglePin?.let { toggle -> { toggle(channel.id) } },
        dragHandle = dragHandle,
    )

    Column(modifier = modifier.fillMaxSize()) {
        MixTubeConnectedToggleGroup(
            options =
                listOf(
                    MixTubeToggleOption(
                        value = 0,
                        label = stringResource(R.string.video),
                        icon = Icons.Default.OndemandVideo,
                    ),
                    MixTubeToggleOption(
                        value = 1,
                        label = stringResource(R.string.subscriptions_music_chip_label),
                        icon = Icons.Default.MusicNote,
                    ),
                ),
            selected = selectedTabIndex,
            onSelected = { onShowsMusicChange(it == 1) },
            modifier =
                Modifier.padding(
                    horizontal = ContentHorizontalPadding,
                    vertical = SelectorVerticalPadding,
                ),
        )

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding =
                PaddingValues(
                    start = ContentHorizontalPadding,
                    end = ContentHorizontalPadding,
                    top = 4.dp,
                    bottom = mixTubeBottomContentPadding(),
                ),
            verticalArrangement = Arrangement.spacedBy(ListItemSpacing),
        ) {
            pinnedSubscriptionsSection(pinnedReorder) { channel, dragHandle -> ManagerRow(channel, dragHandle) }
            item {
                Text(
                    text =
                        pluralStringResource(
                            id = R.plurals.channels_count,
                            count = filteredChannels.size,
                            filteredChannels.size,
                        ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }

            items(filteredChannels, key = { it.id }) { channel -> ManagerRow(channel) }

            if (filteredChannels.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.no_subscriptions_found),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = ContentHorizontalPadding),
                    )
                }
            }
        }
    }
}
