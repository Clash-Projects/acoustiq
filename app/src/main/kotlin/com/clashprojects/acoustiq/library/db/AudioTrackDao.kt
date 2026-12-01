package com.clashprojects.acoustiq.library.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Lightweight projection used for diffing unchanged files during MediaStore rescans. */
data class TrackStamp(
    @ColumnInfo(name = "id") val id: Long,
    @ColumnInfo(name = "date_modified") val dateModified: Long,
    @ColumnInfo(name = "has_lrc_sidecar") val hasLrcSidecar: Boolean,
)

@Dao
interface AudioTrackDao {

    @Query("SELECT * FROM audio_tracks ORDER BY title COLLATE NOCASE ASC")
    fun observeAllTracks(): Flow<List<AudioTrackEntity>>

    @Query("SELECT * FROM audio_tracks WHERE folder_path = :folderPath ORDER BY disc_number ASC, track_number ASC, title COLLATE NOCASE ASC")
    fun observeTracksByFolder(folderPath: String): Flow<List<AudioTrackEntity>>

    @Query("SELECT * FROM audio_tracks")
    suspend fun getAllTracksOnce(): List<AudioTrackEntity>

    @Query("SELECT id, date_modified, has_lrc_sidecar FROM audio_tracks")
    suspend fun getAllTrackStamps(): List<TrackStamp>

    @Query("SELECT id FROM audio_tracks")
    suspend fun getAllIds(): List<Long>

    /** Uses SQLite ON CONFLICT DO UPDATE so playlist_tracks foreign keys are preserved across rescans. */
    @Upsert
    suspend fun upsertAll(tracks: List<AudioTrackEntity>)

    @Query("DELETE FROM audio_tracks WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("SELECT COUNT(*) FROM audio_tracks")
    suspend fun countTracks(): Int
}
