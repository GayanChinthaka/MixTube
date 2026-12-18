package com.pokerlanka.mixtube.innertube

import android.util.Log
import com.pokerlanka.mixtube.MixTubeApplication
import com.pokerlanka.mixtube.data.local.PlayerPreferences
import com.pokerlanka.mixtube.innertube.models.Context
import com.pokerlanka.mixtube.innertube.models.MediaInfo
import com.pokerlanka.mixtube.innertube.models.ReturnYouTubeDislikeResponse
import com.pokerlanka.mixtube.innertube.models.YouTubeClient
import com.pokerlanka.mixtube.innertube.models.YouTubeLocale
import com.pokerlanka.mixtube.innertube.models.body.*
import com.pokerlanka.mixtube.innertube.models.normalizeYouTubeHostLanguage
import com.pokerlanka.mixtube.innertube.models.response.NextResponse
import com.pokerlanka.mixtube.innertube.models.response.PlayerResponse
import com.pokerlanka.mixtube.innertube.utils.parseCookieString
import com.pokerlanka.mixtube.innertube.utils.sha1
import com.pokerlanka.mixtube.network.MixTubeRequestLog
import com.pokerlanka.mixtube.network.SharedConnectionPool
import io.ktor.client.*
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.*
import io.ktor.client.plugins.*
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.compression.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.Protocol
import java.io.IOException
import java.net.Proxy
import java.util.*
import kotlin.io.encoding.Base64

private const val TAG = "InnerTube"
private const val PLAYBACK_TRACKING_FIELD_MASK = "playabilityStatus.status,playbackTracking.videostatsPlaybackUrl"

private val TIMED_COMMENTS_FILTER =
    buildJsonObject {
        putJsonObject("commentsFilterFormData") {
            putJsonObject("commentsFilter") { put("sortBy", "SORT_BY_TIMED") }
        }
    }

/**
 * Provide access to InnerTube endpoints.
 * For making HTTP requests, not parsing response.
 */
class InnerTube {
    private var httpClient = createClient()

    var locale =
        sanitizeLocale(
            YouTubeLocale(
                gl = Locale.getDefault().country,
                hl = Locale.getDefault().toLanguageTag(),
            ),
        )
        set(value) {
            field = sanitizeLocale(value)
        }
    var visitorData: String? = null
        set(value) {
            if (field == value) return
            field = value
            onVisitorDataChanged?.invoke(value)
        }

    /** Every change of identity, including a refused one dropped to null, so it can be persisted. */
    var onVisitorDataChanged: ((String?) -> Unit)? = null
    var dataSyncId: String? = null
    var cookie: String? = null
        set(value) {
            field = value
            cookieMap = if (value == null) emptyMap() else parseCookieString(value)
        }
    private var cookieMap = emptyMap<String, String>()

    var proxy: Proxy? = null
        set(value) {
            if (field == value) return
            field = value
            httpClient.close()
            httpClient = createClient()
        }

    var proxyAuth: String? = null
        set(value) {
            if (field == value) return
            field = value
            httpClient.close()
            httpClient = createClient()
        }

    var cacheDirectory: java.io.File? = null
        set(value) {
            if (field == value) return
            field = value
            httpClient.close()
            httpClient = createClient()
        }

    var useLoginForBrowse: Boolean = false

    private fun sanitizeLocale(value: YouTubeLocale): YouTubeLocale =
        YouTubeLocale(
            gl = sanitizeCountryCode(value.gl),
            hl = sanitizeLanguageCode(value.hl),
        )

    private fun sanitizeCountryCode(value: String): String {
        val normalized = value.trim().uppercase(Locale.US)
        return if (normalized.matches(Regex("[A-Z]{2}"))) {
            normalized
        } else {
            Locale
                .getDefault()
                .country
                .trim()
                .uppercase(Locale.US)
                .takeIf { it.matches(Regex("[A-Z]{2}")) }
                ?: "US"
        }
    }

    private fun sanitizeLanguageCode(value: String): String = normalizeYouTubeHostLanguage(value)

    @OptIn(ExperimentalSerializationApi::class)
    private fun createClient() =
        HttpClient(OkHttp) {
            expectSuccess = true

            install(ContentNegotiation) {
                json(
                    Json {
                        ignoreUnknownKeys = true
                        explicitNulls = false
                        encodeDefaults = true
                    },
                )
            }

            install(ContentEncoding) {
                gzip(0.9F)
                deflate(0.8F)
            }

            // PERFORMANCE OPTIMIZED: Enhanced network configuration
            engine {
                config {
                    MixTubeRequestLog.install(this)
                    connectionPool(SharedConnectionPool.pool)

                    // Faster timeout configurations - fail fast, retry smart
                    connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
                    readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
                    writeTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
                    callTimeout(45, java.util.concurrent.TimeUnit.SECONDS)

                    // Enable HTTP/2 for multiplexing (parallel streams on single connection)
                    protocols(listOf(okhttp3.Protocol.HTTP_2, okhttp3.Protocol.HTTP_1_1))

                    // Retry on connection failure
                    retryOnConnectionFailure(true)

                    // High concurrency dispatcher
                    dispatcher(
                        okhttp3.Dispatcher().apply {
                            maxRequests = 48
                            maxRequestsPerHost = 8
                        },
                    )

                    // Cache configuration for better performance
                    cache(
                        okhttp3.Cache(
                            directory = cacheDirectory ?: java.io.File(System.getProperty("java.io.tmpdir"), "http_cache"),
                            maxSize = 50L * 1024L * 1024L, // 50 MB
                        ),
                    )
                }

                // Qualified: a bare `proxy` here is the engine config's own, which starts null.
                this@InnerTube.proxy?.let { proxy = it }

                // Fix proxy auth
                proxyAuth?.let { auth ->
                    config {
                        proxyAuthenticator { _, response ->
                            response.request
                                .newBuilder()
                                .header("Proxy-Authorization", auth)
                                .build()
                        }
                    }
                }
            }

            install(HttpTimeout) {
                requestTimeoutMillis = 45000
                connectTimeoutMillis = 15000
                socketTimeoutMillis = 30000
            }

            defaultRequest {
                url(YouTubeClient.API_URL_YOUTUBE_MUSIC)
                // Add common headers for better compatibility
                header("Accept", "application/json")
                header("Accept-Language", "en-US,en;q=0.9")
                header("Cache-Control", "no-cache")
            }
        }

