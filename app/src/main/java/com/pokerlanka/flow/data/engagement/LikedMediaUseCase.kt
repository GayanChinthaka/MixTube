package com.pokerlanka.flow.data.engagement

import com.pokerlanka.flow.data.local.LikedVideoInfo
import com.pokerlanka.flow.data.local.LikedVideosRepository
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
        suspend fun unlike(videoIds: Collection<String>): List<LikedVideoInfo> {
            return likes.takeLikes(videoIds)
        }

        suspend fun restore(taken: List<LikedVideoInfo>) {
            likes.restoreLikes(taken)
        }
    }
