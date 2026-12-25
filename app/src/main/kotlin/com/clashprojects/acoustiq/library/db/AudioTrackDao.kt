package com.clashprojects.acoustiq.library.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Lightweight projection used for diffing unchanged files and preserving play telemetry during rescans. */
data class TrackStamp(
    @ColumnInfo(name = "id") val id: Long,
    @ColumnInfo(name = "date_modified") val dateModified: Long,
    @ColumnInfo(name = "has_lrc_sidecar") val hasLrcSidecar: Boolean,
    @ColumnInfo(name = "sample_rate") val sampleRate: Int = 0,
    @ColumnInfo(name = "bit_depth") val bitDepth: Int = 0,
    @ColumnInfo(name = "is_liked") val isLiked: Boolean = false,
    @ColumnInfo(name = "play_count") val playCount: Int = 0,
    @ColumnInfo(name = "total_listened_ms") val totalListenedMs: Long = 0L,
    @ColumnInfo(name = "skip_count") val skipCount: Int = 0,
    @ColumnInfo(name = "last_played_at_ms") val lastPlayedAtMs: Long = 0L,
    @ColumnInfo(name = "genre") val genre: String = "",
    @ColumnInfo(name = "year") val year: Int = 0,
    @ColumnInfo(name = "audio_md5") val audioMd5: String? = null,
    @ColumnInfo(name = "has_cover") val hasCover: Boolean = false,
    @ColumnInfo(name = "duration_ms") val durationMs: Long = 0L,
)

@Dao
interface AudioTrackDao {

    @Query("SELECT * FROM audio_tracks ORDER BY title COLLATE NOCASE ASC")
    fun observeAllTracks(): Flow<List<AudioTrackEntity>>

    @Query("SELECT * FROM audio_tracks WHERE folder_path = :folderPath ORDER BY disc_number ASC, track_number ASC, title COLLATE NOCASE ASC")
    fun observeTracksByFolder(folderPath: String): Flow<List<AudioTrackEntity>>

    @Query("SELECT * FROM audio_tracks WHERE is_liked = 1 ORDER BY last_played_at_ms DESC, title COLLATE NOCASE ASC")
    fun observeLikedTracks(): Flow<List<AudioTrackEntity>>

    @Query("SELECT * FROM audio_tracks WHERE id = :id")
    suspend fun findById(id: Long): AudioTrackEntity?

    @Query("SELECT * FROM audio_tracks")
    suspend fun getAllTracksOnce(): List<AudioTrackEntity>

    @Query("SELECT id, date_modified, has_lrc_sidecar, sample_rate, bit_depth, is_liked, play_count, total_listened_ms, skip_count, last_played_at_ms, genre, year, audio_md5, has_cover, duration_ms FROM audio_tracks")
    suspend fun getAllTrackStamps(): List<TrackStamp>

    @Query("UPDATE audio_tracks SET duration_ms = :durationMs WHERE id = :trackId AND duration_ms <= 0")
    suspend fun updateDurationIfMissing(trackId: Long, durationMs: Long)

    @Query("UPDATE audio_tracks SET is_liked = :liked WHERE id = :trackId")
    suspend fun setLiked(trackId: Long, liked: Boolean)

    @Query(
        """
        UPDATE audio_tracks
        SET total_listened_ms = total_listened_ms + :deltaMs,
            play_count = play_count + :playIncrement,
            last_played_at_ms = :playedAtMs
        WHERE id = :trackId
        """
    )
    suspend fun recordListenStats(trackId: Long, deltaMs: Long, playIncrement: Int, playedAtMs: Long)

    @Query("UPDATE audio_tracks SET skip_count = skip_count + 1, last_played_at_ms = :playedAtMs WHERE id = :trackId")
    suspend fun recordSkip(trackId: Long, playedAtMs: Long)

    /** Keeps the larger value of each, so restoring a backup twice changes nothing. */
    @Query(
        """
        UPDATE audio_tracks
        SET is_liked = MAX(is_liked, :liked),
            play_count = MAX(play_count, :plays),
            total_listened_ms = MAX(total_listened_ms, :listenedMs),
            skip_count = MAX(skip_count, :skips),
            last_played_at_ms = MAX(last_played_at_ms, :lastPlayedAtMs)
        WHERE id = :trackId
        """
    )
    suspend fun mergeStats(trackId: Long, liked: Boolean, plays: Int, listenedMs: Long, skips: Int, lastPlayedAtMs: Long)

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