    /**
     * Simple retry wrapper for transient IO errors (socket aborts, timeouts).
     * Retries the given block up to [maxAttempts] times with exponential backoff.
     * Cancellation is respected since [delay] will throw if the coroutine is cancelled.
     */
    private suspend fun <T> withRetry(
        maxAttempts: Int = 3,
        initialDelay: Long = 500L,
        factor: Double = 2.0,
        block: suspend () -> T,
    ): T {
        var currentDelay = initialDelay
        var attempt = 0
        while (true) {
            try {
                return block()
            } catch (e: IOException) {
                attempt++
                if (attempt >= maxAttempts) throw e
                delay(currentDelay)
                currentDelay = (currentDelay * factor).toLong()
            }
        }
    }

    private fun HttpRequestBuilder.ytClient(
        client: YouTubeClient,
        setLogin: Boolean = false,
        apiUrl: String? = null,
    ) {
        val useMainSite = apiUrl != null && apiUrl != YouTubeClient.API_URL_YOUTUBE_MUSIC
        val origin = if (useMainSite) YouTubeClient.ORIGIN_YOUTUBE else YouTubeClient.ORIGIN_YOUTUBE_MUSIC
        val referer = if (useMainSite) YouTubeClient.REFERER_YOUTUBE else YouTubeClient.REFERER_YOUTUBE_MUSIC
        contentType(ContentType.Application.Json)
        headers {
            append("X-Goog-Api-Format-Version", "1")
            append("X-YouTube-Client-Name", client.clientId)
            append("X-YouTube-Client-Version", client.clientVersion)
            append("X-Origin", origin)
            append("Referer", referer)
            visitorData?.let { append("X-Goog-Visitor-Id", it) }
            if (setLogin && client.loginSupported) {
                cookie?.let { cookie ->
                    append("cookie", cookie)
                    if ("SAPISID" !in cookieMap) return@let
                    val currentTime = System.currentTimeMillis() / 1000
                    val sapisidHash = sha1("$currentTime ${cookieMap["SAPISID"]} $origin")
                    append("Authorization", "SAPISIDHASH ${currentTime}_$sapisidHash")
                }
            }
        }
        userAgent(client.userAgent)
        parameter("prettyPrint", false)
    }

    suspend fun search(
        client: YouTubeClient,
        query: String? = null,
        params: String? = null,
        continuation: String? = null,
    ) = withRetry {
        httpClient.post("search") {
            ytClient(client, setLogin = useLoginForBrowse)
            setBody(
                SearchBody(
                    context =
                        client.toContext(
                            locale,
                            visitorData,
                            if (useLoginForBrowse) dataSyncId else null,
                        ),
                    query = query,
                    params = params,
                ),
            )
            parameter("continuation", continuation)
            parameter("ctoken", continuation)
        }
    }

    /**
     * Search the main YouTube site (www.youtube.com), not the music endpoint. Needed to
     * reach renderers the music search omits, e.g. the Shorts shelf.
     */
    suspend fun webSearch(
        client: YouTubeClient,
        query: String? = null,
        params: String? = null,
        continuation: String? = null,
        anonymous: Boolean = false,
        includeVisitorData: Boolean = !anonymous,
        account: InnerTubeAccount? = null,
    ) = withRetry {
        withVisitorDataFallback(includeVisitorData && account == null) { fallbackVisitorData ->
            val requestVisitorData = if (account != null) account.visitorData else fallbackVisitorData
            httpClient.post("https://www.youtube.com/youtubei/v1/search") {
                headers {
                    webSearchHeaders(client, anonymous, locale.hl, requestVisitorData, account).forEach { (name, value) ->
                        append(name, value)
                    }
                }
                contentType(io.ktor.http.ContentType.Application.Json)
                userAgent(client.userAgent)
                parameter("prettyPrint", false)
                setBody(
                    SearchBody(
                        context = client.toContext(locale, requestVisitorData, null, account?.onBehalfOfUser),
                        query = query,
                        params = params,
                        continuation = continuation,
                    ),
                )
            }
        }
    }

    /**
     * Typeahead suggestions. Not an InnerTube endpoint — a JSONP array from the suggest host — but
     * it rides the same client so it honours the app's locale, proxy and connection pool.
     */
    suspend fun searchSuggestions(query: String) =
        withRetry {
            httpClient.get("https://suggestqueries-clients6.youtube.com/complete/search") {
                parameter("client", "youtube")
                parameter("ds", "yt")
                parameter("hl", locale.hl)
                parameter("gl", locale.gl)
                parameter("q", query)
                userAgent(YouTubeClient.WEB.userAgent)
            }
        }

    private suspend fun webBrowse(
        client: YouTubeClient,
        account: InnerTubeAccount? = null,
        body: (String?) -> BrowseBody,
    ) = mainSitePost(client, "browse", account, body = body)

