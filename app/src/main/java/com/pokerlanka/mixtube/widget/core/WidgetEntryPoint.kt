package com.pokerlanka.mixtube.widget.core

import android.content.Context
import com.pokerlanka.mixtube.widget.core.refresh.WidgetContentSync
import com.pokerlanka.mixtube.widget.downloads.DownloadsSource
import com.pokerlanka.mixtube.widget.playlist.PlaylistWidgetSource
import com.pokerlanka.mixtube.widget.recent.RecentlyPlayedSource
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * Glance widgets can't use constructor injection (the framework instantiates them),
 * so Hilt singletons are reached through this entry point.
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun recentlyPlayedSource(): RecentlyPlayedSource

    fun downloadsSource(): DownloadsSource

    fun playlistWidgetSource(): PlaylistWidgetSource

    fun widgetContentSync(): WidgetContentSync
}

fun widgetEntryPoint(context: Context): WidgetEntryPoint =
    EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java)
