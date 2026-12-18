package com.pokerlanka.mixtube.innertube

import android.util.Log
import androidx.annotation.VisibleForTesting
import com.pokerlanka.mixtube.data.model.Comment
import com.pokerlanka.mixtube.data.model.VideoCollaborator
import com.pokerlanka.mixtube.innertube.models.AlbumItem
import com.pokerlanka.mixtube.innertube.models.Artist
import com.pokerlanka.mixtube.innertube.models.BrowseEndpoint
import com.pokerlanka.mixtube.innertube.models.GridRenderer
import com.pokerlanka.mixtube.innertube.models.MediaInfo
import com.pokerlanka.mixtube.innertube.models.MusicCarouselShelfRenderer
import com.pokerlanka.mixtube.innertube.models.MusicResponsiveHeaderRenderer
import com.pokerlanka.mixtube.innertube.models.MusicShelfRenderer
import com.pokerlanka.mixtube.innertube.models.PlaylistItem
import com.pokerlanka.mixtube.innertube.models.ReturnYouTubeDislikeResponse
import com.pokerlanka.mixtube.innertube.models.SearchSuggestions
import com.pokerlanka.mixtube.innertube.models.SongItem
import com.pokerlanka.mixtube.innertube.models.WatchEndpoint
import com.pokerlanka.mixtube.innertube.models.YouTubeClient
import com.pokerlanka.mixtube.innertube.models.YouTubeClient.Companion.WEB
import com.pokerlanka.mixtube.innertube.models.YouTubeClient.Companion.WEB_REMIX
import com.pokerlanka.mixtube.innertube.models.YouTubeLocale
import com.pokerlanka.mixtube.innertube.models.body.BrowseBody
import com.pokerlanka.mixtube.innertube.models.getContinuation
import com.pokerlanka.mixtube.innertube.models.getItems
import com.pokerlanka.mixtube.innertube.models.oddElements
import com.pokerlanka.mixtube.innertube.models.response.BrowseResponse
import com.pokerlanka.mixtube.innertube.models.response.ChannelVideosResponse
import com.pokerlanka.mixtube.innertube.models.response.CreatePlaylistResponse
import com.pokerlanka.mixtube.innertube.models.response.EditPlaylistResponse
import com.pokerlanka.mixtube.innertube.models.response.GetQueueResponse
import com.pokerlanka.mixtube.innertube.models.response.GetSearchSuggestionsResponse
import com.pokerlanka.mixtube.innertube.models.response.GetTranscriptResponse
import com.pokerlanka.mixtube.innertube.models.response.NextResponse
import com.pokerlanka.mixtube.innertube.models.response.PaidPromotionLabel
import com.pokerlanka.mixtube.innertube.models.response.PaidPromotionResponse
import com.pokerlanka.mixtube.innertube.models.response.PlayerResponse
import com.pokerlanka.mixtube.innertube.models.response.ResolveUrlResponse
import com.pokerlanka.mixtube.innertube.models.response.SearchResponse
import com.pokerlanka.mixtube.innertube.models.response.channelVideoCountText
import com.pokerlanka.mixtube.innertube.pages.AlbumPage
import com.pokerlanka.mixtube.innertube.pages.ArtistPage
import com.pokerlanka.mixtube.innertube.pages.BrowseResult
import com.pokerlanka.mixtube.innertube.pages.ChartsPage
import com.pokerlanka.mixtube.innertube.pages.ExplorePage
import com.pokerlanka.mixtube.innertube.pages.HomePage
import com.pokerlanka.mixtube.innertube.pages.LibraryContinuationPage
import com.pokerlanka.mixtube.innertube.pages.LibraryPage
import com.pokerlanka.mixtube.innertube.pages.LiveMetadataUpdate
import com.pokerlanka.mixtube.innertube.pages.MoodAndGenres
import com.pokerlanka.mixtube.innertube.pages.NewReleaseAlbumPage
import com.pokerlanka.mixtube.innertube.pages.NextPage
import com.pokerlanka.mixtube.innertube.pages.NextResult
import com.pokerlanka.mixtube.innertube.pages.PlaylistContinuationPage
import com.pokerlanka.mixtube.innertube.pages.PlaylistPage
import com.pokerlanka.mixtube.innertube.pages.RelatedPage
import com.pokerlanka.mixtube.innertube.pages.SearchPage
import com.pokerlanka.mixtube.innertube.pages.SearchResult
import com.pokerlanka.mixtube.innertube.pages.SearchSuggestionPage
import com.pokerlanka.mixtube.innertube.pages.VideoCommentsPage
import com.pokerlanka.mixtube.innertube.pages.VideoCommentsPanelHeader
import com.pokerlanka.mixtube.innertube.pages.VideoCommentsSection
import com.pokerlanka.mixtube.innertube.pages.VideoDescriptionPage
import com.pokerlanka.mixtube.innertube.pages.VideoPlaylistPage
import com.pokerlanka.mixtube.innertube.pages.channel.CHANNEL_SEARCH_FALLBACK_LANGUAGE
import com.pokerlanka.mixtube.innertube.pages.channel.ChannelAbout
import com.pokerlanka.mixtube.innertube.pages.channel.ChannelHeader
import com.pokerlanka.mixtube.innertube.pages.channel.ChannelPage
import com.pokerlanka.mixtube.innertube.pages.channel.ChannelShortsPage
import com.pokerlanka.mixtube.innertube.pages.channel.ChannelSortOption
import com.pokerlanka.mixtube.innertube.pages.channel.ChannelTabContent
import com.pokerlanka.mixtube.innertube.pages.channel.ChannelTabKind
import com.pokerlanka.mixtube.innertube.pages.channel.channelAboutContinuation
import com.pokerlanka.mixtube.innertube.pages.channel.parseChannelSearchResponse
import com.pokerlanka.mixtube.innertube.pages.channel.shouldSearchChannelInEnglish
import com.pokerlanka.mixtube.innertube.pages.channel.toChannelAbout
import com.pokerlanka.mixtube.innertube.pages.channel.toChannelHeader
import com.pokerlanka.mixtube.innertube.pages.channel.toChannelShortsPage
import com.pokerlanka.mixtube.innertube.pages.channel.toChannelTabContent
import com.pokerlanka.mixtube.innertube.pages.channel.toChannelTabs
import com.pokerlanka.mixtube.innertube.pages.explore.ExploreDestinationPage
import com.pokerlanka.mixtube.innertube.pages.explore.MusicVideoChart
import com.pokerlanka.mixtube.innertube.pages.explore.exploreShelves
import com.pokerlanka.mixtube.innertube.pages.explore.ranked
import com.pokerlanka.mixtube.innertube.pages.explore.toExploreDestinationShell
import com.pokerlanka.mixtube.innertube.pages.explore.trendingVideoChart
import com.pokerlanka.mixtube.innertube.pages.mixSeedVideoId
import com.pokerlanka.mixtube.innertube.pages.reel.ReelItem
import com.pokerlanka.mixtube.innertube.pages.reel.ReelLockup
import com.pokerlanka.mixtube.innertube.pages.reel.ReelParams
import com.pokerlanka.mixtube.innertube.pages.reel.ReelSequencePage
import com.pokerlanka.mixtube.innertube.pages.reel.toReelItem
import com.pokerlanka.mixtube.innertube.pages.reel.toReelLockups
import com.pokerlanka.mixtube.innertube.pages.reel.toReelSequencePage
import com.pokerlanka.mixtube.innertube.pages.renderer.CommunityCommentsPage
import com.pokerlanka.mixtube.innertube.pages.renderer.CommunityPostsPage
import com.pokerlanka.mixtube.innertube.pages.renderer.FeedItemOwner
import com.pokerlanka.mixtube.innertube.pages.renderer.FeedShelf
import com.pokerlanka.mixtube.innertube.pages.renderer.collaboratorDialog
import com.pokerlanka.mixtube.innertube.pages.renderer.toCommunityCommentsPage
import com.pokerlanka.mixtube.innertube.pages.renderer.toCommunityPostsPage
import com.pokerlanka.mixtube.innertube.pages.search.SearchResultsPage
import com.pokerlanka.mixtube.innertube.pages.search.SearchSuggestion
import com.pokerlanka.mixtube.innertube.pages.search.parseSearchSuggestions
import com.pokerlanka.mixtube.innertube.pages.search.toSearchResultsPage
import com.pokerlanka.mixtube.innertube.pages.toCommentRepliesPage
import com.pokerlanka.mixtube.innertube.pages.toLiveMetadataUpdate
import com.pokerlanka.mixtube.innertube.pages.toMixPlaylistPage
import com.pokerlanka.mixtube.innertube.pages.toTimedComments
import com.pokerlanka.mixtube.innertube.pages.toVideoCommentsPage
import com.pokerlanka.mixtube.innertube.pages.toVideoDescriptionPage
import com.pokerlanka.mixtube.innertube.pages.toVideoPlaylistPage
import com.pokerlanka.mixtube.innertube.pages.videoCommentsPanelHeader
import com.pokerlanka.mixtube.innertube.pages.videoCommentsSection
import com.pokerlanka.mixtube.utils.PerformanceDispatcher
import com.pokerlanka.mixtube.utils.avatarImageIdentityKey
import io.ktor.client.call.body
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.Proxy
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

/**
 * Parse useful data with [InnerTube] sending requests.
 * Modified from [ViMusic](https://github.com/vfsfitvnm/ViMusic)
 */
