package com.pokerlanka.mixtube.player.cast

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import com.google.android.gms.cast.CastDevice
import com.google.android.gms.cast.HlsSegmentFormat
import com.google.android.gms.cast.HlsVideoSegmentFormat
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaSeekOptions
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.media.RemoteMediaClient
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.images.WebImage
import com.pokerlanka.mixtube.di.ApplicationScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

private const val TAG = "CastController"
private const val START_TIMEOUT_MS = 45_000L
private const val HLS_TYPE = "application/vnd.apple.mpegurl"
private const val VIDEO_ID_KEY = "videoId"

/** A Google Cast device on this network, as the device picker lists it. */
@Immutable
data class CastTarget(
    val id: String,
    val name: String,
    val description: String?,
)

/** A video to send to a Cast device, and where the phone was in it. */
@Immutable
internal data class CastRequest(
    val videoId: String,
    val title: String,
    val thumbnailUrl: String?,
    val durationSeconds: Long,
    val positionMs: Long,
    val attempts: List<CastAttempt>,
    val playbackRate: Float = 1f,
)

/**
 * Sends videos to Google Cast devices. Devices are searched for only while [startSearch] is in
 * effect, a pick starts a Cast session through MediaRouter, and the video then plays in the Default
 * Media Receiver from [StreamProxyServer], because googlevideo URLs only answer this phone.
 *
 * Without Google Play services nothing is found and nothing is cast. Every call is made on the main
 * thread, as MediaRouter and the Cast framework require.
 */
