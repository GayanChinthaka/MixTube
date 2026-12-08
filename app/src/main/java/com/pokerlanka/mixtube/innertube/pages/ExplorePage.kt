package com.pokerlanka.mixtube.innertube.pages

import com.pokerlanka.mixtube.innertube.models.AlbumItem

data class ExplorePage(
    val newReleaseAlbums: List<AlbumItem>,
    val moodAndGenres: List<MoodAndGenres.Item>,
)
