package com.pokerlanka.mixtube.sync2.data

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.SQLiteConnection
import com.pokerlanka.mixtube.sync2.store.LocalStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

private val PRE_LAN_ONLY_VERSIONS = (1..10).toList().toIntArray()

/** One copy per device: the group belongs to the device. */
@Module
@InstallIn(SingletonComponent::class)
object LinkedDatabaseModule {
    @Provides
    @Singleton
    fun provideLinkedDatabase(
        @ApplicationContext context: Context,
    ): LinkedDatabase =
        Room
            .databaseBuilder(context, LinkedDatabase::class.java, "linked_devices")
            .fallbackToDestructiveMigrationOnDowngrade(true)
            // Groups before version 11 lived on a server, a WebDAV folder or had recovery words; none carries over.
            .fallbackToDestructiveMigrationFrom(true, *PRE_LAN_ONLY_VERSIONS)
            .addCallback(ForgetHeldOnReset(store(context)))
            .build()

    @Provides
    @Singleton
    fun provideLocalStore(
        @ApplicationContext context: Context,
        db: LinkedDatabase,
    ): LocalStore = LocalStore(store(context), db.held())

    @Provides
    @Singleton
    fun provideKeptBatches(
        @ApplicationContext context: Context,
        db: LinkedDatabase,
    ): KeptBatches = KeptBatches(File(store(context), "kept"), db.profiles())

    private fun store(context: Context) = File(context.filesDir, "linked_store")
}

/**
 * A database started empty, by an older build finding a newer schema (#1854) or by a group from before
 * version 11, drops what the device held of its old group. Linking again makes fresh keys.
 */
internal class ForgetHeldOnReset(
    private val root: File,
) : RoomDatabase.Callback() {
    override fun onDestructiveMigration(connection: SQLiteConnection) {
        root.deleteRecursively()
    }
}
