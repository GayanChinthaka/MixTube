package com.pokerlanka.flow.innertube.models.body

import com.pokerlanka.flow.innertube.models.Context
import kotlinx.serialization.Serializable

@Serializable
data class ResolveUrlBody(
    val context: Context,
    val url: String,
)
