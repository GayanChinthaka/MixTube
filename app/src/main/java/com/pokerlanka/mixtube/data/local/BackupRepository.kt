package com.pokerlanka.mixtube.data.local

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.room.withTransaction
import com.google.gson.GsonBuilder
import com.pokerlanka.mixtube.BuildConfig
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.data.audio.eq.EqStateJson
import com.pokerlanka.mixtube.data.local.entity.PlaylistEntity
import com.pokerlanka.mixtube.data.local.entity.PlaylistVideoCrossRef
import com.pokerlanka.mixtube.data.local.entity.SubscriptionGroupEntity
import com.pokerlanka.mixtube.data.local.entity.VideoEntity
import com.pokerlanka.mixtube.data.model.Video
import com.pokerlanka.mixtube.data.recommendation.MixTubeNeuroEngine
import com.pokerlanka.mixtube.innertube.YouTube
import com.pokerlanka.mixtube.player.audio.AudioEffectsEntryPoint
import com.pokerlanka.mixtube.utils.ThumbnailUrlResolver
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.io.StringReader
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.roundToLong

data class SettingsBackup(
    val strings: Map<String, String> = emptyMap(),
    val booleans: Map<String, Boolean> = emptyMap(),
    val ints: Map<String, Int> = emptyMap(),
    val floats: Map<String, Float> = emptyMap(),
    val longs: Map<String, Long> = emptyMap(),
    val stringSets: Map<String, Set<String>> = emptyMap(),
)

data class ContentPreferencesBackup(
    val preferredTopics: Set<String> = emptySet(),
    val blockedTopics: Set<String> = emptySet(),
    val blockedChannels: Set<String> = emptySet(),
)

data class BackupData(
    val version: Int = 2,
    val timestamp: Long = System.currentTimeMillis(),
    val viewHistory: List<VideoHistoryEntry>? = emptyList(),
    val searchHistory: List<SearchHistoryItem>? = emptyList(),
    val musicSearchHistory: List<SearchHistoryItem>? = emptyList(),
    val subscriptions: List<ChannelSubscription>? = emptyList(),
    val playlists: List<PlaylistEntity>? = emptyList(),
    val playlistVideos: List<PlaylistVideoCrossRef>? = emptyList(),
    val videos: List<VideoEntity>? = emptyList(),
    val subscriptionGroups: List<SubscriptionGroupEntity>? = emptyList(),
    val likedVideos: List<LikedVideoInfo>? = emptyList(),
    val contentPreferences: ContentPreferencesBackup? = null,
    val settings: SettingsBackup? = null,
)

private const val MASTER_APP_DATA_ENTRY = "app_data.json"
private const val MASTER_ENGINE_ENTRY = "engine_brain.json"

// The name predates the video stats ledger; backups written under it must still restore.
private const val MASTER_VIDEO_STATS_ENTRY = "recap_stats.json"

/** Settings other stores restore themselves, kept out of the player store's restore of the same flat backup. */
private val SETTINGS_OWNED_ELSEWHERE: Set<String> =
    LocalDataManager.BACKED_UP_NAMES + SearchHistoryRepository.SETTING_NAMES + AppFontPreferences.SETTING_NAMES

