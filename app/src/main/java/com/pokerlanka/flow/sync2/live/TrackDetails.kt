package com.pokerlanka.flow.sync2.live

import com.pokerlanka.flow.data.model.Video
import com.pokerlanka.flow.data.repository.YouTubeRepository
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Titles, channels and art for what another device names only by id, from the video details
 * lookup. Each id is asked once.
 */
@Singleton
class TrackDetails
    @Inject
    constructor(
        private val youtube: YouTubeRepository,
    ) {
        private val videos = ConcurrentHashMap<String, Video>()

        fun knownVideo(id: String): Video? = videos[id]

        suspend fun video(id: String): Video? = videos[id] ?: youtube.getVideo(id)?.also { videos[id] = it }
    }