object YouTube {
    internal val innerTube = InnerTube()
    private const val CHANNEL_VIDEOS_PARAMS = "EgZ2aWRlb3PyBgQKAjoA"
    private const val CHANNEL_POSTS_PARAMS = "EgVwb3N0c_IGBAoCSgA="
    private const val CHANNEL_SHORTS_PARAMS = "EgZzaG9ydHPyBgUKA5oBAA=="

    /** The playlist header menu's "Show unavailable videos" view, which lists a Shorts grid in full. */
    const val PLAYLIST_SHOW_UNAVAILABLE_PARAMS = "wgYCCAA="

    var locale: YouTubeLocale
        get() = innerTube.locale
        set(value) {
            innerTube.locale = value
        }
    var visitorData: String?
        get() = innerTube.visitorData
        set(value) {
            innerTube.visitorData = value
        }
    var onVisitorDataChanged: ((String?) -> Unit)?
        get() = innerTube.onVisitorDataChanged
        set(value) {
            innerTube.onVisitorDataChanged = value
        }
    var dataSyncId: String?
        get() = innerTube.dataSyncId
        set(value) {
            innerTube.dataSyncId = value
        }
    var cookie: String?
        get() = innerTube.cookie
        set(value) {
            innerTube.cookie = value
        }
    var proxy: Proxy?
        get() = innerTube.proxy
        set(value) {
            innerTube.proxy = value
        }

    var proxyAuth: String?
        get() = innerTube.proxyAuth
        set(value) {
            innerTube.proxyAuth = value
        }
    var cacheDirectory: java.io.File?
        get() = innerTube.cacheDirectory
        set(value) {
            innerTube.cacheDirectory = value
        }
    var useLoginForBrowse: Boolean
        get() = innerTube.useLoginForBrowse
        set(value) {
            innerTube.useLoginForBrowse = value
        }

    /**
     * The signed-in youtube.com account, or null while signed out. Only the account features, the
     * viewer's own searches and the playback of a video refused to the anonymous player (a private
     * upload, for one) send it; every other request stays anonymous.
     */
    @Volatile
    var account: InnerTubeAccount? = null

    internal val signedInAccount: InnerTubeAccount?
        get() = account?.takeIf { it.isSignedIn }

    suspend fun searchSuggestions(query: String): Result<SearchSuggestions> =
        runCatching {
            val response = innerTube.getSearchSuggestions(WEB_REMIX, query).body<GetSearchSuggestionsResponse>()
            SearchSuggestions(
                queries =
                    response.contents
                        ?.getOrNull(0)
                        ?.searchSuggestionsSectionRenderer
                        ?.contents
                        ?.mapNotNull { content ->
                            content.searchSuggestionRenderer
                                ?.suggestion
                                ?.runs
                                ?.joinToString(separator = "") { it.text }
                        }.orEmpty(),
                recommendedItems =
                    response.contents
                        ?.getOrNull(1)
                        ?.searchSuggestionsSectionRenderer
                        ?.contents
                        ?.mapNotNull {
                            it.musicResponsiveListItemRenderer?.let { renderer ->
                                SearchSuggestionPage.fromMusicResponsiveListItemRenderer(renderer)
                            }
                        }.orEmpty(),
            )
        }

    suspend fun search(
        query: String,
        filter: SearchFilter,
    ): Result<SearchResult> =
        runCatching {
            val response = innerTube.search(WEB_REMIX, query, filter.value).body<SearchResponse>()
            // The results shelf is not always the last section: a "did you mean" or message can follow it.
            val shelf =
                response.contents
                    ?.tabbedSearchResultsRenderer
                    ?.tabs
                    ?.firstOrNull()
                    ?.tabRenderer
                    ?.content
                    ?.sectionListRenderer
                    ?.contents
                    ?.firstNotNullOfOrNull { it.musicShelfRenderer }
            SearchResult(
                items =
                    shelf
                        ?.contents
                        ?.getItems()
                        ?.mapNotNull(SearchPage::toYTItem)
                        .orEmpty(),
                continuation = shelf?.continuations?.getContinuation(),
            )
        }

    /** Reels matching [query], through the Shorts filter the search dialog itself sends. */
    suspend fun searchShorts(query: String): Result<List<ReelLockup>> =
        runCatching {
            ensureVisitorData()
            innerTube
                .webSearch(
                    client = currentWebClient(),
                    query = query,
                    params = ReelParams.SEARCH_SHORTS_FILTER,
                    anonymous = true,
                    includeVisitorData = true,
                ).body<JsonObject>()
                .toReelLockups()
        }.onFailure { Log.w("SearchShorts", "query='$query' failed: ${it.message}") }

    /** Typeahead suggestions for the video search bar, in the app's content language. */
    suspend fun videoSearchSuggestions(query: String): Result<List<SearchSuggestion>> =
        runCatching {
            parseSearchSuggestions(innerTube.searchSuggestions(query).bodyAsText())
        }

    /**
     * One page of video search. Filters and sorting ride in [params]; paging rides in [continuation].
     * [asAccount] runs it as the signed-in account, if there is one, so it reaches what the account
     * may see (age-restricted results among them) and lands in its search history; only the
     * viewer's own searches ask for that.
     */
    suspend fun videoSearch(
        query: String,
        params: String? = null,
        continuation: String? = null,
        asAccount: Boolean = false,
    ): Result<SearchResultsPage> =
        runCatching {
            val account = signedInAccount?.takeIf { asAccount }
            if (account == null) ensureVisitorData()
            innerTube
                .webSearch(
                    client = currentWebClient(),
                    query = query.takeIf { continuation == null },
                    params = params?.takeIf { continuation == null },
                    continuation = continuation,
                    anonymous = true,
                    includeVisitorData = true,
                    account = account,
                ).body<JsonObject>()
                .toSearchResultsPage()
        }

    private suspend fun ensureVisitorData() {
        if (!visitorData.isNullOrBlank()) return
        visitorData()
            .getOrNull()
            ?.takeIf(String::isNotBlank)
            ?.let { visitorData = it }
    }

    @VisibleForTesting
    internal var webClientVersion = WebClientVersion(fetchServiceWorker = { innerTube.getWebServiceWorker() })

    internal suspend fun currentWebClient(): YouTubeClient = WEB.copy(clientVersion = webClientVersion.get(WEB.clientVersion))

    suspend fun searchContinuation(continuation: String): Result<SearchResult> =
        runCatching {
            val response = innerTube.search(WEB_REMIX, continuation = continuation).body<SearchResponse>()
            SearchResult(
                items =
                    response.continuationContents
                        ?.musicShelfContinuation
                        ?.contents
                        ?.mapNotNull {
                            SearchPage.toYTItem(it.musicResponsiveListItemRenderer)
                        }.orEmpty(),
                continuation =
                    response.continuationContents
                        ?.musicShelfContinuation
                        ?.continuations
                        ?.getContinuation(),
            )
        }

    /** A collaboration's channels and its avatar stack, read from one watch request. */
    suspend fun videoOwnerCredits(videoId: String): Result<Pair<List<VideoCollaborator>, List<String>>> =
        runCatching {
            val rawBody = innerTube.next(WEB, videoId, null, null, null, null, null).bodyAsText()
            val root =
                Json {
                    ignoreUnknownKeys = true
                    explicitNulls = false
                }.parseToJsonElement(rawBody)
            root.findVideoOwnerCollaborators() to root.findVideoOwnerAvatarStackUrls()
        }

    suspend fun videoCollaborators(videoId: String): Result<List<VideoCollaborator>> = videoOwnerCredits(videoId).map { it.first }

    private fun JsonElement.collectAvatarImageUrls(): List<String> {
        val urls = mutableListOf<String>()

        fun collect(element: JsonElement) {
            when (element) {
                is JsonArray -> {
                    element.forEach(::collect)
                }

                is JsonObject -> {
                    val url = (element["url"] as? JsonPrimitive)?.contentOrNull
                    if (!url.isNullOrBlank() && url.contains("yt3.ggpht.com")) {
                        urls += url
                    }
                    element.values.forEach(::collect)
                }

                else -> {
                    Unit
                }
            }
        }

        collect(this)
        return urls
            .distinctBy { it.avatarImageIdentityKey() }
            .take(5)
    }

    private fun JsonElement.findVideoOwnerAvatarStackUrls(): List<String> =
        when (this) {
            is JsonObject -> {
                val owner = this["videoOwnerRenderer"] as? JsonObject
                val ownerStack =
                    owner
                        ?.get("avatarStack")
                        ?.collectAvatarImageUrls()
                        .orEmpty()
                        .take(2)
                if (ownerStack.size > 1) {
                    ownerStack
                } else {
                    values
                        .firstNotNullOfOrNull { child ->
                            child.findVideoOwnerAvatarStackUrls().takeIf { it.size > 1 }
                        }.orEmpty()
                }
            }

            is JsonArray -> {
                firstNotNullOfOrNull { child ->
                    child.findVideoOwnerAvatarStackUrls().takeIf { it.size > 1 }
                }.orEmpty()
            }

            else -> {
                emptyList()
            }
        }

    private fun JsonElement.findVideoOwnerCollaborators(): List<VideoCollaborator> =
        when (this) {
            is JsonObject -> {
                val owner = this["videoOwnerRenderer"] as? JsonObject
                val collaborators = owner?.get("navigationEndpoint").collaboratorDialog()
                if (collaborators.size > 1) {
                    collaborators
                } else {
                    values
                        .firstNotNullOfOrNull { child ->
                            child.findVideoOwnerCollaborators().takeIf { it.size > 1 }
                        }.orEmpty()
                }
            }

            is JsonArray -> {
                firstNotNullOfOrNull { child ->
                    child.findVideoOwnerCollaborators().takeIf { it.size > 1 }
                }.orEmpty()
            }

            else -> {
                emptyList()
            }
        }

