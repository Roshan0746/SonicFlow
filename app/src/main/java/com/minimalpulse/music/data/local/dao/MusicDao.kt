package com.minimalpulse.music.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.minimalpulse.music.data.local.entity.RecentSearchEntity
import com.minimalpulse.music.data.local.entity.TrackEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MusicDao {

    @Query("SELECT * FROM tracks ORDER BY title COLLATE NOCASE ASC")
    fun observeAllTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE downloadStatus = 'DOWNLOADED' AND source = 'ONLINE' ORDER BY updatedAtMs DESC")
    fun observeDownloadedTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE source = 'LOCAL' ORDER BY title COLLATE NOCASE ASC")
    fun observeLocalTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE id = :trackId LIMIT 1")
    suspend fun getTrackById(trackId: String): TrackEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTracks(tracks: List<TrackEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTrack(track: TrackEntity)

    @Query(
        """
        UPDATE tracks
        SET album = COALESCE(:newAlbum, album),
            artworkUrl = COALESCE(:newArtworkUrl, artworkUrl),
            updatedAtMs = :updatedAtMs
        WHERE id = :trackId
        """
    )
    suspend fun updateTrackMetadataById(
        trackId: String,
        newAlbum: String?,
        newArtworkUrl: String?,
        updatedAtMs: Long
    )

    @Query(
        """
        UPDATE tracks
        SET downloadStatus = :status,
            downloadProgress = :progress,
            localPath = COALESCE(:localPath, localPath),
            updatedAtMs = :updatedAtMs
        WHERE id = :trackId
        """
    )
    suspend fun updateDownloadState(
        trackId: String,
        status: String,
        progress: Float,
        localPath: String? = null,
        updatedAtMs: Long = System.currentTimeMillis()
    )

    @Query("UPDATE tracks SET downloadStatus = 'NOT_DOWNLOADED', downloadProgress = 0.0, updatedAtMs = :updatedAtMs WHERE downloadStatus = 'FAILED'")
    suspend fun clearFailedDownloadStatuses(updatedAtMs: Long = System.currentTimeMillis())

    @Query("DELETE FROM tracks WHERE id = :trackId")
    suspend fun deleteTrackById(trackId: String)

    @Query("DELETE FROM tracks WHERE source = 'LOCAL' AND id NOT IN (:validIds)")
    suspend fun pruneRemovedLocalTracks(validIds: List<String>)

    @Query("SELECT * FROM recent_searches ORDER BY searchedAtMs DESC LIMIT 12")
    fun observeRecentSearches(): Flow<List<RecentSearchEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveRecentSearch(entity: RecentSearchEntity)

    @Query("DELETE FROM recent_searches WHERE query = :query")
    suspend fun deleteRecentSearch(query: String)

    @Query("DELETE FROM recent_searches")
    suspend fun clearRecentSearches()
}
