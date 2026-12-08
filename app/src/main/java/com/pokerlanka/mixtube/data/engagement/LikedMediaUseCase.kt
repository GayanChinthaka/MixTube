package com.pokerlanka.mixtube.data.engagement

import com.pokerlanka.mixtube.data.local.LikedVideoInfo
import com.pokerlanka.mixtube.data.local.LikedVideosRepository
import javax.inject.Inject

/**
 * Likes and unlikes from the Liked videos and Liked music pages.
 */
class LikedMediaUseCase
    @Inject
    constructor(
        private val likes: LikedVideosRepository,
    ) {
        /** Unlikes [videoIds]; the result is what [restore] needs to undo it. */
        suspend fun unlike(videoIds: Collection<String>): List<LikedVideoInfo> = likes.takeLikes(videoIds)

        suspend fun restore(taken: List<LikedVideoInfo>) {
            likes.restoreLikes(taken)
        }
    }
