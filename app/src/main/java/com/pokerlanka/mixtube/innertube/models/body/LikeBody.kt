package com.pokerlanka.mixtube.innertube.models.body

import com.pokerlanka.mixtube.innertube.models.Context
import kotlinx.serialization.Serializable

@Serializable
data class LikeBody(
    val context: Context,
    val target: Target,
) {
    /**
     * Flat structure rather than a sealed class so kotlinx.serialization does not inject a
     * `"type"` discriminator field into the InnerTube JSON payload.
     */
    @Serializable
    data class Target(
        val videoId: String? = null,
        val playlistId: String? = null,
    ) {
        companion object {
            @Suppress("FunctionName")
            fun VideoTarget(videoId: String): Target = Target(videoId = videoId)

            @Suppress("FunctionName")
            fun PlaylistTarget(playlistId: String): Target = Target(playlistId = playlistId)
        }
    }
}