    // ── Channel (native InnerTube) ─────────────────────

    /**
     * A channel's landing page: header, the tabs it actually has, and the tab YouTube returned with
     * it. [idOrHandle] must be a channel id in practice: browse answers 400 to an @handle, which
     * would need a resolve request first.
     */
    suspend fun channel(idOrHandle: String): Result<ChannelPage> =
        runCatching {
            val response = channelBrowseJson(browseId = idOrHandle)
            val about =
                response
                    .channelAboutContinuation()
                    ?.let { token -> runCatching { channelBrowseJson(continuation = token).toChannelAbout() }.getOrNull() }
            response.toChannelPage(response.toChannelHeader(idOrHandle).mergedWith(about))
        }

    private val resolvedChannelIds = ConcurrentHashMap<String, String>()

    /**
     * The channel id behind an @handle, `/c/` or `/user/` link, which browse cannot open directly.
     * Kept for the process: a channel page and its Shorts feed both resolve the same link.
     */
    suspend fun resolveChannelId(url: String): Result<String> =
        runCatching {
            resolvedChannelIds[url]?.let { return@runCatching it }
            val channelId =
                innerTube
                    .resolveUrl(WEB, url)
                    .body<ResolveUrlResponse>()
                    .endpoint
                    ?.browseEndpoint
                    ?.browseId
                    ?.takeIf { it.startsWith("UC") }
                    ?: error("No channel behind $url")
            resolvedChannelIds[url] = channelId
            channelId
        }

    /** [channel] without the About request, for callers that only need the header and the tabs. */
    suspend fun channelLanding(channelId: String): Result<ChannelPage> =
        runCatching {
            val response = channelBrowseJson(browseId = channelId)
            response.toChannelPage(response.toChannelHeader(channelId))
        }

    private fun JsonElement.toChannelPage(header: ChannelHeader): ChannelPage {
        val tabs = toChannelTabs()
        return ChannelPage(
            header = header,
            tabs = tabs,
            initialTab =
                tabs
                    .firstOrNull { it.selected }
                    ?.let { tab -> toChannelTabContent(tab.kind, header.toOwner()) },
        )
    }

    suspend fun channelTab(
        browseId: String,
        params: String,
        owner: FeedItemOwner = FeedItemOwner(id = browseId),
        kind: ChannelTabKind = ChannelTabKind.Unknown,
    ): Result<ChannelTabContent> =
        runCatching {
            channelBrowseJson(browseId = browseId, params = params).toChannelTabContent(kind, owner)
        }

    /** Serves paging and sort switching alike — a sort chip's token is just another continuation. */
    suspend fun channelTabContinuation(
        continuation: String,
        owner: FeedItemOwner,
        kind: ChannelTabKind = ChannelTabKind.Unknown,
    ): Result<ChannelTabContent> =
        runCatching {
            channelBrowseJson(continuation = continuation).toChannelTabContent(kind, owner)
        }

    private suspend fun channelBrowseJson(
        browseId: String? = null,
        params: String? = null,
        continuation: String? = null,
    ): JsonElement {
        // Channel rows carry server-rendered times ("Scheduled for 9/16/26, 6:45 PM"); the WEB
        // client's zero offset would print them in UTC.
        val response =
            innerTube.channelBrowse(
                client = currentWebClient().copy(utcOffsetMinutes = localUtcOffsetMinutes()),
                channelId = browseId,
                params = params,
                continuation = continuation,
            )
        return Json.parseToJsonElement(response.bodyAsText())
    }

    private fun localUtcOffsetMinutes(): Int =
        ZoneId
            .systemDefault()
            .rules
            .getOffset(Instant.now())
            .totalSeconds / 60

    /**
     * The landing response carries a one-line description and nothing else about the channel; the
     * About panel is a separate continuation and is where the links, country, join date and totals
     * live.
     */
    private fun ChannelHeader.mergedWith(about: ChannelAbout?): ChannelHeader =
        if (about == null) {
            this
        } else {
            copy(
                description = about.description ?: description,
                subscriberCountText = about.subscriberCountText ?: subscriberCountText,
                videoCountText = about.videoCountText ?: videoCountText,
                joinedDateText = about.joinedDateText,
                viewCountText = about.viewCountText,
                countryText = about.countryText,
                canonicalUrl = about.canonicalUrl ?: canonicalUrl,
                links = about.links,
            )
        }

    private fun ChannelHeader.toOwner() = FeedItemOwner(id = id, name = title, avatarUrl = avatarUrl)

    // ── Channel-scoped video search (YouTube.com WEB API) ─────────────────────

    data class ChannelVideoSearchResult(
        val videos: List<com.pokerlanka.mixtube.data.model.Video>,
        val continuation: String?,
        val channelVideoCountText: String? = null,
        /** The tab's Latest/Popular/Oldest bar. Empty on a continuation, which carries no header. */
        val sorts: List<ChannelSortOption> = emptyList(),
    )

    /**
     * Search for videos within [channelId] matching [query].
     * Uses the YouTube.com WEB Innertube endpoint with a channel-scoped params filter.
     */
    suspend fun channelSearch(
        channelId: String,
        channelName: String,
        channelThumbnailUrl: String,
        query: String,
    ): Result<ChannelVideoSearchResult> =
        runCatching {
            suspend fun search(searchLocale: YouTubeLocale): ChannelVideoSearchResult {
                val httpResponse = innerTube.channelSearch(currentWebClient(), channelId, query, searchLocale = searchLocale)
                val rawBody = httpResponse.bodyAsText()
                val lenientJson =
                    Json {
                        ignoreUnknownKeys = true
                        explicitNulls = false
                    }
                val response = lenientJson.decodeFromString<com.pokerlanka.mixtube.innertube.models.response.ChannelSearchResponse>(rawBody)
                return parseChannelSearchResponse(response, channelId, channelName, channelThumbnailUrl)
            }
            val searchLocale = locale
            val first = search(searchLocale)
            if (!shouldSearchChannelInEnglish(first.videos.size, searchLocale.hl)) return@runCatching first
            Log.d("ChannelSearch", "no videos with hl=${searchLocale.hl}, asking again in English")
            search(searchLocale.copy(hl = CHANNEL_SEARCH_FALLBACK_LANGUAGE))
        }

    /**
     * A channel's Shorts tab, including its sort bar. Unlike the Videos and Live tabs this goes
     * through the native client rather than NewPipe, because NewPipe's `ChannelTabInfo` has no
     * notion of the Latest/Popular/Oldest chips and the tab is useless without them (#547).
     */
    suspend fun channelShorts(channelId: String): Result<ChannelShortsPage> = channelShortsPage(channelId = channelId)

    /** Serves both paging and sort switching — a sort chip's token is just another continuation. */
    suspend fun channelShortsContinuation(continuation: String): Result<ChannelShortsPage> = channelShortsPage(continuation = continuation)

    private suspend fun channelShortsPage(
        channelId: String? = null,
        continuation: String? = null,
    ): Result<ChannelShortsPage> =
        runCatching {
            val client = currentWebClient()
            val response =
                innerTube.channelBrowse(
                    client = client,
                    channelId = channelId,
                    params = CHANNEL_SHORTS_PARAMS.takeIf { continuation == null },
                    continuation = continuation,
                )
            Json
                .parseToJsonElement(response.bodyAsText())
                .jsonObject
                .toChannelShortsPage()
        }

    /**
     * An explore destination's landing page, emitted as it is mapped: the tabs first, then one more
     * shelf each time. `FEtrending` and `FEexplore` are dead — see
     * [com.pokerlanka.mixtube.innertube.pages.explore.ExploreDestination].
     *
     * The whole page arrives in a single browse response, so this cannot paint before the body
     * lands; what it takes off first paint is the mapping of every shelf after the first, which on
     * a destination runs to hundreds of items. That mapping and the parse it walks both stay off
     * the collector's thread.
     */
    fun exploreDestination(
        browseId: String,
        params: String? = null,
    ): Flow<ExploreDestinationPage> =
        flow {
            val response = channelBrowseJson(browseId = browseId, params = params)
            val shell = response.toExploreDestinationShell()
            emit(shell)
            val shelves = mutableListOf<FeedShelf>()
            response.exploreShelves(shell.owner).forEach { shelf ->
                shelves += shelf
                emit(shell.copy(shelves = shelves.toList()))
            }
        }.flowOn(PerformanceDispatcher.parsing)

    /**
     * A country's trending music videos: YouTube Music's charts page for [country] names the chart
     * playlist, and the playlist browse gives its rows. Two requests, both on hosts that serve
     * anonymous clients.
     */
    suspend fun musicVideoChart(country: String): Result<MusicVideoChart> =
        runCatching {
            val playlist =
                getChartsPage(country.uppercase()).getOrThrow().trendingVideoChart()
                    ?: return@runCatching MusicVideoChart(title = "")
            val page = videoPlaylistPage(playlist.id).getOrThrow()
            MusicVideoChart(title = playlist.title, entries = page.videos.ranked())
        }

    suspend fun communityPosts(
        channelId: String,
        channelName: String,
        channelThumbnailUrl: String,
    ): Result<CommunityPostsPage> = communityPostsPage(channelId, channelName, channelThumbnailUrl)

