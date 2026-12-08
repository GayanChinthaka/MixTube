package com.pokerlanka.mixtube.ui.screens.playon

import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import com.pokerlanka.mixtube.sync2.live.LiveMessage
import com.pokerlanka.mixtube.ui.components.shared.VideoThumbnailImage

private const val VIDEO_RATIO = 16f / 9f

/** A session's video frame. [byHeight] sizes it from the height it is given instead of the width. */
@Composable
internal fun SessionArtwork(
    now: LiveMessage.Now,
    shape: Shape,
    modifier: Modifier = Modifier,
    byHeight: Boolean = false,
) {
    val video = now.video ?: return
    // The crop drops the bars the fallback thumbnail pads a 16:9 frame with.
    VideoThumbnailImage(
        videoId = video,
        model = null,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier.aspectRatio(VIDEO_RATIO, matchHeightConstraintsFirst = byHeight).clip(shape),
    )
}
