package com.pokerlanka.flow.innertube.pages

import com.pokerlanka.flow.innertube.models.YTItem

data class ArtistItemsContinuationPage(
    val items: List<YTItem>,
    val continuation: String?,
)
