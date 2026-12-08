package com.pokerlanka.mixtube.innertube.models.body

import com.pokerlanka.mixtube.innertube.models.Context
import kotlinx.serialization.Serializable

@Serializable
data class PlaylistDeleteBody(
    val context: Context,
    val playlistId: String,
)