    /**
     * A POST to the main site's InnerTube API. With [account] the request is the signed-in browser's:
     * its cookie, SAPISID hash and visitor id. Without one it is anonymous, as every caller but the
     * account features is.
     */
    private suspend inline fun <reified T> mainSitePost(
        client: YouTubeClient,
        path: String,
        account: InnerTubeAccount? = null,
        fieldMask: String? = null,
        crossinline body: (String?) -> T,
    ) = withRetry {
        withVisitorDataFallback(includeVisitorData = account == null) { fallbackVisitorData ->
            val requestVisitorData = if (account != null) account.visitorData else fallbackVisitorData
            httpClient.post("https://www.youtube.com/youtubei/v1/$path") {
                headers {
                    mainSiteHeaders(client, requestVisitorData, account).forEach { (name, value) -> append(name, value) }
                    fieldMask?.let { append("X-Goog-FieldMask", it) }
                }
                contentType(ContentType.Application.Json)
                userAgent(client.userAgent)
                parameter("prettyPrint", false)
                setBody(body(requestVisitorData))
            }
        }
    }

    /**
     * Search for videos within a specific YouTube channel using the /browse endpoint.
     * Uses the channel's Search Tab (params = "EgZzZWFyY2jyBgQKAloA") with the query as a
     * top-level body field.
     *
     * @param channelId  The channel's browse ID, e.g. "UCxxxxxxxxxxxxxxxxxx"
     * @param query      The search term
     * @param continuation  Pagination token returned from a previous search call
     */
    suspend fun channelSearch(
        client: YouTubeClient,
        channelId: String,
        query: String,
        continuation: String? = null,
        searchLocale: YouTubeLocale = locale,
    ) = webBrowse(client) { requestVisitorData ->
        BrowseBody(
            context = client.toContext(searchLocale, requestVisitorData, null),
            browseId = if (continuation == null) channelId else null,
            params = if (continuation == null) "EgZzZWFyY2jyBgQKAloA" else null,
            query = if (continuation == null) query else null,
            continuation = continuation,
        )
    }

    /**
     * Browse a YouTube channel tab through the YouTube.com WEB /browse endpoint.
     *
     * Initial calls pass [channelId] and [params]; continuation calls pass only
     * [continuation].
     */
    suspend fun channelBrowse(
        client: YouTubeClient,
        channelId: String? = null,
        params: String? = null,
        continuation: String? = null,
    ) = webBrowse(client) { requestVisitorData ->
        BrowseBody(
            context = client.toContext(locale, requestVisitorData, null),
            browseId = if (continuation == null) channelId else null,
            params = if (continuation == null) params else null,
            continuation = continuation,
        )
    }

    /** What a youtube.com link points at, as the endpoint the site would follow for it. */
    suspend fun resolveUrl(
        client: YouTubeClient,
        url: String,
    ) = mainSitePost(client, "navigation/resolve_url") { requestVisitorData ->
        ResolveUrlBody(context = client.toContext(locale, requestVisitorData, null), url = url)
    }

    private suspend fun <T> withVisitorDataFallback(
        includeVisitorData: Boolean = true,
        block: suspend (String?) -> T,
    ): T {
        val requestVisitorData =
            visitorData?.takeIf { includeVisitorData && it.isNotBlank() }
                ?: return block(null)
        return try {
            block(requestVisitorData)
        } catch (error: ClientRequestException) {
            if (error.response.status != HttpStatusCode.BadRequest) throw error
            val response = block(null)
            if (visitorData == requestVisitorData) {
                visitorData = null
            }
            Log.w(TAG, "InnerTube rejected visitor data; request succeeded without it")
            response
        }
    }

    /** The signed-in account's menu, whose header names the account. */
    suspend fun accountMenu(
        client: YouTubeClient,
        account: InnerTubeAccount,
    ) = mainSitePost(client, "account/account_menu", account) { requestVisitorData ->
        AccountMenuBody(context = client.toContext(locale, requestVisitorData, null, account.onBehalfOfUser))
    }

    /** A browse page as [account] sees it: its home feed, its channel list, its liked videos. */
    suspend fun accountBrowse(
        client: YouTubeClient,
        account: InnerTubeAccount,
        browseId: String? = null,
        continuation: String? = null,
    ) = webBrowse(client, account) { requestVisitorData ->
        BrowseBody(
            context = client.toContext(locale, requestVisitorData, null, account.onBehalfOfUser),
            browseId = if (continuation == null) browseId else null,
            params = null,
            continuation = continuation,
        )
    }

    /**
     * Only the playback tracking urls of a signed-in player response, for reporting a watch to the
     * account's history. Never used to play anything.
     */
    suspend fun accountPlaybackTracking(
        client: YouTubeClient,
        account: InnerTubeAccount,
        videoId: String,
    ) = mainSitePost(client, "player", account, fieldMask = PLAYBACK_TRACKING_FIELD_MASK) { requestVisitorData ->
        PlayerBody(
            context = client.toContext(locale, requestVisitorData, null, account.onBehalfOfUser),
            videoId = videoId,
            playlistId = null,
        )
    }

    /** A full player request as [account], for a video only that account may play, such as its own private upload. */
    suspend fun accountPlayer(
        client: YouTubeClient,
        account: InnerTubeAccount,
        videoId: String,
        signatureTimestamp: Int?,
        localeOverride: YouTubeLocale? = null,
    ) = mainSitePost(client, "player", account) { requestVisitorData ->
        PlayerBody(
            context = client.toContext(localeOverride ?: locale, requestVisitorData, null, account.onBehalfOfUser),
            videoId = videoId,
            playlistId = null,
            playbackContext =
                signatureTimestamp?.takeIf { client.useSignatureTimestamp }?.let {
                    PlayerBody.PlaybackContext(PlayerBody.PlaybackContext.ContentPlaybackContext(it))
                },
        )
    }

    /**
     * Pings a playback tracking url as [account], which is what files the watch in its history. Not
     * retried: a ping that reached YouTube before the connection broke would count the watch twice.
     */
    suspend fun pingPlaybackTracking(
        url: String,
        account: InnerTubeAccount,
    ) = httpClient.get(url) {
        headers {
            append("Cookie", account.cookie)
            append("Referer", YouTubeClient.REFERER_YOUTUBE)
        }
        userAgent(YouTubeClient.WEB.userAgent)
    }

