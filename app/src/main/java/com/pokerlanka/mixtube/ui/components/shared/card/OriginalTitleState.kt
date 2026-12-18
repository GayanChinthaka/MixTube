package com.pokerlanka.mixtube.ui.components.shared.card

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import com.pokerlanka.mixtube.data.localmedia.LocalMediaIds
import com.pokerlanka.mixtube.data.model.Video
import com.pokerlanka.mixtube.data.repository.OriginalTitleRepository

/** The activity's title lookup, installed by [ProvideVideoCardState]; null in previews and tests. */
val LocalOriginalTitles = staticCompositionLocalOf<OriginalTitleRepository?> { null }

/**
 * The title in the video's own language, or null to keep the shown one: not [enabled] (a DeArrow
 * title wins), a local file, no lookup installed, or none known yet. A title already fetched shows on the first frame, and only
 * a missing answer starts a coroutine.
 */
@Composable
fun rememberOriginalTitle(
    videoId: String,
    enabled: Boolean,
): String? {
    val titles = LocalOriginalTitles.current
    val active = enabled && titles != null && !LocalMediaIds.isLocal(videoId)
    return key(videoId, active) {
        when {
            !active || titles == null -> null
            titles.isAnswered(videoId) -> titles.cached(videoId)
            else -> produceState<String?>(initialValue = null, videoId) { value = titles.originalTitle(videoId) }.value
        }
    }
}

/**
 * A title some card already looked up, picked up when that lookup lands. Never requests one: the
 * player page already loads the original from `/player`, so this only covers the first frames.
 */
@Composable
fun rememberKnownOriginalTitle(videoId: String): String? {
    val titles = LocalOriginalTitles.current
    val active = titles != null && !LocalMediaIds.isLocal(videoId)
    return key(videoId, active) {
        produceState(initialValue = if (active) titles?.cached(videoId) else null, videoId, active) {
            if (active) titles?.cachedUpdates(videoId)?.collect { value = it }
        }.value
    }
}

/** The title a card without DeArrow shows: the original once it is known. */
@Composable
fun rememberCardTitle(video: Video): String = rememberOriginalTitle(video.id, enabled = true) ?: video.title
