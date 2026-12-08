package com.pokerlanka.mixtube.innertube.models.body

import com.pokerlanka.mixtube.innertube.models.Context
import kotlinx.serialization.Serializable

@Serializable
data class GetSearchSuggestionsBody(
    val context: Context,
    val input: String,
)