    suspend fun communityPostsContinuation(
        continuation: String,
        channelName: String,
        channelThumbnailUrl: String,
    ): Result<CommunityPostsPage> =
        communityPostsPage(
            channelId = "",
            channelName = channelName,
            channelThumbnailUrl = channelThumbnailUrl,
            continuation = continuation,
        )

    suspend fun communityPostComments(
        postId: String,
        params: String?,
    ): Result<CommunityCommentsPage> =
        runCatching {
            val initial = communityPostCommentsPage(postId = postId, params = params)
            if (initial.comments.isNotEmpty() || initial.continuation == null) {
                initial
            } else {
                val commentsPage = communityPostCommentsPage(continuation = initial.continuation)
                commentsPage.copy(
                    commentCountText = commentsPage.commentCountText ?: initial.commentCountText,
                )
            }
        }

    suspend fun communityPostCommentsContinuation(continuation: String): Result<CommunityCommentsPage> =
        runCatching {
            communityPostCommentsPage(continuation = continuation)
        }

    /**
     * A YouTube playlist's first page when [continuation] is null, otherwise the page it points to.
     * [params] picks a view of the first page, such as [PLAYLIST_SHOW_UNAVAILABLE_PARAMS].
     */
    suspend fun videoPlaylistPage(
        playlistId: String,
        continuation: String? = null,
        params: String? = null,
    ): Result<VideoPlaylistPage> =
        runCatching {
            val response =
                innerTube.channelBrowse(
                    client = WEB,
                    channelId = "VL$playlistId".takeIf { continuation == null },
                    params = params.takeIf { continuation == null },
                    continuation = continuation,
                )
            Json.parseToJsonElement(response.bodyAsText()).toVideoPlaylistPage()
        }

    /** A mix's queue, which is the only list of it: the playlist browse refuses mixes. */
    suspend fun mixPlaylistPage(playlistId: String): Result<VideoPlaylistPage> =
        runCatching {
            val response = innerTube.nextMix(mixSeedVideoId(playlistId), playlistId)
            Json.parseToJsonElement(response.bodyAsText()).toMixPlaylistPage()
        }

    private suspend fun communityPostsPage(
        channelId: String,
        channelName: String,
        channelThumbnailUrl: String,
        continuation: String? = null,
    ): Result<CommunityPostsPage> =
        runCatching {
            val client = currentWebClient()
            val response =
                innerTube.channelBrowse(
                    client = client,
                    channelId = channelId.takeIf { continuation == null },
                    params = CHANNEL_POSTS_PARAMS.takeIf { continuation == null },
                    continuation = continuation,
                )
            Json.parseToJsonElement(response.bodyAsText()).toCommunityPostsPage(
                fallbackAuthorName = channelName,
                fallbackAuthorAvatarUrl = channelThumbnailUrl,
            )
        }

    private suspend fun communityPostCommentsPage(
        postId: String? = null,
        params: String? = null,
        continuation: String? = null,
    ): CommunityCommentsPage {
        val client = currentWebClient()
        val response =
            innerTube.postCommentsBrowse(
                client = client,
                postId = postId,
                params = params,
                continuation = continuation,
            )
        return Json.parseToJsonElement(response.bodyAsText()).toCommunityCommentsPage()
    }

    private fun ChannelVideosResponse.SimpleText.textValue(): String? = simpleText ?: runs?.joinToString("") { it.text.orEmpty() }

    private fun ChannelVideosResponse.VideoRenderer.channelAvatarUrls(fallback: String): List<String> {
        val supported = channelThumbnailSupportedRenderers
        val stackAvatars =
            listOfNotNull(
                avatarStackViewModel,
                supported?.avatarStackViewModel,
                supported?.channelThumbnailWithLinkRenderer?.avatarStack?.avatarStackViewModel,
            ).flatMap { stack ->
                stack.avatars.orEmpty().mapNotNull { avatar ->
                    avatar.avatarViewModel
                        ?.image
                        ?.sources
                        ?.maxByOrNull { maxOf(it.width ?: 0, it.height ?: 0) }
                        ?.url
                }
            }
        val linkedAvatar =
            supported
                ?.channelThumbnailWithLinkRenderer
                ?.thumbnail
                ?.thumbnails
                ?.maxByOrNull { maxOf(it.width ?: 0, it.height ?: 0) }
                ?.url

        return (stackAvatars + linkedAvatar + fallback)
            .filter { !it.isNullOrBlank() }
            .distinctBy { it.avatarImageIdentityKey() }
            .take(2)
            .filterNotNull()
    }

    suspend fun album(
        browseId: String,
        withSongs: Boolean = true,
    ): Result<AlbumPage> =
        runCatching {
            val response = innerTube.browse(WEB_REMIX, browseId).body<BrowseResponse>()
            if (browseId.contains("FEmusic_library_privately_owned_release_detail")) {
                val playlistId =
                    response.header
                        ?.musicDetailHeaderRenderer
                        ?.menu
                        ?.menuRenderer
                        ?.topLevelButtons
                        ?.firstOrNull()
                        ?.buttonRenderer
                        ?.navigationEndpoint
                        ?.watchPlaylistEndpoint
                        ?.playlistId!!
                val albumItem =
                    AlbumItem(
                        browseId = browseId,
                        playlistId = playlistId,
                        title =
                            response.header.musicDetailHeaderRenderer.title.runs
                                ?.firstOrNull()
                                ?.text!!,
                        artists =
                            response.header.musicDetailHeaderRenderer.subtitle.runs?.filter { it.navigationEndpoint != null }?.map {
                                Artist(
                                    name = it.text,
                                    id = it.navigationEndpoint?.browseEndpoint?.browseId,
                                )
                            },
                        year =
                            response.header.musicDetailHeaderRenderer.subtitle.runs
                                ?.lastOrNull()
                                ?.text
                                ?.toIntOrNull(),
                        thumbnail =
                            response.header.musicDetailHeaderRenderer.thumbnail.croppedSquareThumbnailRenderer
                                ?.thumbnail
                                ?.thumbnails
                                ?.lastOrNull()!!
                                .url,
                        explicit = false,
                    )
                return@runCatching AlbumPage(
                    album = albumItem,
                    songs =
                        response.contents
                            ?.singleColumnBrowseResultsRenderer
                            ?.tabs
                            ?.firstOrNull()
                            ?.tabRenderer
                            ?.content
                            ?.sectionListRenderer
                            ?.contents
                            ?.firstOrNull()
                            ?.musicShelfRenderer
                            ?.contents
                            ?.getItems()
                            ?.mapNotNull {
                                AlbumPage.getSong(it, albumItem)
                            }!!
                            .toMutableList(),
                    otherVersions = emptyList(),
                )
            } else {
                val header =
                    response.contents
                        ?.twoColumnBrowseResultsRenderer
                        ?.tabs
                        ?.firstOrNull()
                        ?.tabRenderer
                        ?.content
                        ?.sectionListRenderer
                        ?.contents
                        ?.firstOrNull()
                        ?.musicResponsiveHeaderRenderer
                val playlistId =
                    response.microformat
                        ?.microformatDataRenderer
                        ?.urlCanonical
                        ?.substringAfterLast('=')!!
                val albumItem =
                    AlbumItem(
                        browseId = browseId,
                        playlistId = playlistId,
                        title =
                            response.contents
                                ?.twoColumnBrowseResultsRenderer
                                ?.tabs
                                ?.firstOrNull()
                                ?.tabRenderer
                                ?.content
                                ?.sectionListRenderer
                                ?.contents
                                ?.firstOrNull()
                                ?.musicResponsiveHeaderRenderer
                                ?.title
                                ?.runs
                                ?.firstOrNull()
                                ?.text!!,
                        artists =
                            response.contents.twoColumnBrowseResultsRenderer.tabs
                                .firstOrNull()
                                ?.tabRenderer
                                ?.content
                                ?.sectionListRenderer
                                ?.contents
                                ?.firstOrNull()
                                ?.musicResponsiveHeaderRenderer
                                ?.straplineTextOne
                                ?.runs
                                ?.oddElements()
                                ?.map {
                                    Artist(
                                        name = it.text,
                                        id = it.navigationEndpoint?.browseEndpoint?.browseId,
                                    )
                                }!!,
                        year =
                            response.contents.twoColumnBrowseResultsRenderer.tabs
                                .firstOrNull()
                                ?.tabRenderer
                                ?.content
                                ?.sectionListRenderer
                                ?.contents
                                ?.firstOrNull()
                                ?.musicResponsiveHeaderRenderer
                                ?.subtitle
                                ?.runs
                                ?.lastOrNull()
                                ?.text
                                ?.toIntOrNull(),
                        thumbnail =
                            response.contents.twoColumnBrowseResultsRenderer.tabs
                                .firstOrNull()
                                ?.tabRenderer
                                ?.content
                                ?.sectionListRenderer
                                ?.contents
                                ?.firstOrNull()
                                ?.musicResponsiveHeaderRenderer
                                ?.thumbnail
                                ?.musicThumbnailRenderer
                                ?.thumbnail
                                ?.thumbnails
                                ?.lastOrNull()
                                ?.url!!,
                        explicit = AlbumPage.isExplicit(header),
                    )
                return@runCatching AlbumPage(
                    album = albumItem,
                    songs =
                        if (withSongs) {
                            albumSongs(
                                playlistId,
                                albumItem,
                            ).getOrThrow()
                        } else {
                            emptyList()
                        },
                    otherVersions = AlbumPage.otherVersions(response, albumItem),
                    durationText = AlbumPage.durationText(header),
                )
            }
        }

