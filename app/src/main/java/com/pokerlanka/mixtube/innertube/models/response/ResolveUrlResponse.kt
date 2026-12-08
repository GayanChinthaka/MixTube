package com.pokerlanka.mixtube.innertube.models.response

import com.pokerlanka.mixtube.innertube.models.NavigationEndpoint
import kotlinx.serialization.Serializable

@Serializable
data class ResolveUrlResponse(
    val endpoint: NavigationEndpoint? = null,
)
