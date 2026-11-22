package com.pokerlanka.flow.innertube.pages

import com.pokerlanka.flow.innertube.models.SongItem

data class PlaylistContinuationPage(
    val songs: List<SongItem>,
    val continuation: String?,
)
