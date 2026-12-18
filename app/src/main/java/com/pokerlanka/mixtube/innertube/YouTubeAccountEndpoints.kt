package com.pokerlanka.mixtube.innertube

import com.pokerlanka.mixtube.innertube.models.YouTubeClient
import com.pokerlanka.mixtube.innertube.models.YouTubeLocale
import com.pokerlanka.mixtube.innertube.models.body.Action
import com.pokerlanka.mixtube.innertube.models.body.CreatePlaylistBody
import com.pokerlanka.mixtube.innertube.models.response.CreatePlaylistResponse
import com.pokerlanka.mixtube.innertube.models.response.PlayerResponse
import com.pokerlanka.mixtube.innertube.pages.VideoPlaylistPage
import com.pokerlanka.mixtube.innertube.pages.account.AccountInfo
import com.pokerlanka.mixtube.innertube.pages.account.AccountPlaylistsPage
import com.pokerlanka.mixtube.innertube.pages.account.AccountWatchHistoryPage
import com.pokerlanka.mixtube.innertube.pages.account.SubscribedChannelsPage
import com.pokerlanka.mixtube.innertube.pages.account.WebHomeFeedPage
import com.pokerlanka.mixtube.innertube.pages.account.newClientPlaybackNonce
import com.pokerlanka.mixtube.innertube.pages.account.playbackPingUrl
import com.pokerlanka.mixtube.innertube.pages.account.toAccountInfo
import com.pokerlanka.mixtube.innertube.pages.account.toAccountPlaylistsPage
import com.pokerlanka.mixtube.innertube.pages.account.toAccountWatchHistoryPage
import com.pokerlanka.mixtube.innertube.pages.account.toSubscribedChannelsPage
import com.pokerlanka.mixtube.innertube.pages.account.toWebHomeFeedPage
import com.pokerlanka.mixtube.innertube.pages.account.videostatsPlaybackUrl
import com.pokerlanka.mixtube.innertube.pages.toVideoPlaylistPage
import io.ktor.client.call.body
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.Json

private const val HOME_FEED_BROWSE_ID = "FEwhat_to_watch"
private const val SUBSCRIPTIONS_BROWSE_ID = "FEchannels"
private const val LIKED_VIDEOS_BROWSE_ID = "VLLL"
private const val WATCH_LATER_BROWSE_ID = "VLWL"
private const val ACCOUNT_PLAYLISTS_BROWSE_ID = "FEplaylist_aggregation"
private const val WATCH_HISTORY_BROWSE_ID = "FEhistory"
private const val PLAYLIST_EDIT_BATCH_SIZE = 50

/** Thrown by an account request made while no account is signed in. */
class NotSignedInException : IllegalStateException("No YouTube account is signed in")

private fun requireAccount(account: InnerTubeAccount?): InnerTubeAccount = account?.takeIf { it.isSignedIn } ?: throw NotSignedInException()

private fun normalizePlaylistBrowseId(playlistId: String): String {
    val clean = playlistId.trim()
    return if (clean.startsWith("VL")) clean else "VL$clean"
}

/** Who [account] is. Also the check that a cookie fresh from the sign-in page really is signed in. */
suspend fun YouTube.accountInfo(account: InnerTubeAccount? = signedInAccount): Result<AccountInfo> =
    runCatching {
        val signedIn = requireAccount(account)
        val response = innerTube.accountMenu(currentWebClient(), signedIn)
        Json.parseToJsonElement(response.bodyAsText()).toAccountInfo() ?: throw NotSignedInException()
    }

/** A page of the signed-in account's YouTube home feed; the first when [continuation] is null. */
suspend fun YouTube.accountHomeFeed(continuation: String? = null): Result<WebHomeFeedPage> =
    runCatching {
        val response =
            innerTube.accountBrowse(currentWebClient(), requireAccount(signedInAccount), HOME_FEED_BROWSE_ID, continuation)
        Json.parseToJsonElement(response.bodyAsText()).toWebHomeFeedPage()
    }

/** A page of the channels the signed-in account subscribes to. */
suspend fun YouTube.subscribedChannels(continuation: String? = null): Result<SubscribedChannelsPage> =
    runCatching {
        val response =
            innerTube.accountBrowse(currentWebClient(), requireAccount(signedInAccount), SUBSCRIPTIONS_BROWSE_ID, continuation)
        Json.parseToJsonElement(response.bodyAsText()).toSubscribedChannelsPage()
    }

/** A page of the signed-in account's liked videos, the private `LL` playlist. */
suspend fun YouTube.likedVideos(continuation: String? = null): Result<VideoPlaylistPage> =
    runCatching {
        val response =
            innerTube.accountBrowse(currentWebClient(), requireAccount(signedInAccount), LIKED_VIDEOS_BROWSE_ID, continuation)
        Json.parseToJsonElement(response.bodyAsText()).toVideoPlaylistPage()
    }

