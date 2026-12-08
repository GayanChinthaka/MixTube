package com.pokerlanka.mixtube.data.local

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room.databaseBuilder
import androidx.room.RoomDatabase
import com.pokerlanka.mixtube.data.local.dao.CacheDao
import com.pokerlanka.mixtube.data.local.dao.DownloadCollectionDao
import com.pokerlanka.mixtube.data.local.dao.DownloadDao
import com.pokerlanka.mixtube.data.local.dao.HomeFeedCacheDao
import com.pokerlanka.mixtube.data.local.dao.MusicGraphDao
import com.pokerlanka.mixtube.data.local.dao.NotificationDao
import com.pokerlanka.mixtube.data.local.dao.PlaylistDao
import com.pokerlanka.mixtube.data.local.dao.RecognitionHistoryDao
import com.pokerlanka.mixtube.data.local.dao.SubscriptionGroupDao
import com.pokerlanka.mixtube.data.local.dao.SyncLogDao
import com.pokerlanka.mixtube.data.local.dao.SyncPeerDao
import com.pokerlanka.mixtube.data.local.dao.VideoDao
import com.pokerlanka.mixtube.data.local.dao.WatchHistoryDao
import com.pokerlanka.mixtube.data.local.entity.DownloadCollectionEntity
import com.pokerlanka.mixtube.data.local.entity.DownloadCollectionItemEntity
import com.pokerlanka.mixtube.data.local.entity.DownloadEntity
import com.pokerlanka.mixtube.data.local.entity.DownloadItemEntity
import com.pokerlanka.mixtube.data.local.entity.HomeFeedCacheEntity
import com.pokerlanka.mixtube.data.local.entity.MusicGraphAlbumEntity
import com.pokerlanka.mixtube.data.local.entity.MusicGraphArtistEntity
import com.pokerlanka.mixtube.data.local.entity.MusicGraphEdgeEntity
import com.pokerlanka.mixtube.data.local.entity.MusicGraphPlaylistEntity
import com.pokerlanka.mixtube.data.local.entity.MusicGraphTrackEntity
import com.pokerlanka.mixtube.data.local.entity.MusicHomeCacheEntity
import com.pokerlanka.mixtube.data.local.entity.MusicHomeChipEntity
import com.pokerlanka.mixtube.data.local.entity.NotificationEntity
import com.pokerlanka.mixtube.data.local.entity.PlaylistEntity
import com.pokerlanka.mixtube.data.local.entity.PlaylistVideoCrossRef
import com.pokerlanka.mixtube.data.local.entity.RecognitionHistoryEntity
import com.pokerlanka.mixtube.data.local.entity.SubscriptionFeedEntity
import com.pokerlanka.mixtube.data.local.entity.SubscriptionGroupEntity
import com.pokerlanka.mixtube.data.local.entity.SyncLogEntity
import com.pokerlanka.mixtube.data.local.entity.SyncPeerEntity
import com.pokerlanka.mixtube.data.local.entity.VideoEntity
import com.pokerlanka.mixtube.data.local.entity.WatchHistoryEntity
import com.pokerlanka.mixtube.data.local.migrations.MIGRATIONS
import com.pokerlanka.mixtube.data.local.migrations.Migration24To25
import com.pokerlanka.mixtube.data.local.migrations.Migration33To34

@Database(
    entities = [
        VideoEntity::class,
        PlaylistEntity::class,
        PlaylistVideoCrossRef::class,
        NotificationEntity::class,
        SubscriptionFeedEntity::class,
        MusicHomeCacheEntity::class,
        MusicHomeChipEntity::class,
        DownloadEntity::class,
        DownloadItemEntity::class,
        WatchHistoryEntity::class,
        HomeFeedCacheEntity::class,
        SubscriptionGroupEntity::class,
        RecognitionHistoryEntity::class,
        SyncLogEntity::class,
        SyncPeerEntity::class,
        MusicGraphTrackEntity::class,
        MusicGraphArtistEntity::class,
        MusicGraphAlbumEntity::class,
        MusicGraphPlaylistEntity::class,
        MusicGraphEdgeEntity::class,
        DownloadCollectionEntity::class,
        DownloadCollectionItemEntity::class,
    ],
    autoMigrations = [
        AutoMigration(from = 24, to = 25, spec = Migration24To25::class),
        AutoMigration(from = 25, to = 26),
        AutoMigration(from = 26, to = 27),
        AutoMigration(from = 27, to = 28),
        AutoMigration(from = 28, to = 29),
        AutoMigration(from = 29, to = 30),
        AutoMigration(from = 30, to = 31),
        AutoMigration(from = 31, to = 32),
        AutoMigration(from = 32, to = 33),
        AutoMigration(from = 33, to = 34, spec = Migration33To34::class),
    ],
    version = 34,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun videoDao(): VideoDao

    abstract fun playlistDao(): PlaylistDao

    abstract fun notificationDao(): NotificationDao

    abstract fun cacheDao(): CacheDao

    abstract fun downloadDao(): DownloadDao

    abstract fun downloadCollectionDao(): DownloadCollectionDao

    abstract fun watchHistoryDao(): WatchHistoryDao

    abstract fun homeFeedCacheDao(): HomeFeedCacheDao

    abstract fun subscriptionGroupDao(): SubscriptionGroupDao

    abstract fun recognitionHistoryDao(): RecognitionHistoryDao

    abstract fun syncLogDao(): SyncLogDao

    abstract fun syncPeerDao(): SyncPeerDao

    abstract fun musicGraphDao(): MusicGraphDao

    companion object {
        private const val NAME = "flow_database"

        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: open(context.applicationContext).also { instance = it }
            }

        private fun open(context: Context): AppDatabase =
            databaseBuilder(context, AppDatabase::class.java, NAME)
                .addMigrations(*MIGRATIONS)
                .fallbackToDestructiveMigration(false)
                .build()
    }
}
