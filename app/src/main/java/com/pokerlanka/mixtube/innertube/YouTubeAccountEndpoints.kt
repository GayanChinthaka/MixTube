package com.pokerlanka.mixtube.innertube

import com.pokerlanka.mixtube.innertube.pages.VideoPlaylistPage
import com.pokerlanka.mixtube.innertube.pages.account.AccountInfo
import com.pokerlanka.mixtube.innertube.pages.account.SubscribedChannelsPage
import com.pokerlanka.mixtube.innertube.pages.account.WebHomeFeedPage
import com.pokerlanka.mixtube.innertube.pages.account.newClientPlaybackNonce
import com.pokerlanka.mixtube.innertube.pages.account.playbackPingUrl
import com.pokerlanka.mixtube.innertube.pages.account.toAccountInfo
import com.pokerlanka.mixtube.innertube.pages.account.toSubscribedChannelsPage
import com.pokerlanka.mixtube.innertube.pages.account.toWebHomeFeedPage
import com.pokerlanka.mixtube.innertube.pages.account.videostatsPlaybackUrl
import com.pokerlanka.mixtube.innertube.pages.toVideoPlaylistPage
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.Json

private const val HOME_FEED_BROWSE_ID = "FEwhat_to_watch"
private const val SUBSCRIPTIONS_BROWSE_ID = "FEchannels"
private const val LIKED_VIDEOS_BROWSE_ID = "VLLL"

/** Thrown by an account request made while no account is signed in. */
class NotSignedInException : IllegalStateException("No YouTube account is signed in")

private fun requireAccount(account: InnerTubeAccount?): InnerTubeAccount = account?.takeIf { it.isSignedIn } ?: throw NotSignedInException()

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
