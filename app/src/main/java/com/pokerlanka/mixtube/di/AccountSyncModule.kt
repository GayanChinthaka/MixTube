package com.pokerlanka.mixtube.di

import com.pokerlanka.mixtube.data.account.AndroidSyncNetworkState
import com.pokerlanka.mixtube.data.account.DefaultYouTubeSyncGateway
import com.pokerlanka.mixtube.data.account.SyncNetworkState
import com.pokerlanka.mixtube.data.account.YouTubeSyncGateway
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
interface AccountSyncModule {
    @Binds
    @Singleton
    fun bindYouTubeSyncGateway(impl: DefaultYouTubeSyncGateway): YouTubeSyncGateway

    @Binds
    @Singleton
    fun bindSyncNetworkState(impl: AndroidSyncNetworkState): SyncNetworkState
}
