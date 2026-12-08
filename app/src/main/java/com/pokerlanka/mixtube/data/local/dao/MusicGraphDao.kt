package com.pokerlanka.mixtube.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import com.pokerlanka.mixtube.data.local.entity.MusicGraphAlbumEntity
import com.pokerlanka.mixtube.data.local.entity.MusicGraphArtistEntity
import com.pokerlanka.mixtube.data.local.entity.MusicGraphTrackEntity

@Dao
interface MusicGraphDao {
    @Query("SELECT * FROM music_graph_track WHERE videoId = :videoId")
    suspend fun track(videoId: String): MusicGraphTrackEntity?

    @Query("SELECT * FROM music_graph_track WHERE videoId IN (:videoIds)")
    suspend fun tracks(videoIds: List<String>): List<MusicGraphTrackEntity>

    @Query("SELECT * FROM music_graph_artist WHERE browseId = :browseId")
    suspend fun artist(browseId: String): MusicGraphArtistEntity?

    @Query("SELECT * FROM music_graph_artist WHERE browseId IN (:browseIds)")
    suspend fun artists(browseIds: List<String>): List<MusicGraphArtistEntity>

    @Query("SELECT * FROM music_graph_album WHERE browseId IN (:browseIds)")
    suspend fun albums(browseIds: List<String>): List<MusicGraphAlbumEntity>

    @Query("SELECT COUNT(*) FROM music_graph_track")
    suspend fun trackCount(): Int
}
