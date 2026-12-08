package com.pokerlanka.mixtube.innertube.pages

import com.pokerlanka.mixtube.innertube.models.Album
import com.pokerlanka.mixtube.innertube.models.AlbumItem
import com.pokerlanka.mixtube.innertube.models.Artist
import com.pokerlanka.mixtube.innertube.models.MusicResponsiveHeaderRenderer
import com.pokerlanka.mixtube.innertube.models.MusicResponsiveListItemRenderer
import com.pokerlanka.mixtube.innertube.models.SongItem
import com.pokerlanka.mixtube.innertube.models.response.BrowseResponse
import com.pokerlanka.mixtube.innertube.models.splitBySeparator
import com.pokerlanka.mixtube.innertube.utils.parseTime

data class AlbumPage(
    val album: AlbumItem,
    val songs: List<SongItem>,
    val otherVersions: List<AlbumItem>,
    val durationText: String? = null,
) {
    companion object {
        fun otherVersions(
            response: BrowseResponse,
            album: AlbumItem,
        ): List<AlbumItem> {
            val albumArtistIds =
                album.artists
                    .orEmpty()
                    .mapNotNull { it.id }
                    .toSet()
            if (albumArtistIds.isEmpty()) return emptyList()
            return response.contents
                ?.twoColumnBrowseResultsRenderer
                ?.secondaryContents
                ?.sectionListRenderer
                ?.contents
                .orEmpty()
                .mapNotNull { it.musicCarouselShelfRenderer }
                .map { shelf ->
                    shelf.contents.mapNotNull { it.musicTwoRowItemRenderer }.mapNotNull(NewReleaseAlbumPage::fromMusicTwoRowItemRenderer)
                }.firstOrNull { versions ->
                    versions.isNotEmpty() &&
                        versions.all { version -> version.artists.orEmpty().any { it.id in albumArtistIds } }
                }.orEmpty()
        }

        fun durationText(header: MusicResponsiveHeaderRenderer?): String? =
            header
                ?.secondSubtitle
                ?.runs
                ?.splitBySeparator()
                ?.lastOrNull()
                ?.firstOrNull()
                ?.text

        fun isExplicit(header: MusicResponsiveHeaderRenderer?): Boolean =
            header?.subtitleBadge?.any { it.musicInlineBadgeRenderer?.icon?.iconType == "MUSIC_EXPLICIT_BADGE" } == true

        fun getTitle(response: BrowseResponse): String? {
            val title = getHeader(response)?.title ?: response.header?.musicDetailHeaderRenderer?.title
            return title?.runs?.firstOrNull()?.text
        }

        fun getThumbnail(response: BrowseResponse): String? =
            response.background?.musicThumbnailRenderer?.getThumbnailUrl() ?: response.header
                ?.musicDetailHeaderRenderer
                ?.thumbnail
                ?.croppedSquareThumbnailRenderer
                ?.getThumbnailUrl()

        private fun getHeader(response: BrowseResponse): MusicResponsiveHeaderRenderer? {
            val tabs =
                response.contents?.singleColumnBrowseResultsRenderer?.tabs
                    ?: response.contents?.twoColumnBrowseResultsRenderer?.tabs
            val section =
                tabs
                    ?.firstOrNull()
                    ?.tabRenderer
                    ?.content
                    ?.sectionListRenderer
                    ?.contents
                    ?.firstOrNull()
            val header = section?.musicResponsiveHeaderRenderer
            return header
        }

        fun getSong(
            renderer: MusicResponsiveListItemRenderer,
            album: AlbumItem? = null,
        ): SongItem? {
            return SongItem(
                id = renderer.videoId ?: return null,
                title = PageHelper.extractRuns(renderer.flexColumns, "MUSIC_VIDEO").firstOrNull()?.text ?: return null,
                artists =
                    PageHelper
                        .extractRuns(renderer.flexColumns, "MUSIC_PAGE_TYPE_ARTIST")
                        .map {
                            Artist(
                                name = it.text,
                                id = it.navigationEndpoint?.browseEndpoint?.browseId,
                            )
                        }.ifEmpty {
                            // Fallback to album artists if no artists found in song data
                            album?.artists ?: emptyList()
                        },
                album =
                    album?.let {
                        Album(it.title, it.browseId)
                    } ?: renderer.flexColumns.getOrNull(2)?.musicResponsiveListItemFlexColumnRenderer?.text?.runs?.firstOrNull()?.let {
                        Album(
                            name = it.text,
                            id = it.navigationEndpoint?.browseEndpoint?.browseId!!,
                        )
                    }!!,
                duration =
                    renderer.fixedColumns
                        ?.firstOrNull()
                        ?.musicResponsiveListItemFlexColumnRenderer
                        ?.text
                        ?.runs
                        ?.firstOrNull()
                        ?.text
                        ?.parseTime() ?: return null,
                musicVideoType = renderer.musicVideoType,
                thumbnail = renderer.thumbnail?.musicThumbnailRenderer?.getThumbnailUrl() ?: album?.thumbnail!!,
                explicit =
                    renderer.badges?.find {
                        it.musicInlineBadgeRenderer?.icon?.iconType == "MUSIC_EXPLICIT_BADGE"
                    } != null,
            )
        }
    }
}