    suspend fun accountLikeVideo(
        client: YouTubeClient,
        account: InnerTubeAccount,
        videoId: String,
    ) = mainSitePost(client, "like/like", account) { requestVisitorData ->
        LikeBody(
            context = client.toContext(locale, requestVisitorData, null, account.onBehalfOfUser),
            target = LikeBody.Target.VideoTarget(videoId),
        )
    }

    suspend fun accountDislikeVideo(
        client: YouTubeClient,
        account: InnerTubeAccount,
        videoId: String,
    ) = mainSitePost(client, "like/dislike", account) { requestVisitorData ->
        LikeBody(
            context = client.toContext(locale, requestVisitorData, null, account.onBehalfOfUser),
            target = LikeBody.Target.VideoTarget(videoId),
        )
    }

    suspend fun accountUnlikeVideo(
        client: YouTubeClient,
        account: InnerTubeAccount,
        videoId: String,
    ) = mainSitePost(client, "like/removelike", account) { requestVisitorData ->
        LikeBody(
            context = client.toContext(locale, requestVisitorData, null, account.onBehalfOfUser),
            target = LikeBody.Target.VideoTarget(videoId),
        )
    }

    suspend fun accountLikePlaylist(
        client: YouTubeClient,
        account: InnerTubeAccount,
        playlistId: String,
    ) = mainSitePost(client, "like/like", account) { requestVisitorData ->
        LikeBody(
            context = client.toContext(locale, requestVisitorData, null, account.onBehalfOfUser),
            target = LikeBody.Target.PlaylistTarget(playlistId.removePrefix("VL")),
        )
    }

    suspend fun accountUnlikePlaylist(
        client: YouTubeClient,
        account: InnerTubeAccount,
        playlistId: String,
    ) = mainSitePost(client, "like/removelike", account) { requestVisitorData ->
        LikeBody(
            context = client.toContext(locale, requestVisitorData, null, account.onBehalfOfUser),
            target = LikeBody.Target.PlaylistTarget(playlistId.removePrefix("VL")),
        )
    }

    suspend fun accountSubscribeChannel(
        client: YouTubeClient,
        account: InnerTubeAccount,
        channelId: String,
    ) = mainSitePost(client, "subscription/subscribe", account) { requestVisitorData ->
        SubscribeBody(
            channelIds = listOf(channelId),
            context = client.toContext(locale, requestVisitorData, null, account.onBehalfOfUser),
        )
    }

    suspend fun accountUnsubscribeChannel(
        client: YouTubeClient,
        account: InnerTubeAccount,
        channelId: String,
    ) = mainSitePost(client, "subscription/unsubscribe", account) { requestVisitorData ->
        SubscribeBody(
            channelIds = listOf(channelId),
            context = client.toContext(locale, requestVisitorData, null, account.onBehalfOfUser),
        )
    }

    suspend fun accountCreatePlaylist(
        client: YouTubeClient,
        account: InnerTubeAccount,
        title: String,
        privacyStatus: String = CreatePlaylistBody.PrivacyStatus.PRIVATE,
        videoIds: List<String>? = null,
    ) = mainSitePost(client, "playlist/create", account) { requestVisitorData ->
        CreatePlaylistBody(
            context = client.toContext(locale, requestVisitorData, null, account.onBehalfOfUser),
            title = title,
            privacyStatus = privacyStatus,
            videoIds = videoIds?.takeIf { it.isNotEmpty() },
        )
    }

    suspend fun accountEditPlaylist(
        client: YouTubeClient,
        account: InnerTubeAccount,
        playlistId: String,
        actions: List<Action>,
    ) = mainSitePost(client, "browse/edit_playlist", account) { requestVisitorData ->
        EditPlaylistBody(
            context = client.toContext(locale, requestVisitorData, null, account.onBehalfOfUser),
            playlistId = playlistId.removePrefix("VL"),
            actions = actions,
        )
    }

    suspend fun accountDeletePlaylist(
        client: YouTubeClient,
        account: InnerTubeAccount,
        playlistId: String,
    ) = mainSitePost(client, "playlist/delete", account) { requestVisitorData ->
        PlaylistDeleteBody(
            context = client.toContext(locale, requestVisitorData, null, account.onBehalfOfUser),
            playlistId = playlistId.removePrefix("VL"),
        )
    }

    suspend fun accountFeedback(
        client: YouTubeClient,
        account: InnerTubeAccount,
        feedbackTokens: List<String>,
    ) = mainSitePost(client, "feedback", account) { requestVisitorData ->
        FeedbackBody(
            context = client.toContext(locale, requestVisitorData, null, account.onBehalfOfUser),
            feedbackTokens = feedbackTokens,
        )
    }

    /** The next page of a main-site panel whose continuation service is `/browse`. */
    suspend fun webBrowseContinuation(
        client: YouTubeClient,
        continuation: String,
    ) = webBrowse(client) { requestVisitorData ->
        BrowseBody(
            context = client.toContext(locale, requestVisitorData, null),
            browseId = null,
            params = null,
            continuation = continuation,
        )
    }

    suspend fun postCommentsBrowse(
        client: YouTubeClient,
        postId: String? = null,
        params: String? = null,
        continuation: String? = null,
    ) = webBrowse(client) { requestVisitorData ->
        BrowseBody(
            context = client.toContext(locale, requestVisitorData, null),
            browseId = if (continuation == null) "FEpost_detail" else null,
            params = if (continuation == null) params else null,
            continuation = continuation,
            canonicalBaseUrl =
                if (continuation == null && params == null) {
                    postId?.let { "/post/$it" }
                } else {
                    null
                },
        )
    }

