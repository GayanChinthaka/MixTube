package com.pokerlanka.mixtube.innertube.pages

import com.pokerlanka.mixtube.innertube.models.SongItem

data class PlaylistContinuationPage(
    val songs: List<SongItem>,
    val continuation: String?,
)