/** A page of the signed-in account's Watch Later (`WL`) playlist. */
suspend fun YouTube.watchLaterVideos(continuation: String? = null): Result<VideoPlaylistPage> =
    runCatching {
        val response =
            innerTube.accountBrowse(currentWebClient(), requireAccount(signedInAccount), WATCH_LATER_BROWSE_ID, continuation)
        Json.parseToJsonElement(response.bodyAsText()).toVideoPlaylistPage()
    }

/** A page of the signed-in account's owned and saved library playlists (`FEplaylist_aggregation`). */
suspend fun YouTube.accountPlaylists(continuation: String? = null): Result<AccountPlaylistsPage> =
    runCatching {
        val response =
            innerTube.accountBrowse(currentWebClient(), requireAccount(signedInAccount), ACCOUNT_PLAYLISTS_BROWSE_ID, continuation)
        Json.parseToJsonElement(response.bodyAsText()).toAccountPlaylistsPage()
    }

/** An authenticated page of a playlist (`VL<playlistId>`) including `setVideoId`s and editability. */
suspend fun YouTube.accountPlaylistPage(
    playlistId: String,
    continuation: String? = null,
): Result<VideoPlaylistPage> =
    runCatching {
        val browseId = if (continuation == null) normalizePlaylistBrowseId(playlistId) else null
        val response = innerTube.accountBrowse(currentWebClient(), requireAccount(signedInAccount), browseId, continuation)
        Json.parseToJsonElement(response.bodyAsText()).toVideoPlaylistPage()
    }

/** A page of the signed-in account's YouTube watch history (`FEhistory`). */
suspend fun YouTube.accountWatchHistory(continuation: String? = null): Result<AccountWatchHistoryPage> =
    runCatching {
        val response =
            innerTube.accountBrowse(currentWebClient(), requireAccount(signedInAccount), WATCH_HISTORY_BROWSE_ID, continuation)
        Json.parseToJsonElement(response.bodyAsText()).toAccountWatchHistoryPage()
    }

suspend fun YouTube.accountLikeVideo(
    videoId: String,
    like: Boolean,
): Result<Unit> =
    runCatching {
        val account = requireAccount(signedInAccount)
        val client = currentWebClient()
        if (like) {
            innerTube.accountLikeVideo(client, account, videoId)
        } else {
            innerTube.accountUnlikeVideo(client, account, videoId)
        }
    }.map { }

suspend fun YouTube.accountDislikeVideo(videoId: String): Result<Unit> =
    runCatching {
        innerTube.accountDislikeVideo(currentWebClient(), requireAccount(signedInAccount), videoId)
    }.map { }

suspend fun YouTube.accountLikePlaylist(
    playlistId: String,
    like: Boolean,
): Result<Unit> =
    runCatching {
        val account = requireAccount(signedInAccount)
        val client = currentWebClient()
        val rawId = playlistId.removePrefix("VL")
        if (like) {
            innerTube.accountLikePlaylist(client, account, rawId)
        } else {
            innerTube.accountUnlikePlaylist(client, account, rawId)
        }
    }.map { }

suspend fun YouTube.accountSubscribeChannel(
    channelId: String,
    subscribe: Boolean,
): Result<Unit> =
    runCatching {
        val account = requireAccount(signedInAccount)
        val client = currentWebClient()
        if (subscribe) {
            innerTube.accountSubscribeChannel(client, account, channelId)
        } else {
            innerTube.accountUnsubscribeChannel(client, account, channelId)
        }
    }.map { }

suspend fun YouTube.accountCreatePlaylist(
    title: String,
    privacyStatus: String = CreatePlaylistBody.PrivacyStatus.PRIVATE,
    videoIds: List<String>? = null,
): Result<String> =
    runCatching {
        val initialBatch = videoIds?.take(PLAYLIST_EDIT_BATCH_SIZE)?.takeIf { it.isNotEmpty() }
        val response =
            innerTube.accountCreatePlaylist(
                client = currentWebClient(),
                account = requireAccount(signedInAccount),
                title = title,
                privacyStatus = privacyStatus,
                videoIds = initialBatch,
            )
        val createdId = response.body<CreatePlaylistResponse>().playlistId
        val remaining = videoIds?.drop(PLAYLIST_EDIT_BATCH_SIZE).orEmpty()
        if (remaining.isNotEmpty()) {
            accountAddToPlaylist(createdId, remaining).getOrThrow()
        }
        createdId
    }