    /** A player request for the paid promotion label alone: a few hundred bytes, not the whole response. */
    suspend fun paidPromotion(videoId: String) =
        withRetry {
            httpClient.post("${YouTubeClient.API_URL_YOUTUBE}player") {
                ytClient(YouTubeClient.IOS, apiUrl = YouTubeClient.API_URL_YOUTUBE)
                header("X-Goog-FieldMask", "miniPlayerByline,playabilityStatus.status")
                setBody(
                    PlayerBody(
                        context = YouTubeClient.IOS.toContext(locale, visitorData, dataSyncId),
                        videoId = videoId,
                        playlistId = null,
                    ),
                )
            }
        }

    suspend fun player(
        client: YouTubeClient,
        videoId: String,
        playlistId: String?,
        signatureTimestamp: Int?,
        poToken: String? = null,
        localeOverride: YouTubeLocale? = null,
        apiUrl: String? = null,
    ) = withRetry {
        httpClient.post(apiUrl?.let { "${it}player" } ?: "player") {
            ytClient(client, setLogin = true, apiUrl = apiUrl)
            setBody(
                PlayerBody(
                    context =
                        client.toContext(localeOverride ?: locale, visitorData, dataSyncId).let {
                            if (client.isEmbedded) {
                                it.copy(
                                    thirdParty =
                                        Context.ThirdParty(
                                            embedUrl = "https://www.youtube.com/watch?v=$videoId",
                                        ),
                                )
                            } else {
                                it
                            }
                        },
                    videoId = videoId,
                    playlistId = playlistId,
                    playbackContext =
                        if (client.useSignatureTimestamp && signatureTimestamp != null) {
                            PlayerBody.PlaybackContext(
                                PlayerBody.PlaybackContext.ContentPlaybackContext(
                                    signatureTimestamp,
                                ),
                            )
                        } else {
                            null
                        },
                    serviceIntegrityDimensions = poToken?.let { PlayerBody.ServiceIntegrityDimensions(it) },
                ),
            )
        }
    }

    /**
     * The attested main-site player request behind the SABR path.
     *
     * [client] must be a web-like client served from `www.youtube.com/youtubei/v1` — WEB or MWEB.
     * The Android/iOS clients live on the gapis host with a different header set and do not belong
     * here.
     */
    suspend fun playerWeb(
        videoId: String,
        signatureTimestamp: Int?,
        poToken: String?,
        visitorData: String?,
        locale: YouTubeLocale,
        cpn: String?,
        reloadToken: String? = null,
        client: YouTubeClient = YouTubeClient.WEB,
    ) = withRetry {
        httpClient.post("https://www.youtube.com/youtubei/v1/player") {
            headers {
                append("X-Goog-Api-Format-Version", "1")
                append("X-YouTube-Client-Name", client.clientId)
                append("X-YouTube-Client-Version", client.clientVersion)
                append("X-Origin", "https://www.youtube.com")
                append("Referer", "https://www.youtube.com/")
                visitorData?.let { append("X-Goog-Visitor-Id", it) }
            }
            contentType(ContentType.Application.Json)
            userAgent(client.userAgent)
            parameter("prettyPrint", false)
            setBody(
                PlayerBody(
                    context = client.toContext(locale, visitorData, null),
                    videoId = videoId,
                    playlistId = null,
                    playbackContext =
                        if (signatureTimestamp != null || reloadToken != null) {
                            PlayerBody.PlaybackContext(
                                contentPlaybackContext =
                                    signatureTimestamp?.let {
                                        PlayerBody.PlaybackContext.ContentPlaybackContext(
                                            signatureTimestamp = it,
                                            referer = "https://www.youtube.com/watch?v=$videoId",
                                            vis = 0,
                                            splay = false,
                                            lactMilliseconds = "-1",
                                            html5Preference = "HTML5_PREF_WANTS",
                                        )
                                    },
                                reloadPlaybackContext =
                                    reloadToken?.let {
                                        PlayerBody.PlaybackContext.ReloadPlaybackContext(
                                            PlayerBody.PlaybackContext.ReloadPlaybackContext.ReloadPlaybackParams(it),
                                        )
                                    },
                            )
                        } else {
                            null
                        },
                    serviceIntegrityDimensions = poToken?.let { PlayerBody.ServiceIntegrityDimensions(it) },
                    contentCheckOk = true,
                    racyCheckOk = true,
                    cpn = cpn,
                ),
            )
        }
    }

    suspend fun registerPlayback(
        url: String,
        cpn: String,
        playlistId: String?,
        client: YouTubeClient = YouTubeClient.WEB_REMIX,
    ) = httpClient.get(url) {
        ytClient(client, true)
        parameter("ver", "2")
        parameter("c", client.clientName)
        parameter("cpn", cpn)

        if (playlistId != null) {
            parameter("list", playlistId)
            parameter("referrer", "https://music.youtube.com/playlist?list=$playlistId")
        }
    }

    suspend fun browse(
        client: YouTubeClient,
        browseId: String? = null,
        params: String? = null,
        continuation: String? = null,
        setLogin: Boolean = false,
        formData: BrowseBody.FormData? = null,
    ) = withRetry {
        httpClient.post("browse") {
            ytClient(client, setLogin = setLogin || useLoginForBrowse)
            setBody(
                BrowseBody(
                    context =
                        client.toContext(
                            locale,
                            visitorData,
                            if (setLogin || useLoginForBrowse) dataSyncId else null,
                        ),
                    browseId = browseId,
                    params = params,
                    continuation = continuation,
                    formData = formData,
                ),
            )
        }
    }

    suspend fun reel(
        client: YouTubeClient,
        sequenceParams: String,
    ) = mainSitePost(client, "reel/reel_watch_sequence") { requestVisitorData ->
        ReelBody(
            context = client.toContext(locale, requestVisitorData, null),
            sequenceParams = sequenceParams,
        )
    }

