package com.pokerlanka.mixtube.player.stream

import android.os.SystemClock
import android.util.Log
import com.pokerlanka.mixtube.innertube.YouTube
import com.pokerlanka.mixtube.innertube.accountPlayer
import com.pokerlanka.mixtube.innertube.models.YouTubeClient
import com.pokerlanka.mixtube.innertube.models.YouTubeLocale
import com.pokerlanka.mixtube.innertube.models.response.PlayerResponse
import com.pokerlanka.mixtube.player.error.PlayerDiagnostics
import com.pokerlanka.mixtube.utils.cipher.PipePipeNsigDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * A video's streams from [YouTubeClient.TV_TIZEN], the source that keeps serving a visitor GVS has
 * walled on the app clients (#921). Every format it returns is signed, so the signatures and `n`
 * parameters are solved by the remote decoder against the player whose timestamp the request
 * carried, and an answer with a pre-roll is held until GVS will serve it ([PrerollWait]). Null when
 * any step is unavailable; callers fall back to what they did before.
 */
internal object TizenStreamResolver {
    private const val TAG = "TizenStreams"
    private const val PLAYER_TIMEOUT_MS = 8_000L

    /**
     * @param failureReasons the ladder's list, so a refusal here counts toward its verdicts.
     * @param asAccount ask as the signed-in account rather than anonymously, for a video only it may play.
     */
    suspend fun resolve(
        videoId: String,
        failureReasons: MutableList<String>? = null,
        asAccount: Boolean = false,
    ): InnerTubeVideoStreamExtractor.VideoExtractionResult? =
        withContext(Dispatchers.IO) {
            val label = if (asAccount) "TV_TIZEN(account)" else "TV_TIZEN"
            val refuse = { why: String -> fail(videoId, label, why, failureReasons) }
            val signatureTimestamp =
                PipePipeNsigDecoder.signatureTimestamp() ?: return@withContext refuse("not asked (no signature timestamp)")
            val response =
                withTimeoutOrNull(PLAYER_TIMEOUT_MS) {
                    if (asAccount) {
                        YouTube.accountPlayer(videoId, YouTubeClient.TV_TIZEN, signatureTimestamp, YouTubeLocale.EXTRACTION)
                    } else {
                        YouTube.player(
                            videoId,
                            client = YouTubeClient.TV_TIZEN,
                            signatureTimestamp = signatureTimestamp,
                            localeOverride = YouTubeLocale.EXTRACTION,
                            apiUrl = YouTubeClient.API_URL_YOUTUBE,
                        )
                    }.getOrNull()
                } ?: return@withContext refuse("timeout or null response")
            val answeredAtMs = SystemClock.elapsedRealtime()
            if (response.playabilityStatus.status != "OK") {
                return@withContext refuse(PlayabilityVerdict.refusal(response.playabilityStatus, response.videoDetails != null))
            }
            val formats = response.streamingData?.adaptiveFormats.orEmpty()
            val playable = playableFormats(formats)
            val video = playable.filter { !it.isAudio && it.height != null && it.width != null }
            val audio = playable.filter { it.isAudio }
            if (video.isEmpty() || audio.isEmpty()) {
                return@withContext refuse("${playable.size}/${formats.size} formats solved")
            }
            val prerollMs = PrerollWait.of(response.adPlacements)
            val waitMs = prerollMs - (SystemClock.elapsedRealtime() - answeredAtMs)
            val message =
                "$label streams for $videoId: ${video.size} video, ${audio.size} audio" +
                    if (prerollMs > 0) ", pre-roll wait ${waitMs.coerceAtLeast(0)}ms" else ""
            Log.w(TAG, message)
            PlayerDiagnostics.logWarning(TAG, message)
            if (waitMs > 0) delay(waitMs)
            InnerTubeVideoStreamExtractor.VideoExtractionResult(
                videoFormats = video,
                audioFormats = audio,
                playerResponse = response,
                usedClient = YouTubeClient.TV_TIZEN,
                sabrInfo = null,
            )
        }

    private suspend fun playableFormats(formats: List<PlayerResponse.StreamingData.Format>): List<PlayerResponse.StreamingData.Format> {
        val ciphers = formats.associateWith { SignatureCipher.parse(it.signatureCipher ?: it.cipher) }
        val solved = PipePipeNsigDecoder.decodeSignatures(ciphers.values.mapNotNull { it?.signature })
        val signed =
            formats.mapNotNull { format ->
                val cipher = ciphers[format] ?: return@mapNotNull format.takeIf { !it.url.isNullOrEmpty() }
                solved[cipher.signature]?.let { format.copy(url = cipher.signedUrl(it)) }
            }
        PipePipeNsigDecoder.prefetch(signed.mapNotNull { it.url })
        return signed.mapNotNull { format ->
            val url = format.url ?: return@mapNotNull null
            if (PipePipeNsigDecoder.rawN(url) == null) return@mapNotNull format
            PipePipeNsigDecoder.deobfuscateUrl(url)?.let { format.copy(url = it) }
        }
    }

    private fun fail(
        videoId: String,
        label: String,
        why: String,
        failureReasons: MutableList<String>?,
    ): InnerTubeVideoStreamExtractor.VideoExtractionResult? {
        failureReasons?.add("$label: $why")
        Log.w(TAG, "$label unavailable for $videoId: $why")
        PlayerDiagnostics.logWarning(TAG, "$label unavailable for $videoId: $why")
        return null
    }
}
