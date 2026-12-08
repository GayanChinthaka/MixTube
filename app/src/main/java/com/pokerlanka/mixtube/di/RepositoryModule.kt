package com.pokerlanka.mixtube.di

import android.content.Context
import com.pokerlanka.mixtube.data.local.PlayerPreferences
import com.pokerlanka.mixtube.data.repository.YouTubeRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {
    @Provides
    @Singleton
    fun provideYouTubeRepository(playerPreferences: PlayerPreferences): YouTubeRepository = YouTubeRepository.getInstance(playerPreferences)

    @Provides
    @Singleton
    fun provideSubscriptionRepository(
        @ApplicationContext context: Context,
    ): com.pokerlanka.mixtube.data.local.SubscriptionRepository =
        com.pokerlanka.mixtube.data.local.SubscriptionRepository
            .getInstance(context)

    @Provides
    @Singleton
    fun provideLikedVideosRepository(
        @ApplicationContext context: Context,
    ): com.pokerlanka.mixtube.data.local.LikedVideosRepository =
        com.pokerlanka.mixtube.data.local.LikedVideosRepository
            .getInstance(context)

    @Provides
    @Singleton
    fun provideViewHistory(
        @ApplicationContext context: Context,
    ): com.pokerlanka.mixtube.data.local.ViewHistory =
        com.pokerlanka.mixtube.data.local.ViewHistory
            .getInstance(context)

    @Provides
    @Singleton
    fun provideHomeFeedCacheRepository(
        @ApplicationContext context: Context,
    ): com.pokerlanka.mixtube.data.local.HomeFeedCacheRepository =
        com.pokerlanka.mixtube.data.local
            .HomeFeedCacheRepository(context)

    // VideoDownloadManager is now @Singleton @Inject — Hilt provides it automatically
    @Provides
    @Singleton
    fun providePlayerPreferences(
        @ApplicationContext context: Context,
    ): com.pokerlanka.mixtube.data.local.PlayerPreferences =
        com.pokerlanka.mixtube.data.local
            .PlayerPreferences(context)

    /**
     * Transitional: [com.pokerlanka.mixtube.data.local.BackupRepository] still builds its own
     * collaborators, so it is provided here rather than injected through its constructor. One
     * instance serves the whole app.
     */
    @Provides
    @Singleton
    fun provideBackupRepository(
        @ApplicationContext context: Context,
    ): com.pokerlanka.mixtube.data.local.BackupRepository =
        com.pokerlanka.mixtube.data.local
            .BackupRepository(context)
}