suspend fun YouTube.accountAddToPlaylist(
    playlistId: String,
    videoIds: List<String>,
): Result<Unit> =
    runCatching {
        if (videoIds.isEmpty()) return@runCatching
        val account = requireAccount(signedInAccount)
        val client = currentWebClient()
        val rawId = playlistId.removePrefix("VL")
        videoIds.chunked(PLAYLIST_EDIT_BATCH_SIZE).forEach { batch ->
            innerTube.accountEditPlaylist(
                client = client,
                account = account,
                playlistId = rawId,
                actions = batch.map(Action::AddVideoAction),
            )
        }
    }

suspend fun YouTube.accountRemoveFromPlaylist(
    playlistId: String,
    items: List<Pair<String, String>>,
): Result<Unit> =
    runCatching {
        if (items.isEmpty()) return@runCatching
        val account = requireAccount(signedInAccount)
        val client = currentWebClient()
        val rawId = playlistId.removePrefix("VL")
        items.chunked(PLAYLIST_EDIT_BATCH_SIZE).forEach { batch ->
            innerTube.accountEditPlaylist(
                client = client,
                account = account,
                playlistId = rawId,
                actions =
                    batch.map { (videoId, setVideoId) ->
                        Action.RemoveVideoAction(setVideoId = setVideoId, removedVideoId = videoId)
                    },
            )
        }
    }

suspend fun YouTube.accountMovePlaylistVideo(
    playlistId: String,
    setVideoId: String,
    successorSetVideoId: String?,
): Result<Unit> =
    runCatching {
        val rawId = playlistId.removePrefix("VL")
        innerTube.accountEditPlaylist(
            client = currentWebClient(),
            account = requireAccount(signedInAccount),
            playlistId = rawId,
            actions = listOf(Action.MoveVideoAction(setVideoId = setVideoId, movedSetVideoIdSuccessor = successorSetVideoId)),
        )
    }.map { }

suspend fun YouTube.accountUpdatePlaylistMetadata(
    playlistId: String,
    name: String? = null,
    description: String? = null,
    isPrivate: Boolean? = null,
): Result<Unit> =
    runCatching {
        val actions =
            buildList {
                if (name != null) add(Action.RenamePlaylistAction(name))
                if (description != null) add(Action.SetPlaylistDescriptionAction(description))
                if (isPrivate != null) {
                    add(
                        Action.SetPlaylistPrivacyAction(
                            if (isPrivate) CreatePlaylistBody.PrivacyStatus.PRIVATE else CreatePlaylistBody.PrivacyStatus.PUBLIC,
                        ),
                    )
                }
            }
        if (actions.isNotEmpty()) {
            innerTube.accountEditPlaylist(
                client = currentWebClient(),
                account = requireAccount(signedInAccount),
                playlistId = playlistId.removePrefix("VL"),
                actions = actions,
            )
        }
    }.map { }

suspend fun YouTube.accountDeletePlaylist(playlistId: String): Result<Unit> =
    runCatching {
        innerTube.accountDeletePlaylist(currentWebClient(), requireAccount(signedInAccount), playlistId.removePrefix("VL"))
    }.map { }

suspend fun YouTube.accountRemoveFromWatchHistory(feedbackTokens: List<String>): Result<Unit> =
    runCatching {
        val valid = feedbackTokens.filter(String::isNotBlank)
        if (valid.isNotEmpty()) {
            innerTube.accountFeedback(currentWebClient(), requireAccount(signedInAccount), valid)
        }
    }.map { }

/**
 * Files a watch of [videoId] in the signed-in account's history, the way the web player does: it
 * reads the playback tracking url of a signed-in player response and pings it. Returns whether a
 * ping was sent. The player response is never used to play anything.
 */
suspend fun YouTube.reportWatch(videoId: String): Result<Boolean> =
    runCatching {
        val account = requireAccount(signedInAccount)
        val client = currentWebClient()
        val response = innerTube.accountPlaybackTracking(client, account, videoId)
        val baseUrl = Json.parseToJsonElement(response.bodyAsText()).videostatsPlaybackUrl() ?: return@runCatching false
        innerTube.pingPlaybackTracking(playbackPingUrl(baseUrl, newClientPlaybackNonce(), client.clientVersion), account)
        true
    }

/** Whether a YouTube account is signed in, so a video refused to the anonymous player may be asked for as it. */
val YouTube.isSignedIn: Boolean
    get() = signedInAccount != null

/**
 * [videoId]'s player response as the signed-in account sees it: the way to play a video only the
 * account may watch, such as its own private upload. Fails when no account is signed in.
 */
suspend fun YouTube.accountPlayer(
    videoId: String,
    client: YouTubeClient,
    signatureTimestamp: Int?,
    localeOverride: YouTubeLocale? = null,
): Result<PlayerResponse> =
    runCatching {
        innerTube
            .accountPlayer(client, requireAccount(signedInAccount), videoId, signatureTimestamp, localeOverride)
            .body<PlayerResponse>()
    }
