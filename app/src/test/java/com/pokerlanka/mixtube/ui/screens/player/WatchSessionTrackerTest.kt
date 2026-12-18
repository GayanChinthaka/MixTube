package com.pokerlanka.mixtube.ui.screens.player

import android.content.Context
import com.google.common.truth.Truth.assertThat
import com.pokerlanka.mixtube.data.local.HomeFeedCacheRepository
import com.pokerlanka.mixtube.data.local.ViewHistory
import com.pokerlanka.mixtube.data.model.Video
import com.pokerlanka.mixtube.data.recommendation.InteractionType
import com.pokerlanka.mixtube.data.recommendation.MixTubeNeuroEngine
import com.pokerlanka.mixtube.data.repository.YouTubeRepository
import com.pokerlanka.mixtube.player.state.PlaybackCompletion
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

/**
 * Pins how a view is graded, when it counts for Watch again, and when the related prewarm is allowed to spend a request: one
 * terminal signal per video, thresholds that ignore navigation noise, and a prewarm that never
 * runs twice for the same video.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class WatchSessionTrackerTest {
    private val testDispatcher = StandardTestDispatcher()
    private val context: Context = mockk(relaxed = true)
    private val viewHistory: ViewHistory = mockk(relaxed = true)
    private val repository: YouTubeRepository = mockk(relaxed = true)
    private val homeFeedCacheRepository: HomeFeedCacheRepository = mockk(relaxed = true)
    private val videoStats: com.pokerlanka.mixtube.data.stats.VideoStatsRecorder = mockk(relaxed = true)
    private val trackerScope = CoroutineScope(testDispatcher)

    private var relatedLane: List<Video> = emptyList()
    private var richVideo: Video? = null

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        mockkObject(MixTubeNeuroEngine.Companion)
        every { MixTubeNeuroEngine.onVideoInteractionAsync(any(), any(), any(), any()) } just Runs
        coEvery { repository.getRelatedCandidates(any()) } returns emptyList()
    }

    @After
    fun tearDown() {
        trackerScope.cancel()
        Dispatchers.resetMain()
        unmockkAll()
    }

    private fun tracker(): WatchSessionTracker =
        WatchSessionTracker(
            context = context,
            viewHistory = viewHistory,
            repository = repository,
            homeFeedCacheRepository = homeFeedCacheRepository,
            videoStats = videoStats,
            scope = trackerScope,
            networkDispatcher = testDispatcher,
            shortsEnabled = { true },
            relatedVideosFor = { relatedLane },
            richVideoFor = { id -> richVideo?.takeIf { it.id == id } },
        )

    private fun WatchSessionTracker.report(
        videoId: String,
        positionMs: Long,
        durationMs: Long = 120_000L,
        isShort: Boolean = false,
    ) = savePlaybackPosition(
        videoId = videoId,
        positionMs = positionMs,
        durationMs = durationMs,
        title = "Title $videoId",
        thumbnailUrl = "https://example.invalid/$videoId.jpg",
        channelName = "Channel",
        channelId = "channel",
        isShort = isShort,
        isLocal = false,
    )

    @Test
    fun `an unknown duration earns no signal`() {
        assertThat(watchSignalFor(positionMs = 30_000L, durationMs = 0L)).isNull()
    }

    @Test
    fun `an instant bounce is navigation noise rather than a skip`() {
        assertThat(watchSignalFor(positionMs = 5_000L, durationMs = 120_000L)).isNull()
    }

    @Test
    fun `a real attempt abandoned under a fifth of the video is a skip`() {
        val signal = watchSignalFor(positionMs = 11_000L, durationMs = 120_000L)

        assertThat(signal?.type).isEqualTo(InteractionType.SKIPPED)
        assertThat(signal?.fractionWatched).isWithin(TOLERANCE).of(11_000f / 120_000f)
    }

    @Test
    fun `a fifth of the video or more is watched`() {
        val signal = watchSignalFor(positionMs = 24_000L, durationMs = 120_000L)

        assertThat(signal?.type).isEqualTo(InteractionType.WATCHED)
        assertThat(signal?.fractionWatched).isWithin(TOLERANCE).of(0.2f)
    }

    @Test
    fun `a finished session counts one view for Watch again`() =
        runTest(testDispatcher) {
            val tracker = tracker()

            tracker.report("v1", positionMs = 30_000L)
            tracker.report("v1", positionMs = 60_000L)
            tracker.finalizeActiveSession()
            advanceUntilIdle()

            verify(exactly = 1) { videoStats.onView("v1") }
        }

    @Test
    fun `a checkpoint counts the view once, not again at the end`() =
        runTest(testDispatcher) {
            val tracker = tracker()

            tracker.report("v1", positionMs = 30_000L)
            tracker.checkpoint()
            tracker.report("v1", positionMs = 40_000L)
            tracker.finalizeActiveSession()
            advanceUntilIdle()

            verify(exactly = 1) { videoStats.onView("v1") }
        }

    @Test
    fun `a skip, a bounce and a Short count no view`() =
        runTest(testDispatcher) {
            val tracker = tracker()

            tracker.report("skip", positionMs = 12_000L)
            tracker.report("bounce", positionMs = 4_000L)
            tracker.report("short", positionMs = 50_000L, durationMs = 60_000L, isShort = true)
            tracker.finalizeActiveSession()
            advanceUntilIdle()

            verify(exactly = 0) { videoStats.onView(any()) }
        }

    @Test
    fun `the session is graded once when the next video takes it over`() =
        runTest(testDispatcher) {
            val tracker = tracker()

            tracker.report("v1", positionMs = 30_000L)
            tracker.report("v1", positionMs = 60_000L)
            tracker.report("v2", positionMs = 1_000L)
            advanceUntilIdle()

            verify(exactly = 1) {
                MixTubeNeuroEngine.onVideoInteractionAsync(any(), match { it.id == "v1" }, InteractionType.WATCHED, any())
            }
        }

    @Test
    fun `finalising twice still reports the open session only once`() =
        runTest(testDispatcher) {
            val tracker = tracker()

            tracker.report("v1", positionMs = 30_000L)
            tracker.finalizeActiveSession()
            tracker.finalizeActiveSession()
            advanceUntilIdle()

            verify(exactly = 1) {
                MixTubeNeuroEngine.onVideoInteractionAsync(any(), match { it.id == "v1" }, any(), any())
            }
        }

    @Test
    fun `the rich video the screen still holds is graded instead of the session stub`() =
        runTest(testDispatcher) {
            richVideo = video("v1").copy(description = "rich")
            val tracker = tracker()

            tracker.report("v1", positionMs = 30_000L)
            tracker.finalizeActiveSession()
            advanceUntilIdle()

            verify(exactly = 1) {
                MixTubeNeuroEngine.onVideoInteractionAsync(any(), match { it.description == "rich" }, any(), any())
            }
        }

    @Test
    fun `a video's tags and description are still learned after the next video takes over`() =
        runTest(testDispatcher) {
            val tracker = tracker()

            richVideo = video("v1").copy(description = "rich", tags = listOf("guitar playalong"))
            tracker.report("v1", positionMs = 30_000L)
            tracker.report("v1", positionMs = 60_000L)
            richVideo = video("v2")
            tracker.report("v2", positionMs = 1_000L)
            advanceUntilIdle()

            verify(exactly = 1) {
                MixTubeNeuroEngine.onVideoInteractionAsync(
                    any(),
                    match { it.id == "v1" && it.description == "rich" && it.tags == listOf("guitar playalong") },
                    InteractionType.WATCHED,
                    any(),
                )
            }
        }

    @Test
    fun `an early position never spends a prewarm request`() =
        runTest(testDispatcher) {
            val tracker = tracker()

            tracker.report("v1", positionMs = 5_000L)
            advanceUntilIdle()

            coVerify(exactly = 0) { repository.getRelatedCandidates(any()) }
            coVerify(exactly = 0) { homeFeedCacheRepository.saveRelated(any(), any(), any()) }
        }

    @Test
    fun `the prewarm runs once per video and reuses the lane the screen already has`() =
        runTest(testDispatcher) {
            relatedLane = listOf(video("v2"), video("v1"), video("v2"))
            val tracker = tracker()

            tracker.report("v1", positionMs = 21_000L)
            tracker.report("v1", positionMs = 40_000L)
            advanceUntilIdle()

            coVerify(exactly = 0) { repository.getRelatedCandidates(any()) }
            coVerify(exactly = 1) {
                homeFeedCacheRepository.saveRelated(
                    "v1",
                    match<List<Video>> {
                        it.map { video -> video.id } ==
                            listOf("v2")
                    },
                    any(),
                )
            }
        }

    @Test
    fun `an empty lane falls back to one related request`() =
        runTest(testDispatcher) {
            coEvery { repository.getRelatedCandidates("v1") } returns listOf(video("v2"))
            val tracker = tracker()

            tracker.report("v1", positionMs = 21_000L)
            tracker.report("v1", positionMs = 40_000L)
            advanceUntilIdle()

            coVerify(exactly = 1) { repository.getRelatedCandidates("v1") }
            coVerify(exactly = 1) {
                homeFeedCacheRepository.saveRelated(
                    "v1",
                    match<List<Video>> {
                        it.map { video -> video.id } ==
                            listOf("v2")
                    },
                    any(),
                )
            }
        }

    private companion object {
        const val TOLERANCE = 0.0001f

        fun video(id: String): Video =
            Video(
                id = id,
                title = "Title $id",
                channelName = "Channel",
                channelId = "channel",
                thumbnailUrl = "https://example.invalid/$id.jpg",
                duration = 120,
                viewCount = 1L,
                uploadDate = "2026-01-01",
            )
    }

    @Test
    fun `a video that played to its end is recorded at its full length`() =
        runTest {
            tracker().markCompleted(PlaybackCompletion(videoId = "done", durationMs = 61_000L))
            testDispatcher.scheduler.advanceUntilIdle()

            coVerify(exactly = 1) { viewHistory.markCompleted("done", 61_000L) }
        }

    @Test
    fun `a position belongs to the video the player still holds`() {
        assertThat(positionBelongsTo(videoId = "a", playerVideoId = "a")).isTrue()
    }

    @Test
    fun `after autoplay moves on the old video's position is not its own`() {
        assertThat(positionBelongsTo(videoId = "a", playerVideoId = "b")).isFalse()
    }

    @Test
    fun `a closed player no longer holds any video, so the last position still saves`() {
        assertThat(positionBelongsTo(videoId = "a", playerVideoId = null)).isTrue()
    }
}
