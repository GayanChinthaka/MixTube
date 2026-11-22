package com.pokerlanka.flow.innertube.models.response

import com.pokerlanka.flow.innertube.models.NavigationEndpoint
import kotlinx.serialization.Serializable

@Serializable
data class ResolveUrlResponse(
    val endpoint: NavigationEndpoint? = null,
)