    suspend fun albumSongs(
        playlistId: String,
        album: AlbumItem? = null,
    ): Result<List<SongItem>> =
        runCatching {
            var response = innerTube.browse(WEB_REMIX, "VL$playlistId").body<BrowseResponse>()

            val twoColumnRenderer = response.contents?.twoColumnBrowseResultsRenderer
            val secondaryContents = twoColumnRenderer?.secondaryContents
            val sectionList = secondaryContents?.sectionListRenderer
            val firstContent = sectionList?.contents?.firstOrNull()
            val playlistShelf = firstContent?.musicPlaylistShelfRenderer

            val songs =
                playlistShelf
                    ?.contents
                    ?.getItems()
                    ?.mapNotNull {
                        AlbumPage.getSong(it, album)
                    }!!
                    .toMutableList()
            var continuation = playlistShelf?.contents?.getContinuation()
            val seenContinuations = mutableSetOf<String>()
            var requestCount = 0
            val maxRequests = 50 // Prevent excessive API calls

            while (continuation != null && requestCount < maxRequests) {
                // Prevent infinite loops by tracking seen continuations
                if (continuation in seenContinuations) {
                    break
                }
                seenContinuations.add(continuation)
                requestCount++

                response =
                    innerTube
                        .browse(
                            client = WEB_REMIX,
                            continuation = continuation,
                        ).body<BrowseResponse>()
                songs +=
                    response.onResponseReceivedActions
                        ?.firstOrNull()
                        ?.appendContinuationItemsAction
                        ?.continuationItems
                        ?.getItems()
                        ?.mapNotNull {
                            AlbumPage.getSong(it, album)
                        }.orEmpty()
                continuation =
                    response.continuationContents
                        ?.musicPlaylistShelfContinuation
                        ?.continuations
                        ?.getContinuation()
            }
            songs
        }

    suspend fun artist(browseId: String): Result<ArtistPage> =
        runCatching {
            ArtistPage.fromBrowseResponse(browseId, innerTube.browse(WEB_REMIX, browseId).body<BrowseResponse>())
        }

    // A podcast's playlist page lists its episodes but has no header; the show page has one.
    private suspend fun podcastHeader(playlistId: String): MusicResponsiveHeaderRenderer? =
        runCatching {
            innerTube
                .browse(client = WEB_REMIX, browseId = "MPSP$playlistId", setLogin = true)
                .body<BrowseResponse>()
                .contents
                ?.twoColumnBrowseResultsRenderer
                ?.tabs
                ?.firstOrNull()
                ?.tabRenderer
                ?.content
                ?.sectionListRenderer
                ?.contents
                ?.firstOrNull()
                ?.musicResponsiveHeaderRenderer
        }.getOrNull()

    suspend fun playlist(playlistId: String): Result<PlaylistPage> =
        runCatching {
            val response =
                innerTube
                    .browse(
                        client = WEB_REMIX,
                        browseId = "VL$playlistId",
                        setLogin = true,
                    ).body<BrowseResponse>()
            val base =
                response.contents
                    ?.twoColumnBrowseResultsRenderer
                    ?.tabs
                    ?.firstOrNull()
                    ?.tabRenderer
                    ?.content
                    ?.sectionListRenderer
                    ?.contents
                    ?.firstOrNull()
            val header =
                base?.musicResponsiveHeaderRenderer
                    ?: base?.musicEditablePlaylistDetailHeaderRenderer?.header?.musicResponsiveHeaderRenderer
                    ?: podcastHeader(playlistId)

            val editable = base?.musicEditablePlaylistDetailHeaderRenderer != null

            PlaylistPage(
                playlist =
                    PlaylistItem(
                        id = playlistId,
                        title =
                            header
                                ?.title
                                ?.runs
                                ?.firstOrNull()
                                ?.text!!,
                        author =
                            header.straplineTextOne?.runs?.firstOrNull()?.let {
                                Artist(
                                    name = it.text,
                                    id = it.navigationEndpoint?.browseEndpoint?.browseId,
                                )
                            },
                        songCountText =
                            header.secondSubtitle
                                ?.runs
                                ?.firstOrNull()
                                ?.text,
                        thumbnail =
                            header.thumbnail
                                ?.musicThumbnailRenderer
                                ?.thumbnail
                                ?.thumbnails
                                ?.lastOrNull()
                                ?.url!!,
                        playEndpoint = null,
                        shuffleEndpoint =
                            header.buttons
                                .lastOrNull()
                                ?.menuRenderer
                                ?.items
                                ?.firstOrNull()
                                ?.menuNavigationItemRenderer
                                ?.navigationEndpoint
                                ?.watchPlaylistEndpoint,
                        radioEndpoint =
                            header.buttons
                                .getOrNull(2)
                                ?.menuRenderer
                                ?.items
                                ?.find {
                                    it.menuNavigationItemRenderer?.icon?.iconType == "MIX"
                                }?.menuNavigationItemRenderer
                                ?.navigationEndpoint
                                ?.watchPlaylistEndpoint,
                        isEditable = editable,
                    ),
                songs =
                    response.contents
                        ?.twoColumnBrowseResultsRenderer
                        ?.secondaryContents
                        ?.sectionListRenderer
                        ?.contents
                        ?.firstOrNull()
                        ?.musicPlaylistShelfRenderer
                        ?.contents
                        ?.getItems()
                        ?.mapNotNull {
                            PlaylistPage.fromMusicResponsiveListItemRenderer(it)
                        } ?: emptyList(),
                songsContinuation =
                    response.contents
                        ?.twoColumnBrowseResultsRenderer
                        ?.secondaryContents
                        ?.sectionListRenderer
                        ?.contents
                        ?.firstOrNull()
                        ?.musicPlaylistShelfRenderer
                        ?.contents
                        ?.getContinuation(),
                continuation =
                    response.contents
                        ?.twoColumnBrowseResultsRenderer
                        ?.secondaryContents
                        ?.sectionListRenderer
                        ?.continuations
                        ?.getContinuation(),
                trackCount = PlaylistPage.trackCountFrom(header.secondSubtitle),
            )
        }

    suspend fun playlistContinuation(continuation: String): Result<PlaylistContinuationPage> =
        runCatching {
            val response =
                innerTube
                    .browse(
                        client = WEB_REMIX,
                        continuation = continuation,
                        browseId = "",
                        setLogin = true,
                    ).body<BrowseResponse>()

            val mainContents =
                response.continuationContents
                    ?.sectionListContinuation
                    ?.contents
                    ?.flatMap { it.musicPlaylistShelfRenderer?.contents.orEmpty() }
                    ?: emptyList()

            val appendedContents =
                response.onResponseReceivedActions
                    ?.firstOrNull()
                    ?.appendContinuationItemsAction
                    ?.continuationItems
                    .orEmpty()

            val allContents = mainContents + appendedContents

            val songs =
                allContents
                    .mapNotNull { it.musicResponsiveListItemRenderer }
                    .mapNotNull { PlaylistPage.fromMusicResponsiveListItemRenderer(it) }

            val nextContinuation =
                response.continuationContents
                    ?.sectionListContinuation
                    ?.continuations
                    ?.getContinuation()
                    ?: response.continuationContents
                        ?.musicPlaylistShelfContinuation
                        ?.continuations
                        ?.getContinuation()
                    ?: response.continuationContents
                        ?.musicShelfContinuation
                        ?.continuations
                        ?.getContinuation()
                    ?: response.onResponseReceivedActions
                        ?.firstOrNull()
                        ?.appendContinuationItemsAction
                        ?.continuationItems
                        ?.getContinuation()

            PlaylistContinuationPage(
                songs = songs,
                continuation = nextContinuation,
            )
        }

    suspend fun home(
        continuation: String? = null,
        browseId: String = "FEmusic_home",
        params: String? = null,
    ): Result<HomePage> =
        runCatching {
            if (continuation != null) {
                return@runCatching homeContinuation(continuation).getOrThrow()
            }

            val response = innerTube.browse(WEB_REMIX, browseId = browseId, params = params).body<BrowseResponse>()
            val continuation =
                response.contents
                    ?.singleColumnBrowseResultsRenderer
                    ?.tabs
                    ?.firstOrNull()
                    ?.tabRenderer
                    ?.content
                    ?.sectionListRenderer
                    ?.continuations
                    ?.getContinuation()
            val sectionListRender =
                response.contents
                    ?.singleColumnBrowseResultsRenderer
                    ?.tabs
                    ?.firstOrNull()
                    ?.tabRenderer
                    ?.content
                    ?.sectionListRenderer
            val sections =
                sectionListRender
                    ?.contents!!
                    .mapNotNull { it.musicCarouselShelfRenderer }
                    .mapNotNull {
                        HomePage.Section.fromMusicCarouselShelfRenderer(it, chipPage = params != null)
                    }.toMutableList()
            val chips =
                sectionListRender.header
                    ?.chipCloudRenderer
                    ?.chips
                    ?.mapNotNull { HomePage.Chip.fromChipCloudChipRenderer(it) }
            HomePage(chips, sections, continuation)
        }