    /**
     * One reel's overlay. Only the id is required: the WEB overlay is complete without a signature
     * timestamp or the reel's own `playerParams`, which matter only to the inline player response
     * this never asks for.
     */
    suspend fun reelItemWatch(
        client: YouTubeClient,
        videoId: String,
        playerParams: String? = null,
        disablePlayerResponse: Boolean = true,
    ) = mainSitePost(client, "reel/reel_item_watch") { requestVisitorData ->
        ReelItemWatchBody(
            context = client.toContext(locale, requestVisitorData, null),
            playerRequest = ReelItemWatchBody.PlayerRequest(videoId = videoId, params = playerParams),
            disablePlayerResponse = disablePlayerResponse,
        )
    }

    suspend fun next(
        client: YouTubeClient,
        videoId: String?,
        playlistId: String?,
        playlistSetVideoId: String?,
        index: Int?,
        params: String?,
        continuation: String? = null,
    ) = withRetry {
        httpClient.post("next") {
            ytClient(client, setLogin = true)
            setBody(
                NextBody(
                    context = client.toContext(locale, visitorData, dataSyncId),
                    videoId = videoId,
                    playlistId = playlistId,
                    playlistSetVideoId = playlistSetVideoId,
                    index = index,
                    params = params,
                    continuation = continuation,
                ),
            )
        }
    }

    private fun HttpRequestBuilder.webYouTubeHeaders(
        client: YouTubeClient,
        visitor: String? = visitorData,
    ) {
        headers {
            append("X-Goog-Api-Format-Version", "1")
            append("X-YouTube-Client-Name", client.clientId)
            append("X-YouTube-Client-Version", client.clientVersion)
            append("X-Origin", "https://www.youtube.com")
            append("Referer", "https://www.youtube.com/")
            visitor?.let { append("X-Goog-Visitor-Id", it) }
        }
        contentType(ContentType.Application.Json)
        userAgent(client.userAgent)
        parameter("prettyPrint", false)
    }

    /**
     * The watch page for [videoId] or one of its continuations, on the main site.
     *
     * The comment section and the chat seed only exist on the web watch response, so this posts to
     * the main site rather than the music API the default request points at.
     */
    suspend fun nextWatch(
        videoId: String? = null,
        continuation: String? = null,
    ) = withRetry {
        val client = YouTubeClient.WEB
        httpClient.post("https://www.youtube.com/youtubei/v1/next") {
            webYouTubeHeaders(client)
            setBody(
                NextBody(
                    context = client.toContext(locale, visitorData, null),
                    videoId = videoId,
                    playlistId = null,
                    playlistSetVideoId = null,
                    index = null,
                    params = null,
                    continuation = continuation,
                ),
            )
        }
    }

    /** The watch page's refreshed counts and date, on the same host and headers as [nextWatch]. */
    suspend fun updatedMetadata(
        videoId: String? = null,
        continuation: String? = null,
    ) = withRetry {
        val client = YouTubeClient.WEB
        httpClient.post("https://www.youtube.com/youtubei/v1/updated_metadata") {
            webYouTubeHeaders(client)
            setBody(
                UpdatedMetadataBody(
                    context = client.toContext(locale, visitorData, null),
                    videoId = videoId,
                    continuation = continuation,
                ),
            )
        }
    }

    /**
     * YouTube's Timed comments for the comment section [continuation] opens. Only the iOS client
     * accepts the Timed filter without a login; Android answers it with HTTP 400 and the web has no
     * Timed order at all. The web section's token works here as it is. The comments and their times
     * are all in the entity mutations; asking for those alone takes about 0.7 s and 18 KB, against
     * 15 s and 600 KB for the server-drawn rows MixTube doesn't read.
     */
    suspend fun timedComments(continuation: String) =
        withRetry {
            val client = YouTubeClient.IOS
            httpClient.post("${YouTubeClient.API_URL_YOUTUBE}next") {
                ytClient(client, apiUrl = YouTubeClient.API_URL_YOUTUBE)
                header("X-Goog-FieldMask", "frameworkUpdates.entityBatchUpdate.mutations")
                setBody(
                    NextBody(
                        context = client.toContext(locale, visitorData, null),
                        videoId = null,
                        playlistId = null,
                        playlistSetVideoId = null,
                        index = null,
                        params = null,
                        continuation = continuation,
                        formData = TIMED_COMMENTS_FILTER,
                    ),
                )
            }
        }

    /**
     * A mix's queue on the main site. Sent without the visitor id: with it, YouTube answers with a
     * queue personalised for this visitor that leaves out the video the mix is named after.
     */
    suspend fun nextMix(
        videoId: String?,
        playlistId: String,
    ) = withRetry {
        val client = YouTubeClient.WEB
        httpClient.post("https://www.youtube.com/youtubei/v1/next") {
            webYouTubeHeaders(client, visitor = null)
            setBody(
                NextBody(
                    context = client.toContext(locale, null, null),
                    videoId = videoId,
                    playlistId = playlistId,
                    playlistSetVideoId = null,
                    index = null,
                    params = null,
                    continuation = null,
                ),
            )
        }
    }

    suspend fun getLiveChat(
        continuation: String,
        offsetMs: Long? = null,
        replay: Boolean = false,
    ) = withRetry {
        val client = YouTubeClient.WEB
        val endpoint = if (replay) "get_live_chat_replay" else "get_live_chat"
        httpClient.post("https://www.youtube.com/youtubei/v1/live_chat/$endpoint") {
            webYouTubeHeaders(client)
            setBody(
                GetLiveChatBody(
                    context = client.toContext(locale, visitorData, null),
                    continuation = continuation,
                    currentPlayerState =
                        offsetMs?.let {
                            GetLiveChatBody.CurrentPlayerState(playerOffsetMs = it.toString())
                        },
                ),
            )
        }
    }