class BackupRepository(
    private val context: Context,
) {
    private val playerPreferences = PlayerPreferences(context)

    private val equalizer by lazy {
        EntryPointAccessors
            .fromApplication(context.applicationContext, AudioEffectsEntryPoint::class.java)
            .equalizerRepository()
    }

    private val localDataManager = LocalDataManager(context)

    private val appFontPreferences = AppFontPreferences(context)

    private val gson =
        GsonBuilder()
            .setPrettyPrinting()
            .disableHtmlEscaping()
            .create()

    private val backupJson = BackupJson(gson)

    private val viewHistory = ViewHistory.getInstance(context)

    private val searchHistoryRepo = SearchHistoryRepository(context)

    private val subscriptionRepo = SubscriptionRepository.getInstance(context)

    private val likedVideosRepo = LikedVideosRepository.getInstance(context)

    private val database = AppDatabase.get(context)

    private suspend fun getContentPreferencesBackup(): ContentPreferencesBackup {
        val engine = MixTubeNeuroEngine.getInstance(context)
        engine.initialize()
        val brain = engine.getBrainSnapshot()
        return ContentPreferencesBackup(
            preferredTopics = brain.preferredTopics,
            blockedTopics = brain.blockedTopics,
            blockedChannels = brain.blockedChannels,
        )
    }

    private suspend fun getMergedSettingsBackup(): SettingsBackup {
        val playerSettings = playerPreferences.getExportData()
        val localSettings = localDataManager.getExportData()
        val searchSettings = searchHistoryRepo.getSettingsBackup()
        val fontSettings = appFontPreferences.getSettingsBackup()
        val equalizerSettings = mapOf(EqStateJson.KEY to equalizer.exportJson())
        val exportedStrings =
            playerSettings.strings + localSettings.strings + searchSettings.strings + fontSettings.strings + equalizerSettings
        return SettingsBackup(
            strings = exportedStrings,
            booleans = playerSettings.booleans + localSettings.booleans + searchSettings.booleans,
            ints = playerSettings.ints + localSettings.ints + searchSettings.ints,
            floats = playerSettings.floats + localSettings.floats + searchSettings.floats,
            longs = playerSettings.longs + localSettings.longs + searchSettings.longs,
            stringSets = playerSettings.stringSets + localSettings.stringSets,
        )
    }

    private suspend fun exportBrainBytes(): ByteArray {
        val engine = MixTubeNeuroEngine.getInstance(context)
        engine.initialize()
        return ByteArrayOutputStream()
            .also { bos ->
                engine.exportBrainToStream(bos)
            }.toByteArray()
    }

    private suspend fun buildBackupData(): BackupData =
        BackupData(
            viewHistory = viewHistory.getAllHistory().first(),
            searchHistory = searchHistoryRepo.getSearchHistoryFlow().first(),
            musicSearchHistory = searchHistoryRepo.getSearchHistoryFlow(SearchHistoryScope.MUSIC).first(),
            subscriptions = subscriptionRepo.getAllSubscriptions().first(),
            playlists = database.playlistDao().getAllPlaylists().first(),
            playlistVideos = database.playlistDao().getAllPlaylistVideoCrossRefs(),
            videos = database.videoDao().getAllVideos(),
            subscriptionGroups = database.subscriptionGroupDao().getAllGroupsOnce(),
            likedVideos = likedVideosRepo.getAllLikedVideos().first(),
            contentPreferences = getContentPreferencesBackup(),
            settings = getMergedSettingsBackup(),
        )

    /** The master backup: app data, the recommendation engine and, when given, the video stats, in one ZIP. */
    private fun writeMasterZip(
        out: java.io.OutputStream,
        appData: BackupData,
        brainBytes: ByteArray?,
        videoStats: ByteArray?,
    ) {
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(MASTER_APP_DATA_ENTRY))
            backupJson.write(appData, zip)
            zip.closeEntry()
            if (brainBytes != null) {
                zip.putNextEntry(ZipEntry(MASTER_ENGINE_ENTRY))
                zip.write(brainBytes)
                zip.closeEntry()
            }
            if (videoStats != null) {
                zip.putNextEntry(ZipEntry(MASTER_VIDEO_STATS_ENTRY))
                zip.write(videoStats)
                zip.closeEntry()
            }
        }
    }

    suspend fun exportMasterBackup(
        uri: Uri,
        videoStats: ByteArray? = null,
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val backupData = buildBackupData()

                val brainBytes = exportBrainBytes()

                context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                    writeMasterZip(out, backupData, brainBytes, videoStats)
                } ?: return@withContext Result.failure(Exception("Could not open output stream"))

                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun importMasterBackup(
        uri: Uri,
        onVideoStats: (suspend (ByteArray) -> Unit)? = null,
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                var appData: BackupData? = null
                var appDataFound = false
                var brainBytes: ByteArray? = null
                var videoStatsBytes: ByteArray? = null
                var contentPreferences: ContentPreferencesBackup? = null

                context.contentResolver.openInputStream(uri)?.use { raw ->
                    ZipInputStream(raw).use { zip ->
                        var entry = zip.nextEntry
                        while (entry != null) {
                            when (entry.name) {
                                MASTER_APP_DATA_ENTRY -> {
                                    appDataFound = true
                                    // Read in place: the entry ends where the zip says, and the zip stays open.
                                    appData = backupJson.read(InputStreamReader(zip, Charsets.UTF_8))
                                }

                                MASTER_ENGINE_ENTRY -> {
                                    brainBytes = zip.readBytes()
                                }

                                MASTER_VIDEO_STATS_ENTRY -> {
                                    videoStatsBytes = zip.readBytes()
                                }
                            }
                            zip.closeEntry()
                            entry = zip.nextEntry
                        }
                    }
                } ?: return@withContext Result.failure(Exception("Could not read file"))

                if (!appDataFound && brainBytes == null) {
                    return@withContext Result.failure(Exception("Invalid master backup file"))
                }

                if (appDataFound) {
                    val backupData = appData ?: return@withContext Result.failure(Exception("Invalid app data in backup"))
                    contentPreferences = backupData.contentPreferences
                    importBackupData(backupData, restoreContentPreferences = false)
                }

                brainBytes?.let { bytes ->
                    MixTubeNeuroEngine.importBrainFromStream(context, bytes.inputStream())
                }

                videoStatsBytes?.let { bytes -> onVideoStats?.invoke(bytes) }

                contentPreferences?.let { preferences ->
                    MixTubeNeuroEngine.restoreContentPreferences(
                        context = context,
                        preferredTopics = preferences.preferredTopics,
                        blockedTopics = preferences.blockedTopics,
                        blockedChannels = preferences.blockedChannels,
                    )
                }

                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private suspend fun importBackupData(
        backupData: BackupData,
        restoreContentPreferences: Boolean = true,
    ) {
        backupData.viewHistory?.let { entries ->
            if (entries.isNotEmpty()) viewHistory.bulkSaveHistoryEntries(entries)
        }
        backupData.likedVideos?.let { likedVideosRepo.restoreLikes(it) }
        backupData.searchHistory?.let { searchHistoryRepo.replaceSearchHistory(it) }
        backupData.musicSearchHistory?.let { searchHistoryRepo.replaceSearchHistory(it, SearchHistoryScope.MUSIC) }
        backupData.subscriptions?.let { subs ->
            subscriptionRepo.subscribeAll(subs)
            val channelNames = subs.map { it.channelName }.filter { it.isNotEmpty() }
            if (channelNames.isNotEmpty()) {
                try {
                    MixTubeNeuroEngine.bootstrapFromSubscriptions(context, channelNames)
                } catch (_: Exception) {
                }
            }
        }
        database.withTransaction {
            backupData.videos?.forEach { database.videoDao().insertVideoOrIgnore(it) }
            backupData.playlists?.forEach { database.playlistDao().insertPlaylist(it) }
            backupData.playlistVideos?.forEach { database.playlistDao().insertPlaylistVideoCrossRef(it) }
            backupData.subscriptionGroups?.let { groups ->
                if (groups.isNotEmpty()) {
                    database.subscriptionGroupDao().insertAll(groups)
                }
            }
        }
        if (restoreContentPreferences) {
            backupData.contentPreferences?.let { preferences ->
                MixTubeNeuroEngine.restoreContentPreferences(
                    context = context,
                    preferredTopics = preferences.preferredTopics,
                    blockedTopics = preferences.blockedTopics,
                    blockedChannels = preferences.blockedChannels,
                )
            }
        }
        backupData.settings?.let { backedUp ->
            backedUp.strings[EqStateJson.KEY]?.let { equalizer.importJson(it) }
            val settings = backedUp.copy(strings = backedUp.strings - EqStateJson.KEY)
            playerPreferences.restoreData(settings, ownedElsewhere = SETTINGS_OWNED_ELSEWHERE)
            localDataManager.restoreData(settings)
            searchHistoryRepo.restoreSettings(settings)
            appFontPreferences.restoreSettings(settings)
        }
    }
}
