package com.pokerlanka.mixtube.player.cast

import com.pokerlanka.mixtube.player.stream.VideoCodecUtils
import com.pokerlanka.mixtube.player.stream.model.AudioStream
import com.pokerlanka.mixtube.player.stream.model.VideoStream

/**
 * The ways a video can be sent to a Cast device, best first: AV1 goes above 1080p but few devices
 * decode it, segmented fMP4 HLS starts in seconds, single-segment HLS downloads the whole file
 * first, and a pre-muxed stream is the last resort.
 */
internal enum class CastMode { SEGMENTED_AV1, SEGMENTED, WHOLE_FILE, MUXED }

/** The audio an HLS cast plays beside its video. */
internal data class CastAudio(
    val url: String,
    val mime: String,
    val bitrate: Int,
    val codec: String,
    val segmentRanges: CastSegmentRanges?,
)

/** One [CastMode] for one video, with the streams it sends. */
internal sealed interface CastAttempt {
    val mode: CastMode

    data class Hls(
        override val mode: CastMode,
        val variants: List<CastStreamVariant>,
        val audio: CastAudio,
    ) : CastAttempt

    data class Muxed(
        val url: String,
        val contentType: String,
    ) : CastAttempt {
        override val mode: CastMode get() = CastMode.MUXED
    }
}

internal object CastSources {
    private const val DEFAULT_VIDEO_BITRATE = 2_500_000
    private const val DEFAULT_AUDIO_BITRATE = 128_000
    private const val DEFAULT_VIDEO_CODEC = "avc1.64001F"
    private const val DEFAULT_AUDIO_CODEC = "mp4a.40.2"
    private const val MP4_VIDEO = "video/mp4"
    private const val MP4_AUDIO = "audio/mp4"

    /**
     * Every [CastAttempt] the streams allow, in the order to try them. [currentPlayerUrl], what the
     * player is playing now, stands in for a muxed stream; a download (local://) cannot be sent.
     * [maxHeight], when above 0, is the quality picked: no taller video is sent unless nothing is
     * that short. Empty when nothing can be cast.
     */
    fun plan(
        videoOnlyStreams: List<VideoStream>,
        audioStreams: List<AudioStream>,
        muxedStreams: List<VideoStream>,
        currentPlayerUrl: String?,
        maxHeight: Int = 0,
    ): List<CastAttempt> {
        val h264 = bestVariant(videoOnlyStreams, "h264", maxHeight)
        // H.264 stops at 1080p, so AV1 is only worth trying when it goes higher.
        val av1 =
            bestVariant(videoOnlyStreams, "av1", maxHeight)
                ?.takeIf { it.height > (h264?.height ?: 0) && (maxHeight <= 0 || it.height <= maxHeight) }
        val audio = bestAudio(audioStreams)
        val muxedUrl =
            (
                muxedStreams
                    .filter { it.height > 0 }
                    .tallestWithin(maxHeight)
                    ?.let { it.content ?: it.url } ?: currentPlayerUrl
            )?.takeIf { it.isNotEmpty() && !it.startsWith("local://") }

        val segmentedAudio = audio?.takeIf { it.segmentRanges != null }
        return listOfNotNull(
            if (h264 != null && av1?.segmentRanges != null && segmentedAudio != null) {
                CastAttempt.Hls(CastMode.SEGMENTED_AV1, listOf(av1), segmentedAudio)
            } else {
                null
            },
            if (h264?.segmentRanges != null && segmentedAudio != null) {
                CastAttempt.Hls(CastMode.SEGMENTED, listOf(h264), segmentedAudio)
            } else {
                null
            },
            if (h264 != null && audio != null) {
                CastAttempt.Hls(CastMode.WHOLE_FILE, listOf(h264.copy(segmentRanges = null)), audio.copy(segmentRanges = null))
            } else {
                null
            },
            muxedUrl?.let { CastAttempt.Muxed(it, MP4_VIDEO) },
        )
    }

    /** The tallest video of [codecKey] within [maxHeight]. A playlist carries one variant: devices fail ones that mix codecs. */
    private fun bestVariant(
        streams: List<VideoStream>,
        codecKey: String,
        maxHeight: Int,
    ): CastStreamVariant? =
        streams
            .filter { it.height > 0 && !(it.content ?: it.url).isNullOrEmpty() }
            .filter { VideoCodecUtils.codecKeyFromStream(it) == codecKey }
            .tallestWithin(maxHeight)
            ?.let { stream ->
                CastStreamVariant(
                    url = stream.content ?: stream.url.orEmpty(),
                    width = stream.width.takeIf { it > 0 } ?: (stream.height * 16 / 9),
                    height = stream.height,
                    bitrate = stream.bitrate.takeIf { it > 0 } ?: DEFAULT_VIDEO_BITRATE,
                    mime = MP4_VIDEO,
                    codec = stream.codec?.takeIf { it.isNotBlank() } ?: DEFAULT_VIDEO_CODEC,
                    segmentRanges = stream.castSegmentRanges(),
                )
            }

    /** The tallest stream no taller than [maxHeight] (any, at 0), or the shortest when every one is taller. */
    private fun List<VideoStream>.tallestWithin(maxHeight: Int): VideoStream? {
        val within = filter { maxHeight <= 0 || VideoCodecUtils.qualityHeightFromStream(it) <= maxHeight }
        return within.maxByOrNull { VideoCodecUtils.qualityHeightFromStream(it) }
            ?: minByOrNull { VideoCodecUtils.qualityHeightFromStream(it) }
    }

    /** The highest-bitrate MP4 audio; WebM audio cannot share an fMP4 HLS playlist. */
    private fun bestAudio(streams: List<AudioStream>): CastAudio? {
        val best =
            streams
                .filter {
                    val mime = it.format?.mimeType.orEmpty()
                    mime.contains("mp4") || mime.contains("m4a") || mime.contains("aac")
                }.maxByOrNull { it.bitrate } ?: return null
        val url = (best.content ?: best.url)?.takeIf { it.isNotEmpty() } ?: return null
        val mime = best.format?.mimeType.orEmpty()
        return CastAudio(
            url = url,
            mime = if (mime.contains("mp4") || mime.contains("m4a")) MP4_AUDIO else mime,
            bitrate = best.bitrate.takeIf { it > 0 } ?: DEFAULT_AUDIO_BITRATE,
            codec = best.codec?.takeIf { it.isNotBlank() } ?: DEFAULT_AUDIO_CODEC,
            segmentRanges = best.castSegmentRanges(),
        )
    }
}
