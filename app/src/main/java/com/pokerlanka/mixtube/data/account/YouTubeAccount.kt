package com.pokerlanka.mixtube.data.account

import androidx.compose.runtime.Immutable
import com.pokerlanka.mixtube.innertube.InnerTubeAccount

/**
 * The one YouTube account MixTube is signed in with: the youtube.com session it signs requests with,
 * and who the account menu said it is.
 */
@Immutable
class YouTubeAccount(
    val cookie: String,
    val visitorData: String?,
    val dataSyncId: String?,
    val name: String,
    val email: String?,
    val channelHandle: String?,
    val avatarUrl: String?,
) {
    fun toInnerTubeAccount(): InnerTubeAccount = InnerTubeAccount(cookie = cookie, visitorData = visitorData, dataSyncId = dataSyncId)

    override fun equals(other: Any?): Boolean =
        other is YouTubeAccount &&
            cookie == other.cookie &&
            visitorData == other.visitorData &&
            dataSyncId == other.dataSyncId &&
            name == other.name &&
            email == other.email &&
            channelHandle == other.channelHandle &&
            avatarUrl == other.avatarUrl

    override fun hashCode(): Int = listOf(cookie, visitorData, dataSyncId, name, email, channelHandle, avatarUrl).hashCode()

    // The cookie is a credential: never let a log line or crash report print it.
    override fun toString(): String = "YouTubeAccount(name=$name)"
}
