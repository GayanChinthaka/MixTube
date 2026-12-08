package com.pokerlanka.mixtube.innertube

import com.google.common.truth.Truth.assertThat
import com.pokerlanka.mixtube.innertube.models.YouTubeClient
import com.pokerlanka.mixtube.innertube.utils.sha1
import org.junit.Test

class InnerTubeAccountTest {
    private val now = 1_700_000_000L
    private val origin = "https://www.youtube.com"
    private val signedIn =
        InnerTubeAccount(
            cookie = "VISITOR_INFO1_LIVE=v; SAPISID=sap/abc; __Secure-3PAPISID=three; SID=s",
            visitorData = "CgtWaXNpdG9y",
            dataSyncId = "UCuser||",
        )

    @Test
    fun `the SAPISID hash is the timestamp and the sha1 of timestamp, SAPISID and origin`() {
        val header = sapisidAuthorization(mapOf("SAPISID" to "sap/abc"), origin, now)

        assertThat(header).isEqualTo("SAPISIDHASH ${now}_${sha1("$now sap/abc $origin")}")
        assertThat(header).matches("SAPISIDHASH \\d+_[0-9a-f]{40}")
    }

    @Test
    fun `the 1P and 3P hashes follow when their cookies are in the jar`() {
        val header = sapisidAuthorization(signedIn.cookies, origin, now)

        assertThat(header).isEqualTo(
            "SAPISIDHASH ${now}_${sha1("$now sap/abc $origin")} SAPISID3PHASH ${now}_${sha1("$now three $origin")}",
        )
    }

    @Test
    fun `a jar without SAPISID is not signed in and gets no auth headers`() {
        val anonymous = InnerTubeAccount(cookie = "VISITOR_INFO1_LIVE=v; YSC=y", visitorData = null, dataSyncId = null)

        assertThat(anonymous.isSignedIn).isFalse()
        assertThat(accountHeaders(anonymous, origin, now)).isEmpty()
    }

    @Test
    fun `a signed-in account sends its cookie, hash and account index`() {
        assertThat(accountHeaders(signedIn, origin, now)).containsExactly(
            "Cookie" to signedIn.cookie,
            "Authorization" to sapisidAuthorization(signedIn.cookies, origin, now),
            "X-Goog-AuthUser" to "0",
        )
    }

    @Test
    fun `only a brand account's data sync id acts on behalf of a user`() {
        assertThat(delegatedSessionId("UCuser||")).isNull()
        assertThat(delegatedSessionId("brand||UCuser")).isEqualTo("brand")
        assertThat(delegatedSessionId("plain")).isNull()
        assertThat(delegatedSessionId(null)).isNull()
    }

    @Test
    fun `the account never prints its cookie`() {
        assertThat(signedIn.toString()).doesNotContain("SAPISID")
    }

    @Test
    fun `an anonymous main-site request sends exactly the headers it always did`() {
        val headers = mainSiteHeaders(YouTubeClient.WEB, visitorData = "visitor", account = null, nowSeconds = now)

        assertThat(headers)
            .containsExactly(
                "X-YouTube-Client-Name" to YouTubeClient.WEB.clientId,
                "X-YouTube-Client-Version" to YouTubeClient.WEB.clientVersion,
                "X-Origin" to "https://www.youtube.com",
                "Referer" to "https://www.youtube.com/",
                "X-Goog-Visitor-Id" to "visitor",
            ).inOrder()
    }

    @Test
    fun `a signed-in main-site request adds the account's headers`() {
        val headers = mainSiteHeaders(YouTubeClient.WEB, visitorData = signedIn.visitorData, account = signedIn, nowSeconds = now)

        assertThat(headers).containsAtLeastElementsIn(accountHeaders(signedIn, origin, now))
        assertThat(headers).contains("X-Goog-Visitor-Id" to "CgtWaXNpdG9y")
    }

    @Test
    fun `an anonymous search sends exactly the consent-free browser headers`() {
        val headers =
            webSearchHeaders(YouTubeClient.WEB, anonymous = true, hl = "en", visitorData = "visitor", account = null, nowSeconds = now)

        assertThat(headers)
            .containsExactly(
                "X-YouTube-Client-Name" to YouTubeClient.WEB.clientId,
                "X-YouTube-Client-Version" to YouTubeClient.WEB.clientVersion,
                "Origin" to "https://www.youtube.com",
                "Referer" to "https://www.youtube.com",
                "Cookie" to "SOCS=CAE=",
                "Accept-Language" to "en, en;q=0.9",
                "X-Goog-Visitor-Id" to "visitor",
            ).inOrder()
    }

    @Test
    fun `a signed-in search sends the account cookie instead of the consent cookie`() {
        val headers =
            webSearchHeaders(YouTubeClient.WEB, anonymous = true, hl = "en", visitorData = null, account = signedIn, nowSeconds = now)

        assertThat(headers).contains("Cookie" to signedIn.cookie)
        assertThat(headers).doesNotContain("Cookie" to "SOCS=CAE=")
        assertThat(headers.map { it.first }).contains("Authorization")
    }
}