    private suspend fun homeContinuation(continuation: String): Result<HomePage> =
        runCatching {
            val response =
                innerTube.browse(WEB_REMIX, continuation = continuation).body<BrowseResponse>()
            val continuation =
                response.continuationContents
                    ?.sectionListContinuation
                    ?.continuations
                    ?.getContinuation()
            HomePage(
                null,
                response.continuationContents
                    ?.sectionListContinuation
                    ?.contents
                    ?.mapNotNull { it.musicCarouselShelfRenderer }
                    ?.mapNotNull {
                        HomePage.Section.fromMusicCarouselShelfRenderer(it)
                    }.orEmpty(),
                continuation,
            )
        }

    suspend fun explore(): Result<ExplorePage> =
        runCatching {
            val response = innerTube.browse(WEB_REMIX, browseId = "FEmusic_explore").body<BrowseResponse>()
            ExplorePage(
                newReleaseAlbums =
                    response.contents
                        ?.singleColumnBrowseResultsRenderer
                        ?.tabs
                        ?.firstOrNull()
                        ?.tabRenderer
                        ?.content
                        ?.sectionListRenderer
                        ?.contents
                        ?.find {
                            it.musicCarouselShelfRenderer
                                ?.header
                                ?.musicCarouselShelfBasicHeaderRenderer
                                ?.moreContentButton
                                ?.buttonRenderer
                                ?.navigationEndpoint
                                ?.browseEndpoint
                                ?.browseId == "FEmusic_new_releases_albums"
                        }?.musicCarouselShelfRenderer
                        ?.contents
                        ?.mapNotNull { it.musicTwoRowItemRenderer }
                        ?.mapNotNull(NewReleaseAlbumPage::fromMusicTwoRowItemRenderer)
                        .orEmpty(),
                moodAndGenres =
                    response.contents
                        ?.singleColumnBrowseResultsRenderer
                        ?.tabs
                        ?.firstOrNull()
                        ?.tabRenderer
                        ?.content
                        ?.sectionListRenderer
                        ?.contents
                        ?.find {
                            it.musicCarouselShelfRenderer
                                ?.header
                                ?.musicCarouselShelfBasicHeaderRenderer
                                ?.moreContentButton
                                ?.buttonRenderer
                                ?.navigationEndpoint
                                ?.browseEndpoint
                                ?.browseId == "FEmusic_moods_and_genres"
                        }?.musicCarouselShelfRenderer
                        ?.contents
                        ?.mapNotNull { it.musicNavigationButtonRenderer }
                        ?.mapNotNull(MoodAndGenres.Companion::fromMusicNavigationButtonRenderer)
                        .orEmpty(),
            )
        }

    suspend fun newReleaseAlbums(): Result<List<AlbumItem>> =
        runCatching {
            val response = innerTube.browse(WEB_REMIX, browseId = "FEmusic_new_releases_albums").body<BrowseResponse>()
            response.contents
                ?.singleColumnBrowseResultsRenderer
                ?.tabs
                ?.firstOrNull()
                ?.tabRenderer
                ?.content
                ?.sectionListRenderer
                ?.contents
                ?.firstOrNull()
                ?.gridRenderer
                ?.items
                ?.mapNotNull { it.musicTwoRowItemRenderer }
                ?.mapNotNull(NewReleaseAlbumPage::fromMusicTwoRowItemRenderer)
                .orEmpty()
        }

    suspend fun moodAndGenres(): Result<List<MoodAndGenres>> =
        runCatching {
            val response = innerTube.browse(WEB_REMIX, browseId = "FEmusic_moods_and_genres").body<BrowseResponse>()
            response.contents
                ?.singleColumnBrowseResultsRenderer
                ?.tabs
                ?.firstOrNull()
                ?.tabRenderer
                ?.content
                ?.sectionListRenderer
                ?.contents!!
                .mapNotNull(MoodAndGenres.Companion::fromSectionListRendererContent)
        }

    suspend fun browse(
        browseId: String,
        params: String?,
    ): Result<BrowseResult> =
        runCatching {
            val response = innerTube.browse(WEB_REMIX, browseId = browseId, params = params).body<BrowseResponse>()
            BrowseResult(
                title =
                    response.header
                        ?.musicHeaderRenderer
                        ?.title
                        ?.runs
                        ?.firstOrNull()
                        ?.text,
                items =
                    response.contents
                        ?.singleColumnBrowseResultsRenderer
                        ?.tabs
                        ?.firstOrNull()
                        ?.tabRenderer
                        ?.content
                        ?.sectionListRenderer
                        ?.contents
                        ?.mapNotNull { content ->
                            when {
                                content.gridRenderer != null -> {
                                    BrowseResult.Item(
                                        title =
                                            content.gridRenderer.header
                                                ?.gridHeaderRenderer
                                                ?.title
                                                ?.runs
                                                ?.firstOrNull()
                                                ?.text,
                                        items =
                                            content.gridRenderer.items
                                                .mapNotNull(GridRenderer.Item::musicTwoRowItemRenderer)
                                                .mapNotNull(RelatedPage.Companion::fromMusicTwoRowItemRenderer),
                                    )
                                }

                                content.musicCarouselShelfRenderer != null -> {
                                    BrowseResult.Item(
                                        title =
                                            content.musicCarouselShelfRenderer.header
                                                ?.musicCarouselShelfBasicHeaderRenderer
                                                ?.title
                                                ?.runs
                                                ?.firstOrNull()
                                                ?.text,
                                        items =
                                            content.musicCarouselShelfRenderer.contents
                                                .mapNotNull(MusicCarouselShelfRenderer.Content::musicTwoRowItemRenderer)
                                                .mapNotNull(RelatedPage.Companion::fromMusicTwoRowItemRenderer),
                                    )
                                }

                                else -> {
                                    null
                                }
                            }
                        }.orEmpty(),
            )
        }

    suspend fun library(
        browseId: String,
        tabIndex: Int = 0,
    ) = runCatching {
        val response =
            innerTube
                .browse(
                    client = WEB_REMIX,
                    browseId = browseId,
                    setLogin = true,
                ).body<BrowseResponse>()

        val tabs = response.contents?.singleColumnBrowseResultsRenderer?.tabs

        val contents =
            if (tabs != null && tabs.size >= tabIndex) {
                tabs[tabIndex]
                    .tabRenderer.content
                    ?.sectionListRenderer
                    ?.contents
                    ?.firstOrNull()
            } else {
                null
            }

        when {
            contents?.gridRenderer != null -> {
                LibraryPage(
                    items =
                        contents.gridRenderer.items
                            .mapNotNull(GridRenderer.Item::musicTwoRowItemRenderer)
                            .mapNotNull { LibraryPage.fromMusicTwoRowItemRenderer(it) },
                    continuation = contents.gridRenderer.continuations?.getContinuation(),
                )
            }

            else -> { // contents?.musicShelfRenderer != null
                LibraryPage(
                    items =
                        contents
                            ?.musicShelfRenderer
                            ?.contents!!
                            .mapNotNull(MusicShelfRenderer.Content::musicResponsiveListItemRenderer)
                            .mapNotNull { LibraryPage.fromMusicResponsiveListItemRenderer(it) },
                    continuation = contents.musicShelfRenderer.continuations?.getContinuation(),
                )
            }
        }
    }

    suspend fun libraryContinuation(continuation: String) =
        runCatching {
            val response =
                innerTube
                    .browse(
                        client = WEB_REMIX,
                        continuation = continuation,
                        setLogin = true,
                    ).body<BrowseResponse>()

            val contents = response.continuationContents

            when {
                contents?.gridContinuation != null -> {
                    LibraryContinuationPage(
                        items =
                            contents.gridContinuation.items
                                .mapNotNull(GridRenderer.Item::musicTwoRowItemRenderer)
                                .mapNotNull { LibraryPage.fromMusicTwoRowItemRenderer(it) },
                        continuation = contents.gridContinuation.continuations?.getContinuation(),
                    )
                }

                else -> { // contents?.musicShelfContinuation != null
                    LibraryContinuationPage(
                        items =
                            contents
                                ?.musicShelfContinuation
                                ?.contents!!
                                .mapNotNull(MusicShelfRenderer.Content::musicResponsiveListItemRenderer)
                                .mapNotNull { LibraryPage.fromMusicResponsiveListItemRenderer(it) },
                        continuation = contents.musicShelfContinuation.continuations?.getContinuation(),
                    )
                }
            }
        }

    suspend fun getChartsPage(
        country: String? = null,
        continuation: String? = null,
    ): Result<ChartsPage> =
        runCatching {
            val response =
                innerTube
                    .browse(
                        client = WEB_REMIX,
                        browseId = "FEmusic_charts",
                        params = "ggMGCgQIgAQ%3D",
                        continuation = continuation,
                        formData = country?.let { BrowseBody.FormData(selectedValues = listOf(it)) },
                    ).body<BrowseResponse>()
            ChartsPage.fromBrowseResponse(response, country)
        }

    suspend fun likeVideo(
        videoId: String,
        like: Boolean,
    ) = runCatching {
        if (like) {
            innerTube.likeVideo(WEB_REMIX, videoId)
        } else {
            innerTube.unlikeVideo(WEB_REMIX, videoId)
        }
    }

    suspend fun likePlaylist(
        playlistId: String,
        like: Boolean,
    ) = runCatching {
        if (like) {
            innerTube.likePlaylist(WEB_REMIX, playlistId)
        } else {
            innerTube.unlikePlaylist(WEB_REMIX, playlistId)
        }
    }

    suspend fun subscribeChannel(
        channelId: String,
        subscribe: Boolean,
    ) = runCatching {
        if (subscribe) {
            innerTube.subscribeChannel(WEB_REMIX, channelId)
        } else {
            innerTube.unsubscribeChannel(WEB_REMIX, channelId)
        }
    }

