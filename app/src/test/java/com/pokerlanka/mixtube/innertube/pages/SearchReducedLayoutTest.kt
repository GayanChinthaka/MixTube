package com.pokerlanka.mixtube.innertube.pages

import com.pokerlanka.mixtube.innertube.models.ArtistItem
import com.pokerlanka.mixtube.innertube.models.PlaylistItem
import com.pokerlanka.mixtube.innertube.models.SectionListRenderer
import com.pokerlanka.mixtube.innertube.models.SongItem
import com.pokerlanka.mixtube.innertube.pages.InnerTubeJson.PLAYLIST
import com.pokerlanka.mixtube.innertube.pages.InnerTubeJson.UNKNOWN
import com.pokerlanka.mixtube.innertube.pages.InnerTubeJson.bareBrowseRow
import com.pokerlanka.mixtube.innertube.pages.InnerTubeJson.bareSongRow
import com.pokerlanka.mixtube.innertube.pages.InnerTubeJson.musicShelf
import com.pokerlanka.mixtube.innertube.pages.InnerTubeJson.run
import com.pokerlanka.mixtube.innertube.pages.InnerTubeJson.separator
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * YouTube Music sometimes answers search with rows that leave out `playlistItemData`, the music
 * video type and the play overlay, and types artists and profiles alike as UNKNOWN (#1379).
 */
class SearchReducedLayoutTest {
    private val song = bareSongRow("NIma5XOxBq0", "Softcore", listOf(run("Song"), separator(), run("The Neighbourhood")))
    private val artist =
        bareBrowseRow(
            "UCWJOI5Z5hO1v9mI4CsRlyBg",
            UNKNOWN,
            "The Neighbourhood",
            listOf(run("Artist"), separator(), run("5.99M subscribers")),
            playlistId = "RDAOZ0cOGJpu9D",
        )
    private val profile = bareBrowseRow("UCyWJwbVZGJEI_Lu", UNKNOWN, "Softcore", listOf(run("Profile")))
    private val playlist =
        bareBrowseRow(
            "VLPLX4j5WdRpmtSM",
            PLAYLIST,
            "Softcore",
            listOf(run("Playlist"), separator(), run("Olivia"), separator(), run("92 songs")),
            playlistId = "PLX4j5WdRpmtSM",
            withMix = false,
        )

    @Test
    fun `the Songs filter keeps bare rows`() {
        val shelf = InnerTubeJson.search(listOf(musicShelf("Songs", listOf(song))))
        val rows =
            shelf.contents
                ?.tabbedSearchResultsRenderer
                ?.tabs
                ?.single()
                ?.tabRenderer
                ?.content
                ?.sectionListRenderer
                ?.contents
                ?.single()
                ?.musicShelfRenderer
                ?.contents
                .orEmpty()
                .mapNotNull { it.musicResponsiveListItemRenderer }

        assertEquals(listOf("NIma5XOxBq0"), rows.mapNotNull(SearchPage::toYTItem).map { it.id })
    }

    private fun filtered(row: String) = SearchPage.toYTItem(InnerTubeJson.decodeRow(row))

    @Test
    fun `an episode plays like a song, with its show as the artist`() {
        val item = filtered(InnerTubeJson.episodeRow("sJ097VJSZK4", "WTF episode", "Nov 20, 2020", "WTF")) as SongItem

        assertEquals("sJ097VJSZK4", item.id)
        assertEquals(listOf("WTF"), item.artists.map { it.name })
        assertEquals("MUSIC_VIDEO_TYPE_PODCAST_EPISODE", item.musicVideoType)
    }

    @Test
    fun `a podcast opens as the playlist of its episodes`() {
        val item = filtered(InnerTubeJson.podcastRow("MPSPPLE9uSpEn0Z8", "PLE9uSpEn0Z8", "Softcore Chaos", "Ella")) as PlaylistItem

        assertEquals("PLE9uSpEn0Z8", item.id)
        assertEquals("Ella", item.author?.name)
        assertEquals("PLE9uSpEn0Z8", item.playEndpoint?.playlistId)
    }

    @Test
    fun `a profile is kept as an artist without play actions`() {
        val item =
            filtered(
                bareBrowseRow("UC9Qgl4YBSc_jg81", InnerTubeJson.USER, "Softcore", listOf(run("Profile"), separator(), run("@softcore"))),
            ) as ArtistItem

        assertEquals("UC9Qgl4YBSc_jg81", item.id)
        assertTrue(item.isProfile)
        assertNull(item.shuffleEndpoint)
    }

    @Test
    fun `a chip bar without isSelected still parses, as on a podcast page`() {
        val header =
            Json {
                ignoreUnknownKeys = true
                explicitNulls = false
            }.decodeFromString(
                SectionListRenderer.Header.serializer(),
                """{"chipCloudRenderer":{"chips":[{"chipCloudChipRenderer":{"text":{"runs":[{"text":"All"}]},"navigationEndpoint":{}}}]}}""",
            )

        assertFalse(
            header.chipCloudRenderer
                ?.chips
                ?.single()
                ?.chipCloudChipRenderer
                ?.isSelected ?: true,
        )
    }
}
