package com.pokerlanka.mixtube.player.cast

import com.google.common.truth.Truth.assertThat
import com.pokerlanka.mixtube.player.error.RecoveryStreams
import org.junit.Test

/** What a Cast device is offered for a video: the variants per cast mode, the audio beside them, and the muxed fallback, in order. */
class CastSourcesTest {
    private val ranges = CastSegmentRanges(init = 0L..740L, index = 741L..1560L)

    private fun audio(segmented: Boolean) =
        CastAudio(RecoveryStreams.url(140), "audio/mp4", 129_000, "mp4a.40.2", ranges.takeIf { segmented })

    @Test
    fun `a 4K AV1 video offers segmented AV1, segmented H264, whole-file H264, then the muxed stream`() {
        val plan =
            CastSources.plan(
                videoOnlyStreams =
                    listOf(
                        RecoveryStreams.h264(720, itag = 136),
                        RecoveryStreams.vp9(1440, itag = 271),
                        RecoveryStreams.av1(2160, itag = 401),
                        RecoveryStreams.h264(1080, itag = 137),
                    ),
                audioStreams = listOf(RecoveryStreams.opus(), RecoveryStreams.aac()),
                muxedStreams = listOf(RecoveryStreams.muxed(360)),
                currentPlayerUrl = null,
            )

        val av1 = CastStreamVariant(RecoveryStreams.url(401), 3840, 2160, 2_000_000, "video/mp4", "av01.0.12m.08", ranges)
        val h264 = CastStreamVariant(RecoveryStreams.url(137), 1920, 1080, 2_000_000, "video/mp4", "avc1.640028", ranges)
        assertThat(plan)
            .containsExactly(
                CastAttempt.Hls(CastMode.SEGMENTED_AV1, listOf(av1), audio(segmented = true)),
                CastAttempt.Hls(CastMode.SEGMENTED, listOf(h264), audio(segmented = true)),
                CastAttempt.Hls(CastMode.WHOLE_FILE, listOf(h264.copy(segmentRanges = null)), audio(segmented = false)),
                CastAttempt.Muxed(RecoveryStreams.url(18), "video/mp4"),
            ).inOrder()
    }

    @Test
    fun `AV1 no higher than the best H264 is never offered, and unranged streams skip the segmented mode`() {
        val plan =
            CastSources.plan(
                videoOnlyStreams = listOf(RecoveryStreams.av1(1080), RecoveryStreams.h264(1080, ranged = false)),
                audioStreams = listOf(RecoveryStreams.aac(ranged = false)),
                muxedStreams = emptyList(),
                currentPlayerUrl = "https://example.invalid/current.mp4",
            )

        assertThat(plan.map { it.mode }).containsExactly(CastMode.WHOLE_FILE, CastMode.MUXED).inOrder()
        val hls = plan.first() as CastAttempt.Hls
        assertThat(hls.variants.map { it.codec to it.segmentRanges }).containsExactly("avc1.640028" to null)
        assertThat(hls.audio.segmentRanges).isNull()
        assertThat(plan.last()).isEqualTo(CastAttempt.Muxed("https://example.invalid/current.mp4", "video/mp4"))
    }

    @Test
    fun `without an mp4 audio stream only the muxed stream is offered`() {
        val plan =
            CastSources.plan(
                videoOnlyStreams = listOf(RecoveryStreams.h264(1080)),
                audioStreams = listOf(RecoveryStreams.opus()),
                muxedStreams = listOf(RecoveryStreams.muxed(360)),
                currentPlayerUrl = null,
            )

        assertThat(plan).containsExactly(CastAttempt.Muxed(RecoveryStreams.url(18), "video/mp4"))
    }

    @Test
    fun `a video with nothing a Cast device can fetch is not cast`() {
        val plan =
            CastSources.plan(
                videoOnlyStreams = listOf(RecoveryStreams.vp9(1080)),
                audioStreams = listOf(RecoveryStreams.aac()),
                muxedStreams = emptyList(),
                currentPlayerUrl = "local://download/abc",
            )

        assertThat(plan).isEmpty()
    }

    @Test
    fun `a picked quality caps every variant, AV1 included`() {
        val plan =
            CastSources.plan(
                videoOnlyStreams =
                    listOf(
                        RecoveryStreams.h264(720, itag = 136),
                        RecoveryStreams.h264(1080, itag = 137),
                        RecoveryStreams.av1(2160, itag = 401),
                    ),
                audioStreams = listOf(RecoveryStreams.aac()),
                muxedStreams = emptyList(),
                currentPlayerUrl = null,
                maxHeight = 720,
            )

        val heights = plan.filterIsInstance<CastAttempt.Hls>().map { attempt -> attempt.mode to attempt.variants.single().height }
        assertThat(heights).containsExactly(CastMode.SEGMENTED to 720, CastMode.WHOLE_FILE to 720).inOrder()
    }

    @Test
    fun `a quality shorter than every stream sends the shortest`() {
        val plan =
            CastSources.plan(
                videoOnlyStreams = listOf(RecoveryStreams.h264(720, itag = 136), RecoveryStreams.h264(1080, itag = 137)),
                audioStreams = listOf(RecoveryStreams.aac()),
                muxedStreams = emptyList(),
                currentPlayerUrl = null,
                maxHeight = 144,
            )

        assertThat((plan.first() as CastAttempt.Hls).variants.single().height).isEqualTo(720)
    }
}
