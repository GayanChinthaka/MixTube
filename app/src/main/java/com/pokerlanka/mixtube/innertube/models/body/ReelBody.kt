package com.pokerlanka.mixtube.innertube.models.body

import com.pokerlanka.mixtube.innertube.models.Context
import kotlinx.serialization.Serializable

@Serializable
data class ReelBody(
    val context: Context,
    val sequenceParams: String,
)