@Singleton
class CastController
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        @ApplicationScope private val appScope: CoroutineScope,
        private val proxy: StreamProxyServer,
    ) {
        private val _devices = MutableStateFlow<List<CastTarget>>(emptyList())

        /** The Cast devices found since [startSearch]. */
        val devices: StateFlow<List<CastTarget>> = _devices.asStateFlow()

        private val _searching = MutableStateFlow(false)

        /** Whether devices are being searched for. */
        val searching: StateFlow<Boolean> = _searching.asStateFlow()

        private val _castingTo = MutableStateFlow<String?>(null)

        /** The name of the device a Cast session is open with, or null. */
        val castingTo: StateFlow<String?> = _castingTo.asStateFlow()

        private val _playback = MutableStateFlow<CastPlayback?>(null)

        /** What the device plays while a Cast session is open, or null. */
        val playback: StateFlow<CastPlayback?> = _playback.asStateFlow()

        private val _finished = MutableSharedFlow<String>(extraBufferCapacity = 1)

        /** Videos the device played to their end. */
        val finished: SharedFlow<String> = _finished.asSharedFlow()

        private var statusClient: RemoteMediaClient? = null
        private var finishedVideoId: String? = null
        private var endedAt: Pair<String, Long>? = null

        private val statusCallback =
            object : RemoteMediaClient.Callback() {
                override fun onStatusUpdated() = refreshPlayback()
            }

        private var castContext: CastContext? = null
        private var contextRequested = false
        private val router by lazy { MediaRouter.getInstance(context) }
        private var selector: MediaRouteSelector? = null
        private var searchRequested = false
        private var pending: CastRequest? = null
        private var castJob: Job? = null

        // In memory only: the first cast to a device after an app start tries every mode again.
        private val failedModes = ConcurrentHashMap<String, MutableSet<CastMode>>()

        private val routerCallback =
            object : MediaRouter.Callback() {
                override fun onRouteAdded(
                    router: MediaRouter,
                    route: MediaRouter.RouteInfo,
                ) = refreshDevices()

                override fun onRouteChanged(
                    router: MediaRouter,
                    route: MediaRouter.RouteInfo,
                ) = refreshDevices()

                override fun onRouteRemoved(
                    router: MediaRouter,
                    route: MediaRouter.RouteInfo,
                ) = refreshDevices()
            }

        private val sessionListener =
            object : SessionManagerListener<CastSession> {
                override fun onSessionStarted(
                    session: CastSession,
                    sessionId: String,
                ) = onSessionReady(session)

                override fun onSessionResumed(
                    session: CastSession,
                    wasSuspended: Boolean,
                ) = onSessionReady(session)

                override fun onSessionStartFailed(
                    session: CastSession,
                    error: Int,
                ) = onSessionGone()

                override fun onSessionEnded(
                    session: CastSession,
                    error: Int,
                ) = onSessionGone()

                override fun onSessionResumeFailed(
                    session: CastSession,
                    error: Int,
                ) = onSessionGone()

                override fun onSessionStarting(session: CastSession) = Unit

                override fun onSessionEnding(session: CastSession) {
                    val videoId = _playback.value?.videoId ?: return
                    val client = session.remoteMediaClient ?: return
                    endedAt = videoId to client.approximateStreamPosition
                }

                override fun onSessionResuming(
                    session: CastSession,
                    sessionId: String,
                ) = Unit

                override fun onSessionSuspended(
                    session: CastSession,
                    reason: Int,
                ) = Unit
            }

        /** Lists Cast devices until [stopSearch]. Only the device picker searches, so nothing scans while it is closed. */
        fun startSearch() {
            searchRequested = true
            _devices.value = emptyList()
            proxy.start()
            withCastContext { castContext ->
                if (!searchRequested) return@withCastContext
                val routeSelector = castContext.mergedSelector ?: return@withCastContext
                selector = routeSelector
                _searching.value = true
                router.addCallback(routeSelector, routerCallback, MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN)
                refreshDevices()
            }
        }

        fun stopSearch() {
            searchRequested = false
            _searching.value = false
            if (selector != null) router.removeCallback(routerCallback)
        }

        /**
         * Plays [request] on [target], connecting to it first when no session with it is open.
         * Returns false, and casts nothing, when the video has no stream a Cast device can play.
         */
        internal fun cast(
            target: CastTarget,
            request: CastRequest,
        ): Boolean {
            val castContext = castContext ?: return false
            if (request.attempts.isEmpty()) return false
            pending = request
            proxy.start()
            val session = castContext.sessionManager.currentCastSession
            if (session != null && session.isConnected && session.castDevice?.deviceId == routeDeviceId(target)) {
                onSessionReady(session)
                return true
            }
            val route = router.routes.firstOrNull { it.id == target.id } ?: return false
            router.selectRoute(route)
            return true
        }

        fun play() {
            statusClient?.play()
        }

        fun pause() {
            statusClient?.pause()
        }

        fun setPlaybackRate(rate: Float) {
            statusClient?.setPlaybackRate(CastStatus.supportedRate(rate))
        }

        fun seekTo(positionMs: Long) {
            statusClient?.seek(MediaSeekOptions.Builder().setPosition(positionMs).build())
        }

        /** Where the device is in its video now, estimated between its status reports. */
        fun positionMs(): Long = statusClient?.approximateStreamPosition ?: 0L

        /** Whether the device played [videoId] to its end and has not been sent anything since. */
        fun hasFinished(videoId: String): Boolean = finishedVideoId == videoId

        /** The video the last session played and where it was when it ended, once. */
        fun takeEndedAt(): Pair<String, Long>? = endedAt.also { endedAt = null }

        /** Plays [request] on the device a session is open with; false when none is, or the video can't be cast. */
        internal fun castToSession(request: CastRequest): Boolean {
            val session = castContext?.sessionManager?.currentCastSession?.takeIf { it.isConnected } ?: return false
            if (request.attempts.isEmpty()) return false
            pending = request
            proxy.start()
            onSessionReady(session)
            return true
        }

        /** Stops the video on the TV and closes the Cast session. */
        fun stop() {
            castJob?.cancel()
            pending = null
            castContext?.sessionManager?.endCurrentSession(true)
        }

        private fun onSessionReady(session: CastSession) {
            val deviceName = session.castDevice?.friendlyName
            follow(session, deviceName.orEmpty())
            pending?.let { request ->
                pending = null
                finishedVideoId = null
                _playback.value = _playback.value?.copy(videoId = request.videoId, playing = false, buffering = true, durationMs = 0L)
                castJob?.cancel()
                castJob = appScope.launch(Dispatchers.Main) { play(session, request) }
            }
            // Last, so whoever follows the session sees the video it is about to play.
            _castingTo.value = deviceName
        }

        private fun onSessionGone() {
            castJob?.cancel()
            pending = null
            statusClient?.unregisterCallback(statusCallback)
            statusClient = null
            _playback.value = null
            _castingTo.value = null
            proxy.stop()
        }

        /** Mirrors [session]'s receiver into [playback]; a resumed session names its video from the media's custom data. */
        private fun follow(
            session: CastSession,
            deviceName: String,
        ) {
            val client = session.remoteMediaClient ?: return
            if (statusClient !== client) {
                statusClient?.unregisterCallback(statusCallback)
                statusClient = client
                client.registerCallback(statusCallback)
            }
            _playback.value =
                (_playback.value ?: CastPlayback(deviceName = deviceName))
                    .copy(deviceName = deviceName)
                    .let {
                        it.copy(
                            videoId =
                                it.videoId ?: client.mediaInfo
                                    ?.customData
                                    ?.optString(VIDEO_ID_KEY)
                                    ?.ifEmpty { null },
                        )
                    }
            refreshPlayback()
        }

        private fun refreshPlayback() {
            val client = statusClient ?: return
            val playback = _playback.value ?: return
            val status = client.mediaStatus ?: return
            val videoId = playback.videoId
            // A status still about the last video must not finish the one just sent.
            val statusVideoId = client.mediaInfo?.customData?.optString(VIDEO_ID_KEY)
            if (videoId != null && videoId == statusVideoId && videoId != finishedVideoId &&
                CastStatus.finished(status.playerState, status.idleReason)
            ) {
                finishedVideoId = videoId
                _finished.tryEmit(videoId)
            }
            _playback.value = CastStatus.applied(playback, status.playerState, client.streamDuration)
        }

        /** Tries each [CastAttempt] in turn, skipping the modes this device already failed. */
        private suspend fun play(
            session: CastSession,
            request: CastRequest,
        ) {
            val device = session.castDevice ?: return
            val deviceKey = device.deviceId
            val host =
                CastNetwork.advertisedHostFor(
                    rendererIp = device.ipAddress?.hostAddress,
                    addresses = withContext(Dispatchers.IO) { CastNetwork.localAddresses() },
                ) ?: return
            val ladder = (request.attempts.filterNot { it.mode in failedModes[deviceKey].orEmpty() }).ifEmpty { request.attempts }
            for (attempt in ladder) {
                // A video that can't be registered says nothing about the device, so it isn't remembered.
                val url =
                    try {
                        withContext(Dispatchers.IO) { register(attempt, host, request.durationSeconds) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Could not prepare ${attempt.mode}: ${e.message}")
                        continue
                    }
                val client = session.remoteMediaClient ?: return
                Log.i(TAG, "Casting ${attempt.mode}")
                val started =
                    withTimeoutOrNull(START_TIMEOUT_MS) {
                        client.loadAndWait(mediaInfo(url, attempt, request), request.positionMs, request.playbackRate) &&
                            client.awaitStarted()
                    } ?: false
                if (started) return
                Log.w(TAG, "${attempt.mode} did not play, trying the next mode")
                failedModes.getOrPut(deviceKey) { ConcurrentHashMap.newKeySet() } += attempt.mode
            }
            Log.w(TAG, "No cast mode played")
            stop()
        }

        private fun register(
            attempt: CastAttempt,
            host: String,
            durationSeconds: Long,
        ): String =
            when (attempt) {
                is CastAttempt.Muxed -> {
                    proxy.registerStream(attempt.url, host, attempt.contentType)
                }

                is CastAttempt.Hls -> {
                    proxy.registerHlsCast(
                        host = host,
                        videoVariants = attempt.variants,
                        audioUrl = attempt.audio.url,
                        audioMime = attempt.audio.mime,
                        audioBitrate = attempt.audio.bitrate,
                        audioCodec = attempt.audio.codec,
                        audioSegmentRanges = attempt.audio.segmentRanges,
                        durationSeconds = durationSeconds,
                    )
                }
            }

        private fun mediaInfo(
            url: String,
            attempt: CastAttempt,
            request: CastRequest,
        ): MediaInfo {
            val metadata =
                MediaMetadata(MediaMetadata.MEDIA_TYPE_MOVIE).apply {
                    putString(MediaMetadata.KEY_TITLE, request.title)
                    request.thumbnailUrl?.let { addImage(WebImage(Uri.parse(it))) }
                }
            return MediaInfo
                .Builder(url)
                .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
                .setMetadata(metadata)
                .setCustomData(JSONObject().put(VIDEO_ID_KEY, request.videoId))
                .apply { if (request.durationSeconds > 0L) setStreamDuration(request.durationSeconds * 1000) }
                .apply {
                    when (attempt) {
                        is CastAttempt.Muxed -> {
                            setContentType(attempt.contentType)
                        }

                        is CastAttempt.Hls -> {
                            setContentType(HLS_TYPE)
                            setHlsSegmentFormat(HlsSegmentFormat.FMP4)
                            setHlsVideoSegmentFormat(HlsVideoSegmentFormat.FMP4)
                        }
                    }
                }.build()
        }

        private suspend fun RemoteMediaClient.loadAndWait(
            info: MediaInfo,
            positionMs: Long,
            rate: Float,
        ): Boolean =
            suspendCancellableCoroutine { continuation ->
                val request =
                    MediaLoadRequestData
                        .Builder()
                        .setMediaInfo(info)
                        .setAutoplay(true)
                        .setCurrentTime(positionMs)
                        .setPlaybackRate(CastStatus.supportedRate(rate))
                        .build()
                load(request).setResultCallback { result ->
                    if (!result.status.isSuccess) Log.w(TAG, "Load refused: ${result.status.statusCode}")
                    if (continuation.isActive) continuation.resume(result.status.isSuccess)
                }
            }

        /** Whether the receiver gets the media going (playing, or paused after a resume seek) rather than failing. */
        private suspend fun RemoteMediaClient.awaitStarted(): Boolean =
            suspendCancellableCoroutine { continuation ->
                val callback =
                    object : RemoteMediaClient.Callback() {
                        override fun onStatusUpdated() {
                            val status = mediaStatus ?: return
                            val outcome =
                                when {
                                    status.playerState == MediaStatus.PLAYER_STATE_PLAYING ||
                                        status.playerState == MediaStatus.PLAYER_STATE_PAUSED -> true

                                    status.playerState == MediaStatus.PLAYER_STATE_IDLE &&
                                        status.idleReason == MediaStatus.IDLE_REASON_ERROR -> false

                                    else -> return
                                }
                            unregisterCallback(this)
                            if (continuation.isActive) continuation.resume(outcome)
                        }
                    }
                registerCallback(callback)
                continuation.invokeOnCancellation { unregisterCallback(callback) }
                callback.onStatusUpdated()
            }

        private fun refreshDevices() {
            val routeSelector = selector ?: return
            _devices.value =
                router.routes
                    .filter { !it.isDefaultOrBluetooth && it.isEnabled && it.matchesSelector(routeSelector) }
                    .map { CastTarget(id = it.id, name = it.name, description = it.description) }
        }

        private fun routeDeviceId(target: CastTarget): String? =
            router.routes
                .firstOrNull { it.id == target.id }
                ?.extras
                ?.let(CastDevice::getFromBundle)
                ?.deviceId

        /** Runs [block] once the Cast framework is ready; never, without Google Play services. */
        private fun withCastContext(block: (CastContext) -> Unit) {
            val ready = castContext
            if (ready != null) {
                block(ready)
                return
            }
            if (contextRequested) return
            val services = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context)
            if (services != ConnectionResult.SUCCESS) {
                Log.i(TAG, "Google Play services unavailable ($services): no Cast")
                return
            }
            contextRequested = true
            CastContext
                .getSharedInstance(context, ContextCompat.getMainExecutor(context))
                .addOnSuccessListener { castContext ->
                    this.castContext = castContext
                    castContext.sessionManager.addSessionManagerListener(sessionListener, CastSession::class.java)
                    castContext.sessionManager.currentCastSession
                        ?.takeIf { it.isConnected }
                        ?.let { _castingTo.value = it.castDevice?.friendlyName }
                    block(castContext)
                }.addOnFailureListener {
                    contextRequested = false
                    Log.w(TAG, "Cast unavailable: ${it.message}")
                }
        }
    }