    suspend fun getChannelId(browseId: String): String {
        artist(browseId).onSuccess {
            return it.artist.channelId ?: ""
        }
        return ""
    }

    suspend fun addToPlaylist(
        playlistId: String,
        videoId: String,
    ) = runCatching {
        innerTube.addToPlaylist(WEB_REMIX, playlistId, videoId)
    }

    suspend fun addPlaylistToPlaylist(
        playlistId: String,
        addPlaylistId: String,
    ) = runCatching {
        innerTube.addPlaylistToPlaylist(WEB_REMIX, playlistId, addPlaylistId)
    }

    suspend fun removeFromPlaylist(
        playlistId: String,
        videoId: String,
        setVideoId: String,
    ) = runCatching {
        innerTube.removeFromPlaylist(WEB_REMIX, playlistId, videoId, setVideoId)
    }

    suspend fun moveSongPlaylist(
        playlistId: String,
        setVideoId: String,
        successorSetVideoId: String?,
    ) = runCatching {
        innerTube.moveSongPlaylist(WEB_REMIX, playlistId, setVideoId, successorSetVideoId)
    }

    fun createPlaylist(title: String) =
        runBlocking {
            innerTube.createPlaylist(WEB_REMIX, title).body<CreatePlaylistResponse>().playlistId
        }

    suspend fun renamePlaylist(
        playlistId: String,
        name: String,
    ) = runCatching {
        innerTube.renamePlaylist(WEB_REMIX, playlistId, name)
    }

    suspend fun removeThumbnailPlaylist(playlistId: String) =
        runCatching {
            innerTube
                .removeThumbnailPlaylist(WEB_REMIX, playlistId)
                .body<EditPlaylistResponse>()
                .newHeader
                ?.musicEditablePlaylistDetailHeaderRenderer
                ?.header
                ?.musicResponsiveHeaderRenderer
                ?.thumbnail
                ?.musicThumbnailRenderer
                ?.getThumbnailUrl()
        }

    suspend fun deletePlaylist(playlistId: String) =
        runCatching {
            innerTube.deletePlaylist(WEB_REMIX, playlistId)
        }

    suspend fun player(
        videoId: String,
        playlistId: String? = null,
        client: YouTubeClient,
        signatureTimestamp: Int? = null,
        poToken: String? = null,
        localeOverride: YouTubeLocale? = null,
        apiUrl: String? = null,
    ): Result<PlayerResponse> =
        runCatching {
            innerTube.player(client, videoId, playlistId, signatureTimestamp, poToken, localeOverride, apiUrl).body<PlayerResponse>()
        }

    suspend fun playerWeb(
        videoId: String,
        signatureTimestamp: Int?,
        poToken: String?,
        visitorData: String?,
        locale: YouTubeLocale,
        cpn: String?,
        reloadToken: String? = null,
        client: YouTubeClient = YouTubeClient.WEB,
    ): Result<PlayerResponse> =
        runCatching {
            innerTube
                .playerWeb(videoId, signatureTimestamp, poToken, visitorData, locale, cpn, reloadToken, client)
                .body<PlayerResponse>()
        }

    /**
     * The creator-declared category for [videoId].
     *
     * MWEB carries a `microformat` where the direct-URL clients the player path uses do not, and it
     * fills it without a `signatureTimestamp` — the response is UNPLAYABLE and carries no streams,
     * which is the point: it costs ~8 KB and no base.js fetch, against ~215 KB for WEB.
     */
    suspend fun videoCategory(videoId: String): Result<String?> =
        runCatching {
            innerTube
                .player(
                    YouTubeClient.MWEB,
                    videoId,
                    playlistId = null,
                    signatureTimestamp = null,
                    localeOverride = YouTubeLocale.EXTRACTION,
                    apiUrl = YouTubeClient.API_URL_YOUTUBE,
                ).body<PlayerResponse>()
                .microformat
                ?.playerMicroformatRenderer
                ?.category
                ?.takeIf { it.isNotBlank() }
        }

    /** [videoId]'s details and microformat, in the app's content language; no streams are needed from it. */
    suspend fun videoSummary(videoId: String): Result<PlayerResponse> =
        runCatching {
            innerTube
                .player(
                    YouTubeClient.MWEB,
                    videoId,
                    playlistId = null,
                    signatureTimestamp = null,
                    apiUrl = YouTubeClient.API_URL_YOUTUBE,
                ).body<PlayerResponse>()
        }

    suspend fun paidPromotion(videoId: String): Result<PaidPromotionLabel?> =
        runCatching { innerTube.paidPromotion(videoId).body<PaidPromotionResponse>().label() }

    /**
     * The raw web watch response for [videoId].
     *
     * The comment section, the attributed description and the related lane all read this one
     * response, so callers go through the cache that wraps it rather than requesting it each.
     */
    suspend fun watchNextJson(videoId: String): Result<JsonElement> =
        runCatching {
            Json.parseToJsonElement(innerTube.nextWatch(videoId = videoId).bodyAsText())
        }

    /** The next page of a watch page's related lane, from the same host and client as the first. */
    suspend fun relatedContinuationJson(continuation: String): Result<JsonElement> =
        runCatching {
            Json.parseToJsonElement(innerTube.nextWatch(continuation = continuation).bodyAsText())
        }

    /** The live counts [videoId]'s watch page asks for, or the next round of them through [continuation]. */
    suspend fun updatedMetadata(
        videoId: String,
        continuation: String?,
    ): Result<LiveMetadataUpdate> =
        runCatching {
            val response = innerTube.updatedMetadata(videoId = videoId.takeIf { continuation == null }, continuation = continuation)
            Json.parseToJsonElement(response.bodyAsText()).toLiveMetadataUpdate(locale.hl)
        }

    /** The description, its typed spans and the figures beside it, from an already-fetched watch response. */
    fun videoDescription(
        watchNext: JsonElement,
        videoId: String,
    ): VideoDescriptionPage = watchNext.toVideoDescriptionPage(videoId)

    /** The comment section of an already-fetched watch response: its continuation, or that comments are off. */
    fun commentsSection(watchNext: JsonElement): VideoCommentsSection? = watchNext.videoCommentsSection()

    /** The sort menu and count in [watchNext]'s comments panel, from an already-fetched watch response. */
    fun commentsPanelHeader(watchNext: JsonElement): VideoCommentsPanelHeader? = watchNext.videoCommentsPanelHeader()

    suspend fun comments(
        continuation: String,
        ownVideoId: String?,
    ): Result<VideoCommentsPage> =
        runCatching {
            Json
                .parseToJsonElement(innerTube.nextWatch(continuation = continuation).bodyAsText())
                .toVideoCommentsPage(ownVideoId)
        }

    /** YouTube's Timed comments for the section [continuation] opens, in playback order. */
    suspend fun timedComments(
        continuation: String,
        ownVideoId: String?,
    ): Result<List<Comment>> =
        runCatching {
            Json
                .parseToJsonElement(innerTube.timedComments(continuation).bodyAsText())
                .toTimedComments(ownVideoId)
        }

    suspend fun commentReplies(
        continuation: String,
        ownVideoId: String?,
    ): Result<VideoCommentsPage> =
        runCatching {
            Json
                .parseToJsonElement(innerTube.nextWatch(continuation = continuation).bodyAsText())
                .toCommentRepliesPage(ownVideoId)
        }

    suspend fun liveChat(
        continuation: String,
        offsetMs: Long? = null,
        replay: Boolean = false,
    ): Result<com.pokerlanka.mixtube.innertube.models.response.GetLiveChatResponse> =
        runCatching {
            innerTube
                .getLiveChat(continuation, offsetMs, replay)
                .body<com.pokerlanka.mixtube.innertube.models.response.GetLiveChatResponse>()
        }

    suspend fun registerPlayback(
        playlistId: String? = null,
        playbackTracking: String,
    ) = runCatching {
        val cpn =
            (1..16)
                .map {
                    "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-_"[
                        Random.Default.nextInt(
                            0,
                            64,
                        ),
                    ]
                }.joinToString("")

        val playbackUrl =
            playbackTracking.replace(
                "https://s.youtube.com",
                "https://music.youtube.com",
            )

        innerTube.registerPlayback(
            url = playbackUrl,
            playlistId = playlistId,
            cpn = cpn,
        )
    }