    suspend fun getSearchSuggestions(
        client: YouTubeClient,
        input: String,
    ) = withRetry {
        httpClient.post("music/get_search_suggestions") {
            ytClient(client)
            setBody(
                GetSearchSuggestionsBody(
                    context = client.toContext(locale, visitorData, null),
                    input = input,
                ),
            )
        }
    }

    suspend fun getQueue(
        client: YouTubeClient,
        videoIds: List<String>?,
        playlistId: String?,
    ) = withRetry {
        httpClient.post("music/get_queue") {
            ytClient(client)
            setBody(
                GetQueueBody(
                    context = client.toContext(locale, visitorData, null),
                    videoIds = videoIds,
                    playlistId = playlistId,
                ),
            )
        }
    }

    suspend fun getTranscript(
        client: YouTubeClient,
        videoId: String,
    ) = httpClient.post("https://music.youtube.com/youtubei/v1/get_transcript") {
        parameter("key", "AIzaSyC9XL3ZjWddXya6X74dJoCTL-WEYFDNX3")
        headers {
            append("Content-Type", "application/json")
        }
        setBody(
            GetTranscriptBody(
                context = client.toContext(locale, null, null),
                params = Base64.Default.encode("\n${11.toChar()}$videoId".toByteArray()),
            ),
        )
    }

    suspend fun getSwJsData() = httpClient.get("https://music.youtube.com/sw.js_data")

    /** Mints a new visitor: no visitorData goes out, so the answer is not the one in use. */
    suspend fun visitorId(client: YouTubeClient) =
        withRetry {
            httpClient.post("https://www.youtube.com/youtubei/v1/visitor_id") {
                webYouTubeHeaders(client, visitor = null)
                setBody(VisitorIdBody(context = client.toContext(locale, null, null)))
            }
        }

    suspend fun getWebServiceWorker(): String =
        httpClient
            .get("https://www.youtube.com/sw.js") {
                header("Origin", "https://www.youtube.com")
                header("Referer", "https://www.youtube.com")
            }.bodyAsText()

    suspend fun likeVideo(
        client: YouTubeClient,
        videoId: String,
    ) = httpClient.post("like/like") {
        ytClient(client, setLogin = true)
        setBody(
            LikeBody(
                context = client.toContext(locale, visitorData, dataSyncId),
                target = LikeBody.Target.VideoTarget(videoId),
            ),
        )
    }

    suspend fun unlikeVideo(
        client: YouTubeClient,
        videoId: String,
    ) = httpClient.post("like/removelike") {
        ytClient(client, setLogin = true)
        setBody(
            LikeBody(
                context = client.toContext(locale, visitorData, dataSyncId),
                target = LikeBody.Target.VideoTarget(videoId),
            ),
        )
    }

    suspend fun subscribeChannel(
        client: YouTubeClient,
        channelId: String,
    ) = httpClient.post("subscription/subscribe") {
        ytClient(client, setLogin = true)
        setBody(
            SubscribeBody(
                context = client.toContext(locale, visitorData, dataSyncId),
                channelIds = listOf(channelId),
            ),
        )
    }

    suspend fun unsubscribeChannel(
        client: YouTubeClient,
        channelId: String,
    ) = httpClient.post("subscription/unsubscribe") {
        ytClient(client, setLogin = true)
        setBody(
            SubscribeBody(
                context = client.toContext(locale, visitorData, dataSyncId),
                channelIds = listOf(channelId),
            ),
        )
    }

    suspend fun likePlaylist(
        client: YouTubeClient,
        playlistId: String,
    ) = httpClient.post("like/like") {
        ytClient(client, setLogin = true)
        setBody(
            LikeBody(
                context = client.toContext(locale, visitorData, dataSyncId),
                target = LikeBody.Target.PlaylistTarget(playlistId),
            ),
        )
    }

    suspend fun unlikePlaylist(
        client: YouTubeClient,
        playlistId: String,
    ) = httpClient.post("like/removelike") {
        ytClient(client, setLogin = true)
        setBody(
            LikeBody(
                context = client.toContext(locale, visitorData, dataSyncId),
                target = LikeBody.Target.PlaylistTarget(playlistId),
            ),
        )
    }

    suspend fun addToPlaylist(
        client: YouTubeClient,
        playlistId: String,
        videoId: String,
    ) = httpClient.post("browse/edit_playlist") {
        ytClient(client, setLogin = true)
        setBody(
            EditPlaylistBody(
                context = client.toContext(locale, visitorData, dataSyncId),
                playlistId = playlistId.removePrefix("VL"),
                actions =
                    listOf(
                        Action.AddVideoAction(addedVideoId = videoId),
                    ),
            ),
        )
    }

    suspend fun addPlaylistToPlaylist(
        client: YouTubeClient,
        playlistId: String,
        addPlaylistId: String,
    ) = httpClient.post("browse/edit_playlist") {
        ytClient(client, setLogin = true)
        setBody(
            EditPlaylistBody(
                context = client.toContext(locale, visitorData, dataSyncId),
                playlistId = playlistId.removePrefix("VL"),
                actions =
                    listOf(
                        Action.AddPlaylistAction(addedFullListId = addPlaylistId),
                    ),
            ),
        )
    }

    suspend fun removeFromPlaylist(
        client: YouTubeClient,
        playlistId: String,
        videoId: String,
        setVideoId: String,
    ) = httpClient.post("browse/edit_playlist") {
        ytClient(client, setLogin = true)
        setBody(
            EditPlaylistBody(
                context = client.toContext(locale, visitorData, dataSyncId),
                playlistId = playlistId.removePrefix("VL"),
                actions =
                    listOf(
                        Action.RemoveVideoAction(
                            removedVideoId = videoId,
                            setVideoId = setVideoId,
                        ),
                    ),
            ),
        )
    }

