package com.pokerlanka.mixtube.innertube.models.body

import com.pokerlanka.mixtube.innertube.models.Context
import kotlinx.serialization.Serializable

@Serializable
data class EditPlaylistBody(
    val context: Context,
    val playlistId: String,
    val actions: List<Action>,
)

/**
 * Flat structure rather than a sealed class so kotlinx.serialization does not inject a
 * `"type"` discriminator field into the InnerTube JSON payload.
 */
@Serializable
data class Action(
    val action: String,
    val addedVideoId: String? = null,
    val addedFullListId: String? = null,
    val setVideoId: String? = null,
    val movedSetVideoIdSuccessor: String? = null,
    val removedVideoId: String? = null,
    val playlistName: String? = null,
    val playlistDescription: String? = null,
    val playlistPrivacy: String? = null,
    val deletedCustomThumbnail: DeletedCustomThumbnail? = null,
) {
    @Serializable
    data class DeletedCustomThumbnail(
        val name: String = "studio_square_thumbnail",
        val type: String = "PLAYLIST_IMAGE_TYPE_CUSTOM_THUMBNAIL",
    )

    companion object {
        @Suppress("FunctionName")
        fun AddVideoAction(addedVideoId: String): Action = Action(action = "ACTION_ADD_VIDEO", addedVideoId = addedVideoId)

        @Suppress("FunctionName")
        fun AddPlaylistAction(addedFullListId: String): Action = Action(action = "ACTION_ADD_PLAYLIST", addedFullListId = addedFullListId)

        @Suppress("FunctionName")
        fun MoveVideoAction(
            setVideoId: String,
            movedSetVideoIdSuccessor: String?,
        ): Action =
            Action(
                action = "ACTION_MOVE_VIDEO_BEFORE",
                setVideoId = setVideoId,
                movedSetVideoIdSuccessor = movedSetVideoIdSuccessor,
            )

        @Suppress("FunctionName")
        fun RemoveVideoAction(
            setVideoId: String,
            removedVideoId: String,
        ): Action =
            Action(
                action = "ACTION_REMOVE_VIDEO",
                setVideoId = setVideoId,
                removedVideoId = removedVideoId,
            )

        @Suppress("FunctionName")
        fun RenamePlaylistAction(playlistName: String): Action = Action(action = "ACTION_SET_PLAYLIST_NAME", playlistName = playlistName)

        @Suppress("FunctionName")
        fun SetPlaylistDescriptionAction(playlistDescription: String): Action =
            Action(action = "ACTION_SET_PLAYLIST_DESCRIPTION", playlistDescription = playlistDescription)

        @Suppress("FunctionName")
        fun SetPlaylistPrivacyAction(playlistPrivacy: String): Action =
            Action(action = "ACTION_SET_PLAYLIST_PRIVACY", playlistPrivacy = playlistPrivacy)

        @Suppress("FunctionName")
        fun RemoveCustomThumbnailAction(): Action =
            Action(action = "ACTION_REMOVE_CUSTOM_THUMBNAIL", deletedCustomThumbnail = DeletedCustomThumbnail())
    }
}