    suspend fun next(
        endpoint: WatchEndpoint,
        continuation: String? = null,
    ): Result<NextResult> =
        runCatching {
            val response =
                innerTube
                    .next(
                        WEB_REMIX,
                        endpoint.videoId,
                        endpoint.playlistId,
                        endpoint.playlistSetVideoId,
                        endpoint.index,
                        endpoint.params,
                        continuation,
                    ).body<NextResponse>()
            // YouTube inserts/reorders watch-next tabs (a Comments tab appeared at
            // index 2 in 2026), so lyrics/related must be found by browseId prefix,
            // never by position.
            val watchNextTabs =
                response.contents.singleColumnMusicWatchNextResultsRenderer
                    ?.tabbedRenderer
                    ?.watchNextTabbedResultsRenderer
                    ?.tabs
            val lyricsBrowseEndpoint = response.lyricsBrowseEndpoint()
            val relatedBrowseEndpoint =
                watchNextTabs?.firstNotNullOfOrNull { tab ->
                    tab.tabRenderer.endpoint
                        ?.browseEndpoint
                        ?.takeIf { it.browseId.startsWith("MPTRt") }
                }
            val playlistPanelRenderer =
                response.continuationContents?.playlistPanelContinuation
                    ?: response.contents.singleColumnMusicWatchNextResultsRenderer
                        ?.tabbedRenderer
                        ?.watchNextTabbedResultsRenderer
                        ?.tabs
                        ?.get(0)
                        ?.tabRenderer
                        ?.content
                        ?.musicQueueRenderer
                        ?.content
                        ?.playlistPanelRenderer!!
            val title =
                response.contents.singleColumnMusicWatchNextResultsRenderer
                    ?.tabbedRenderer
                    ?.watchNextTabbedResultsRenderer
                    ?.tabs
                    ?.get(0)
                    ?.tabRenderer
                    ?.content
                    ?.musicQueueRenderer
                    ?.header
                    ?.musicQueueHeaderRenderer
                    ?.subtitle
                    ?.runs
                    ?.firstOrNull()
                    ?.text
            val items =
                playlistPanelRenderer.contents.mapNotNull { content ->
                    content.playlistPanelVideoRenderer
                        ?.let(NextPage::fromPlaylistPanelVideoRenderer)
                        ?.let { it to content.playlistPanelVideoRenderer.selected }
                }
            val songs = items.map { it.first }
            val currentIndex = items.indexOfFirst { it.second }.takeIf { it != -1 }

            // load automix items
            playlistPanelRenderer.contents
                .lastOrNull()
                ?.automixPreviewVideoRenderer
                ?.content
                ?.automixPlaylistVideoRenderer
                ?.navigationEndpoint
                ?.watchPlaylistEndpoint
                ?.let { watchPlaylistEndpoint ->
                    return@runCatching next(watchPlaylistEndpoint).getOrThrow().let { result ->
                        result.copy(
                            title = title,
                            items = songs + result.items,
                            lyricsEndpoint = lyricsBrowseEndpoint,
                            relatedEndpoint = relatedBrowseEndpoint,
                            currentIndex = currentIndex,
                            endpoint = watchPlaylistEndpoint,
                        )
                    }
                }
            NextResult(
                title = title,
                items = songs,
                currentIndex = currentIndex,
                lyricsEndpoint = lyricsBrowseEndpoint,
                relatedEndpoint = relatedBrowseEndpoint,
                continuation = playlistPanelRenderer.continuations?.getContinuation(),
                endpoint = endpoint,
            )
        }

    private fun NextResponse.lyricsBrowseEndpoint(): BrowseEndpoint? =
        contents.singleColumnMusicWatchNextResultsRenderer
            ?.tabbedRenderer
            ?.watchNextTabbedResultsRenderer
            ?.tabs
            ?.firstNotNullOfOrNull { tab ->
                tab.tabRenderer.endpoint
                    ?.browseEndpoint
                    ?.takeIf { it.browseId.startsWith("MPLYt") }
            }

    /** One `next` and nothing else: [next] follows the automix row, which is a second, slower request. */
    suspend fun lyricsEndpoint(videoId: String): Result<BrowseEndpoint?> =
        runCatching {
            innerTube
                .next(WEB_REMIX, videoId, null, null, null, null)
                .body<NextResponse>()
                .lyricsBrowseEndpoint()
        }

    suspend fun lyrics(endpoint: BrowseEndpoint): Result<String?> =
        runCatching {
            val response = innerTube.browse(WEB_REMIX, endpoint.browseId, endpoint.params).body<BrowseResponse>()
            response.contents
                ?.sectionListRenderer
                ?.contents
                ?.firstOrNull()
                ?.musicDescriptionShelfRenderer
                ?.description
                ?.runs
                ?.firstOrNull()
                ?.text
        }

    suspend fun related(endpoint: BrowseEndpoint): Result<RelatedPage> =
        runCatching {
            RelatedPage.fromBrowseResponse(innerTube.browse(WEB_REMIX, endpoint.browseId).body<BrowseResponse>())
        }

    suspend fun queue(
        videoIds: List<String>? = null,
        playlistId: String? = null,
    ): Result<List<SongItem>> =
        runCatching {
            if (videoIds != null) {
                assert(videoIds.size <= MAX_GET_QUEUE_SIZE) // Max video limit
            }
            innerTube
                .getQueue(WEB_REMIX, videoIds, playlistId)
                .body<GetQueueResponse>()
                .queueDatas
                .mapNotNull {
                    it.content.playlistPanelVideoRenderer?.let { renderer ->
                        NextPage.fromPlaylistPanelVideoRenderer(renderer)
                    }
                }
        }

    suspend fun transcript(videoId: String): Result<String> =
        runCatching {
            val response = innerTube.getTranscript(WEB_REMIX, videoId).body<GetTranscriptResponse>()
            response.actions
                ?.firstOrNull()
                ?.updateEngagementPanelAction
                ?.content
                ?.transcriptRenderer
                ?.body
                ?.transcriptBodyRenderer
                ?.cueGroups
                ?.joinToString(separator = "\n") { group ->
                    val time =
                        group.transcriptCueGroupRenderer.cues[0]
                            .transcriptCueRenderer.startOffsetMs
                    val text =
                        group.transcriptCueGroupRenderer.cues[0]
                            .transcriptCueRenderer.cue.simpleText
                            .trim('♪')
                            .trim(' ')
                    "[%02d:%02d.%03d]$text".format(time / 60000, (time / 1000) % 60, time % 1000)
                }!!
        }

    private val visitorDataMint =
        VisitorDataMint(
            visitorId = {
                innerTube
                    .visitorId(WEB)
                    .body<JsonObject>()["responseContext"]
                    ?.jsonObject
                    ?.get("visitorData")
                    ?.jsonPrimitive
                    ?.contentOrNull
            },
            swJsData = {
                Json
                    .parseToJsonElement(innerTube.getSwJsData().bodyAsText().substring(5))
                    .jsonArray[0]
                    .jsonArray[2]
                    .jsonArray
                    .first {
                        (it as? JsonPrimitive)?.contentOrNull?.let { candidate ->
                            VisitorDataMint.VISITOR_DATA.containsMatchIn(candidate)
                        } ?: false
                    }.jsonPrimitive.content
            },
        )

    /** A fresh visitorData, unrelated to the one in use; see [VisitorDataMint] for where it comes from. */
    suspend fun visitorData(): Result<String> = runCatching { visitorDataMint.mint() }

    suspend fun getMediaInfo(videoId: String): Result<MediaInfo> =
        runCatching {
            return innerTube.getMediaInfo(videoId)
        }

    suspend fun returnYouTubeDislike(videoId: String): Result<ReturnYouTubeDislikeResponse> =
        runCatching {
            innerTube.returnYouTubeDislike(videoId).body<ReturnYouTubeDislikeResponse>()
        }

    @JvmInline
    value class SearchFilter(
        val value: String,
    ) {
        companion object {
            val FILTER_SONG = SearchFilter("EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D")
            val FILTER_VIDEO = SearchFilter("EgWKAQIQAWoKEAkQChAFEAMQBA%3D%3D")
            val FILTER_FEATURED_PLAYLIST = SearchFilter("EgeKAQQoADgBagwQDhAKEAMQBRAJEAQ%3D")
        }
    }

    const val MAX_GET_QUEUE_SIZE = 1000

    /**
     * One page of the reel feed: the seedless first page for a null token, else the page a
     * previous response's continuation names. Entries carry ids and tokens only; see [reelItem].
     *
     * IOS first because its page is a few kilobytes per entry; ANDROID's carries a serialized
     * prefetch of every reel's player response and runs to several megabytes for the same ids.
     */
    suspend fun shorts(sequenceParams: String? = null): Result<ReelSequencePage> =
        runCatching {
            ensureVisitorData()
            val params = sequenceParams ?: ReelParams.INITIAL_SEQUENCE
            runCatching { reelSequence(YouTubeClient.IOS, params) }
                .getOrNull()
                ?.takeIf { it.entries.isNotEmpty() }
                ?: reelSequence(YouTubeClient.ANDROID, params)
        }

    private suspend fun reelSequence(
        client: YouTubeClient,
        sequenceParams: String,
    ): ReelSequencePage = innerTube.reel(client = client, sequenceParams = sequenceParams).body<JsonObject>().toReelSequencePage()

    /** The reels that follow [videoId]. The response never contains the seed itself. */
    suspend fun shortsFromVideo(videoId: String): Result<ReelSequencePage> = shorts(ReelParams.seedSequenceParams(videoId))

    /** Title, channel, counts, sound, comment panel and description for one reel: everything the sequence leaves out. */
    suspend fun reelItem(videoId: String): Result<ReelItem?> =
        runCatching {
            innerTube.reelItemWatch(client = WEB, videoId = videoId).body<JsonObject>().toReelItem(videoId)
        }

    /** A page of a reel's comments: its panel serves them through `/browse`, which `/next` answers with nothing. */
    suspend fun reelComments(
        continuation: String,
        ownVideoId: String?,
    ): Result<VideoCommentsPage> =
        runCatching {
            Json
                .parseToJsonElement(innerTube.webBrowseContinuation(WEB, continuation).bodyAsText())
                .toVideoCommentsPage(ownVideoId)
        }

    suspend fun reelCommentReplies(
        continuation: String,
        ownVideoId: String?,
    ): Result<VideoCommentsPage> =
        runCatching {
            Json
                .parseToJsonElement(innerTube.webBrowseContinuation(WEB, continuation).bodyAsText())
                .toCommentRepliesPage(ownVideoId)
        }
}
