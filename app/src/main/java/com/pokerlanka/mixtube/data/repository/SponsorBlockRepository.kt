package com.pokerlanka.mixtube.data.repository

import android.util.Log
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.pokerlanka.mixtube.data.model.SponsorBlockCategories
import com.pokerlanka.mixtube.data.model.SponsorBlockSegment
import com.pokerlanka.mixtube.network.ProxyAwareClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private class HashedVideo(
    @SerialName("videoID") val videoId: String,
    val segments: List<HashedSegment> = emptyList(),
)

@Serializable
private class HashedSegment(
    val category: String = "",
    val actionType: String = "",
    val segment: List<Double> = emptyList(),
    val videoDuration: Double = 0.0,
)

@Serializable
private class HashedVideoSegments(
    @SerialName("videoID") val videoId: String,
    val segments: List<HashedFullSegment> = emptyList(),
)

@Serializable
private class HashedFullSegment(
    val category: String,
    val segment: List<Float> = emptyList(),
    @SerialName("UUID") val uuid: String = "",
    val actionType: String = "",
)

@Singleton
class SponsorBlockRepository
    @Inject
    constructor() {
        private val http = ProxyAwareClient()
        private val client: OkHttpClient
            get() = http.get()
        private val gson = Gson()
        private val segmentListType = object : TypeToken<List<SponsorBlockSegment>>() {}.type

        /** Segments for [videoId]. Only a hash prefix of the id is sent; the match is picked here. */
        suspend fun getSegments(videoId: String): List<SponsorBlockSegment> =
            withContext(Dispatchers.IO) {
                try {
                    client.newCall(Request.Builder().url(segmentsUrl(videoId)).build()).execute().use { response ->
                        if (response.isSuccessful) parseHashedVideoSegments(response.body.string(), videoId) else emptyList()
                    }
                } catch (e: IOException) {
                    Log.w(TAG, "Segment lookup failed: ${e.message}")
                    emptyList()
                } catch (e: SerializationException) {
                    Log.w(TAG, "Segment lookup unreadable: ${e.message}")
                    emptyList()
                }
            }

        /**
         * Read segments back from a stored payload. Null means "nothing stored or nothing readable",
         * which callers treat differently from an empty segment list.
         */
        fun parseSegments(json: String?): List<SponsorBlockSegment>? {
            if (json.isNullOrBlank()) return null
            return try {
                gson.fromJson(json, segmentListType)
            } catch (e: Exception) {
                null
            }
        }

        /** Serialize segments for the download store, in the shape [parseSegments] reads back. */
        fun serializeSegments(segments: List<SponsorBlockSegment>): String = gson.toJson(segments)

        /**
         * Submit a new SponsorBlock segment.
         * Uses query parameters as required by the SponsorBlock API.
         * @return true if the submission was accepted (HTTP 200), false otherwise.
         */
        suspend fun submitSegment(
            videoId: String,
            startTime: Float,
            endTime: Float,
            category: String,
            userId: String,
        ): Boolean =
            withContext(Dispatchers.IO) {
                try {
                    val uuid =
                        java.util.UUID
                            .randomUUID()
                            .toString()
                            .replace("-", "")
                    val duration = (endTime - startTime)
                    val submitUrl =
                        SKIP_SEGMENTS_URL
                            .toHttpUrl()
                            .newBuilder()
                            .addQueryParameter("videoID", videoId)
                            .addQueryParameter("startTime", startTime.toString())
                            .addQueryParameter("endTime", endTime.toString())
                            .addQueryParameter("category", category)
                            .addQueryParameter("userID", userId)
                            .addQueryParameter("userAgent", "MixTubeYouTube/1.0")
                            .addQueryParameter("UUID", uuid)
                            .addQueryParameter("duration", duration.toString())
                            .build()

                    val request =
                        Request
                            .Builder()
                            .url(submitUrl)
                            .post("".toRequestBody())
                            .build()

                    val response = client.newCall(request).execute()
                    response.use { resp -> resp.isSuccessful }
                } catch (e: Exception) {
                    e.printStackTrace()
                    false
                }
            }

        companion object {
            private const val TAG = "SponsorBlockRepository"
            private const val SKIP_SEGMENTS_URL = "https://sponsor.ajay.app/api/skipSegments"
            private const val HASH_PREFIX_LENGTH = 4
            private const val SKIP_ACTION = "skip"
            private val hashedJson = Json { ignoreUnknownKeys = true }

            /** The lookup for [videoId], by hash prefix, asking for every category and action type MixTube handles. */
            internal fun segmentsUrl(videoId: String): HttpUrl =
                SKIP_SEGMENTS_URL
                    .toHttpUrl()
                    .newBuilder()
                    .addPathSegment(hashPrefix(videoId))
                    .addQueryParameter("categories", SponsorBlockCategories.all.toJsonArray())
                    .addQueryParameter("actionTypes", SponsorBlockCategories.actionTypes.toJsonArray())
                    .build()

            /** The segments of [videoId] among the videos sharing its hash prefix. */
            internal fun parseHashedVideoSegments(
                json: String,
                videoId: String,
            ): List<SponsorBlockSegment> =
                hashedJson
                    .decodeFromString<List<HashedVideoSegments>>(json)
                    .firstOrNull { it.videoId == videoId }
                    ?.segments
                    .orEmpty()
                    .map { SponsorBlockSegment(it.category, it.segment, it.uuid, it.actionType) }

            private fun hashPrefix(videoId: String): String =
                MessageDigest
                    .getInstance("SHA-256")
                    .digest(videoId.toByteArray())
                    .toHexString()
                    .take(HASH_PREFIX_LENGTH)

            private fun List<String>.toJsonArray(): String = JsonArray(map { JsonPrimitive(it) }).toString()
        }
    }
