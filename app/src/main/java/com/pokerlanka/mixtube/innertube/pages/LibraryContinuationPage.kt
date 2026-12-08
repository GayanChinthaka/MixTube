package com.pokerlanka.mixtube.innertube.pages

import com.pokerlanka.mixtube.innertube.models.YTItem

data class LibraryContinuationPage(
    val items: List<YTItem>,
    val continuation: String?,
)
