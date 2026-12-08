package com.pokerlanka.mixtube.innertube

import com.pokerlanka.mixtube.innertube.models.YouTubeClient

/**
 * The headers of a main-site (www.youtube.com) InnerTube POST. A signed-in [account] adds its own
 * after the anonymous set; without one the list is exactly what the anonymous request always sent.
 */
internal fun mainSiteHeaders(
    client: YouTubeClient,
    visitorData: String?,
    account: InnerTubeAccount?,
    nowSeconds: Long = System.currentTimeMillis() / 1000,
): List<Pair<String, String>> =
    buildList {
        add("X-YouTube-Client-Name" to client.clientId)
        add("X-YouTube-Client-Version" to client.clientVersion)
        add("X-Origin" to YouTubeClient.ORIGIN_YOUTUBE)
        add("Referer" to YouTubeClient.REFERER_YOUTUBE)
        visitorData?.let { add("X-Goog-Visitor-Id" to it) }
        account?.let { addAll(accountHeaders(it, YouTubeClient.ORIGIN_YOUTUBE, nowSeconds)) }
    }

/**
 * The headers of a main-site search. The [anonymous] form is the consent-free browser one; a
 * signed-in [account] replaces it with the account's cookie, so the results are the ones the account
 * is allowed to see.
 */
internal fun webSearchHeaders(
    client: YouTubeClient,
    anonymous: Boolean,
    hl: String,
    visitorData: String?,
    account: InnerTubeAccount?,
    nowSeconds: Long = System.currentTimeMillis() / 1000,
): List<Pair<String, String>> =
    buildList {
        add("X-YouTube-Client-Name" to client.clientId)
        add("X-YouTube-Client-Version" to client.clientVersion)
        val signedIn = account?.let { accountHeaders(it, YouTubeClient.ORIGIN_YOUTUBE, nowSeconds) }.orEmpty()
        when {
            signedIn.isNotEmpty() -> {
                add("X-Origin" to YouTubeClient.ORIGIN_YOUTUBE)
                add("Referer" to YouTubeClient.REFERER_YOUTUBE)
                add("Accept-Language" to "$hl, en;q=0.9")
                addAll(signedIn)
            }

            anonymous -> {
                add("Origin" to YouTubeClient.ORIGIN_YOUTUBE)
                add("Referer" to YouTubeClient.ORIGIN_YOUTUBE)
                add("Cookie" to "SOCS=CAE=")
                add("Accept-Language" to "$hl, en;q=0.9")
            }

            else -> {
                add("X-Origin" to YouTubeClient.ORIGIN_YOUTUBE)
                add("Referer" to YouTubeClient.REFERER_YOUTUBE)
            }
        }
        visitorData?.let { add("X-Goog-Visitor-Id" to it) }
    }
