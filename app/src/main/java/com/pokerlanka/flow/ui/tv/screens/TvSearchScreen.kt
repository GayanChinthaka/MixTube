package com.pokerlanka.flow.ui.tv.screens

import android.app.Activity
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.paging.compose.collectAsLazyPagingItems
import com.pokerlanka.flow.R
import com.pokerlanka.flow.data.local.HomeFeedColumns
import com.pokerlanka.flow.data.local.availableWith
import com.pokerlanka.flow.data.model.Channel
import com.pokerlanka.flow.data.model.Playlist
import com.pokerlanka.flow.data.model.Video
import com.pokerlanka.flow.ui.components.search.SearchSuggestionsPanel
import com.pokerlanka.flow.ui.components.shared.FlowSearchField
import com.pokerlanka.flow.ui.components.shared.quickactions.sharedQuickActionsViewModel
import com.pokerlanka.flow.ui.screens.search.SearchResultsBody
import com.pokerlanka.flow.ui.screens.search.SearchViewModel
import com.pokerlanka.flow.ui.screens.search.rememberSearchState
import com.pokerlanka.flow.ui.screens.search.rememberSearchSubmitter
import com.pokerlanka.flow.ui.tv.components.TvScreenFrame
import com.pokerlanka.flow.ui.tv.theme.LocalTvDimens
import com.pokerlanka.flow.utils.canVoiceSearch
import com.pokerlanka.flow.utils.launchVoiceSearch

/**
 * TV search: the query and voice search across the top, the phone's suggestions and results under
 * them. OK on the field raises the system keyboard, which types in every language.
 */
@Composable
fun TvSearchScreen(
    viewModel: SearchViewModel,
    onVideoClick: (Video) -> Unit,
    onChannelClick: (Channel) -> Unit,
    onPlaylistClick: (Playlist) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val dimens = LocalTvDimens.current
    val softwareKeyboard = LocalSoftwareKeyboardController.current
    val uiState by viewModel.uiState.collectAsState()
    val state = rememberSearchState(viewModel)
    val quickActions = sharedQuickActionsViewModel()
    val submitVideo = rememberSearchSubmitter(viewModel, state, quickActions)
    val pagingItems = viewModel.searchResults.collectAsLazyPagingItems()
    val gridState = rememberLazyGridState()
    val text = state.textFieldState

    // As on the phone: a query edited over finished results goes back to those results first.
    BackHandler(enabled = state.isTyping && uiState.query.isNotBlank()) { state.stopTyping() }

    fun submit() {
        softwareKeyboard?.hide()
        submitVideo(text.text.toString(), uiState.filters)
    }

    val voiceSearchAvailable = remember(context) { canVoiceSearch(context) }
    val voiceLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
            result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.takeIf(String::isNotBlank)
                ?.let { spoken ->
                    text.setTextAndPlaceCursorAtEnd(spoken)
                    submit()
                }
        }

    TvScreenFrame(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = SearchBarHorizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FlowSearchField(
                    state = text,
                    placeholder = stringResource(R.string.search_videos_channels_placeholder),
                    onSearch = { submit() },
                    modifier = Modifier.weight(1f),
                )
                if (voiceSearchAvailable) {
                    IconButton(onClick = { launchVoiceSearch(context.getString(R.string.search_voice_prompt), voiceLauncher::launch) }) {
                        Icon(imageVector = Icons.Rounded.Mic, contentDescription = stringResource(R.string.voice_search_cd))
                    }
                }
            }
            if (uiState.query.isBlank() || state.isTyping) {
                SearchSuggestionsPanel(
                    query = state.query,
                    history = state.matchingHistory,
                    suggestions = state.suggestions,
                    onSubmit = { suggestion ->
                        text.setTextAndPlaceCursorAtEnd(suggestion)
                        submitVideo(suggestion, uiState.filters)
                    },
                    onHistorySelect = { item ->
                        text.setTextAndPlaceCursorAtEnd(item.query)
                        submitVideo(item.query, item.filters?.availableWith(false) ?: uiState.filters)
                    },
                    onFill = text::setTextAndPlaceCursorAtEnd,
                    onDeleteHistoryItem = state::deleteHistoryItem,
                    onClearHistory = state::clearHistory,
                )
            } else {
                SearchResultsBody(
                    viewModel = viewModel,
                    filters = uiState.filters,
                    shortsEnabled = false,
                    isGridMode = false,
                    feedColumns = HomeFeedColumns.AUTO,
                    pagingItems = pagingItems,
                    gridState = gridState,
                    quickActions = quickActions,
                    onVideoClick = onVideoClick,
                    onChannelClick = onChannelClick,
                    onPlaylistClick = onPlaylistClick,
                    onShortsQueue = {},
                    dismissKeyboard = state::stopTyping,
                    maxAutoColumns = dimens.feedMaxColumns,
                    minCellWidth = dimens.feedCardMinWidth,
                )
            }
        }
    }
}

/** The phone pages under the bar keep a 16 dp margin; the bar lines up with them. */
private val SearchBarHorizontalPadding = 16.dp
