package com.pokerlanka.flow.innertube.models.body

import com.pokerlanka.flow.innertube.models.Context
import kotlinx.serialization.Serializable

@Serializable
data class GetSearchSuggestionsBody(
    val context: Context,
    val input: String,
)