    suspend fun moveSongPlaylist(
        client: YouTubeClient,
        playlistId: String,
        setVideoId: String,
        successorSetVideoId: String?,
    ) = httpClient.post("browse/edit_playlist") {
        ytClient(client, setLogin = true)
        setBody(
            EditPlaylistBody(
                context = client.toContext(locale, visitorData, dataSyncId),
                playlistId = playlistId,
                actions =
                    listOf(
                        Action.MoveVideoAction(
                            movedSetVideoIdSuccessor = successorSetVideoId,
                            setVideoId = setVideoId,
                        ),
                    ),
            ),
        )
    }

    suspend fun createPlaylist(
        client: YouTubeClient,
        title: String,
    ) = httpClient.post("playlist/create") {
        ytClient(client, true)
        setBody(
            CreatePlaylistBody(
                context = client.toContext(locale, visitorData, dataSyncId),
                title = title,
            ),
        )
    }

    suspend fun renamePlaylist(
        client: YouTubeClient,
        playlistId: String,
        name: String,
    ) = httpClient.post("browse/edit_playlist") {
        ytClient(client, setLogin = true)
        setBody(
            EditPlaylistBody(
                context = client.toContext(locale, visitorData, dataSyncId),
                playlistId = playlistId,
                actions =
                    listOf(
                        Action.RenamePlaylistAction(
                            playlistName = name,
                        ),
                    ),
            ),
        )
    }

    suspend fun removeThumbnailPlaylist(
        client: YouTubeClient,
        playlistId: String,
    ) = httpClient.post("browse/edit_playlist") {
        ytClient(client, setLogin = true)
        setBody(
            EditPlaylistBody(
                context = client.toContext(locale, visitorData, dataSyncId),
                playlistId = playlistId,
                actions =
                    listOf(
                        Action.RemoveCustomThumbnailAction(),
                    ),
            ),
        )
    }

    suspend fun deletePlaylist(
        client: YouTubeClient,
        playlistId: String,
    ) = httpClient.post("playlist/delete") {
        println("deleting $playlistId")
        ytClient(client, setLogin = true)
        setBody(
            PlaylistDeleteBody(
                context = client.toContext(locale, visitorData, dataSyncId),
                playlistId = playlistId,
            ),
        )
    }

    suspend fun returnYouTubeDislike(videoId: String) =
        httpClient.get("https://returnyoutubedislikeapi.com/Votes?videoId=$videoId") {
            contentType(ContentType.Application.Json)
        }

    suspend fun getMediaInfo(videoId: String): Result<MediaInfo> =
        runCatching {
            val response = next(client = YouTubeClient.WEB, videoId, null, null, null, null, null).body<NextResponse>()
            val playerResponse =
                player(
                    client = YouTubeClient.ANDROID,
                    videoId = videoId,
                    playlistId = null,
                    signatureTimestamp = null,
                ).body<PlayerResponse>()

            val baseForInfo =
                response.contents.twoColumnWatchNextResults
                    ?.results
                    ?.results
                    ?.content
                    ?.find {
                        it?.videoSecondaryInfoRenderer != null
                    }?.videoSecondaryInfoRenderer

            val baseForTitle =
                response.contents.twoColumnWatchNextResults
                    ?.results
                    ?.results
                    ?.content
                    ?.find {
                        it?.videoPrimaryInfoRenderer != null
                    }?.videoPrimaryInfoRenderer

            val rytdEnabled = PlayerPreferences(MixTubeApplication.appContext).rytdEnabled.first()
            val returnYouTubeDislikeResponse =
                if (rytdEnabled) {
                    returnYouTubeDislike(videoId).body<ReturnYouTubeDislikeResponse>()
                } else {
                    null
                }

            val bestAudio =
                playerResponse.streamingData
                    ?.adaptiveFormats
                    ?.filter { it.isAudio }
                    ?.maxByOrNull { it.bitrate }
                    ?: playerResponse.streamingData
                        ?.formats
                        ?.filter { it.isAudio }
                        ?.maxByOrNull { it.bitrate }

            return@runCatching MediaInfo(
                videoId = videoId,
                title =
                    baseForTitle
                        ?.title
                        ?.runs
                        ?.firstOrNull()
                        ?.text,
                author =
                    baseForInfo
                        ?.owner
                        ?.videoOwnerRenderer
                        ?.title
                        ?.runs
                        ?.firstOrNull()
                        ?.text,
                authorId =
                    baseForInfo
                        ?.owner
                        ?.videoOwnerRenderer
                        ?.navigationEndpoint
                        ?.browseEndpoint
                        ?.browseId,
                authorThumbnail =
                    baseForInfo
                        ?.owner
                        ?.videoOwnerRenderer
                        ?.thumbnail
                        ?.thumbnails
                        ?.find {
                            it.height == 48
                        }?.url
                        ?.replace("s48", "s960"),
                description = baseForInfo?.attributedDescription?.content,
                subscribers =
                    baseForInfo
                        ?.owner
                        ?.videoOwnerRenderer
                        ?.subscriberCountText
                        ?.simpleText
                        ?.trim(),
                uploadDate = baseForTitle?.dateText?.simpleText,
                viewCount = returnYouTubeDislikeResponse?.viewCount,
                like = returnYouTubeDislikeResponse?.likes,
                dislike = returnYouTubeDislikeResponse?.dislikes,
                durationSeconds =
                    playerResponse.videoDetails?.lengthSeconds?.toIntOrNull()
                        ?: bestAudio
                            ?.approxDurationMs
                            ?.toLongOrNull()
                            ?.div(1000L)
                            ?.toInt(),
                mimeType = bestAudio?.mimeType,
                bitrate = bestAudio?.bitrate?.toLong(),
                sampleRate = bestAudio?.audioSampleRate,
                frameRate = bestAudio?.fps,
                width = bestAudio?.width,
                height = bestAudio?.height,
                contentLength = bestAudio?.contentLength.toString(),
                qualityLabel = bestAudio?.qualityLabel,
                videoId_tag = bestAudio?.itag,
            )
        }
}
