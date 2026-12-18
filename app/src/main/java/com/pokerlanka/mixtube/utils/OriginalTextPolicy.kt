package com.pokerlanka.mixtube.utils

import com.pokerlanka.mixtube.data.model.Video

/**
 * YouTube translates titles and descriptions into the request language on every response except
 * `/player`, which keeps the video's own. MixTube always shows the video's own, so a title does
 * not switch language while it is on screen (#1230).
 */
object OriginalTextPolicy {
    /** The title a stream load starts the session with: [knownTitle] came from a translated list. */
    fun streamTitle(
        playerTitle: String?,
        knownTitle: String?,
    ): String? = playerTitle?.takeIf { it.isNotBlank() } ?: knownTitle?.takeIf { it.isNotBlank() }

    /** The original description, when `/player` sent one. */
    fun streamDescription(
        playerDescription: String?,
        knownDescription: String,
    ): String = playerDescription?.takeIf { it.isNotBlank() } ?: knownDescription

    /** The watch page's translated title and description, kept off a video that shows the original. */
    fun keepOriginalText(
        merged: Video,
        before: Video,
    ): Video =
        merged.copy(
            title = before.title.ifBlank { merged.title },
            description = before.description.ifBlank { merged.description },
        )
}
