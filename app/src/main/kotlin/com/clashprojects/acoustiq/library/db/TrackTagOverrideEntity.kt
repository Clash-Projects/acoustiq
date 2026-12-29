package com.clashprojects.acoustiq.library.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import com.clashprojects.acoustiq.library.AudioTrack
import kotlinx.coroutines.flow.Flow

/**
 * DB-only metadata overrides so rescans never wipe online-filled or guessed blank tags
 * and "Reset to file info" cleanly removes the row. Audio files are never modified.
 */
@Entity(tableName = "track_tag_overrides")
data class TrackTagOverrideEntity(
    @PrimaryKey
    @ColumnInfo(name = "track_id")
    val trackId: Long,
    @ColumnInfo(name = "title")
    val title: String? = null,
    @ColumnInfo(name = "artist")
    val artist: String? = null,
    @ColumnInfo(name = "album")
    val album: String? = null,
    @ColumnInfo(name = "album_artist")
    val albumArtist: String? = null,
    @ColumnInfo(name = "genre")
    val genre: String? = null,
    @ColumnInfo(name = "year")
    val year: Int = 0,
    @ColumnInfo(name = "track_number")
    val trackNumber: Int = 0,
    @ColumnInfo(name = "updated_at_ms")
    val updatedAtMs: Long = 0L,
) {
    val isEmpty: Boolean
        get() = title.isNullOrBlank() &&
            artist.isNullOrBlank() &&
            album.isNullOrBlank() &&
            albumArtist.isNullOrBlank() &&
            genre.isNullOrBlank() &&
            year <= 0 &&
            trackNumber <= 0
}

/** Pure helper applying DB overrides strictly to blank or placeholder fields on [AudioTrack]. */
object TagOverrideMerger {
    fun mergeBlankFieldsOnly(
        track: AudioTrack,
        override: TrackTagOverrideEntity?,
    ): AudioTrack {
        if (override == null || override.isEmpty) return track
        val blankTitle = track.title.isBlank()
        val blankArtist = track.artist.isBlank() || track.artist.equals("Unknown Artist", ignoreCase = true)
        val blankAlbum = track.album.isBlank() || track.album.equals("Unknown Album", ignoreCase = true)
        val blankAlbumArtist = track.albumArtist.isBlank() || track.albumArtist.equals("Unknown Artist", ignoreCase = true)
        val blankGenre = track.genre.isBlank()
        val blankYear = track.year <= 0
        val blankTrackNo = track.trackNumber <= 0

        return track.copy(
            title = if (blankTitle && !override.title.isNullOrBlank()) override.title else track.title,
            artist = if (blankArtist && !override.artist.isNullOrBlank()) override.artist else track.artist,
            album = if (blankAlbum && !override.album.isNullOrBlank()) override.album else track.album,
            albumArtist = if (blankAlbumArtist && !override.albumArtist.isNullOrBlank()) override.albumArtist else track.albumArtist,
            genre = if (blankGenre && !override.genre.isNullOrBlank()) override.genre else track.genre,
            year = if (blankYear && override.year > 0) override.year else track.year,
            trackNumber = if (blankTrackNo && override.trackNumber > 0) override.trackNumber else track.trackNumber,
        )
    }

    /** Builds a merged override row that keeps existing overrides and only fills currently blank fields. */
    fun buildBlankOnlyUpdate(
        track: AudioTrack,
        existing: TrackTagOverrideEntity?,
        newTitle: String? = null,
        newArtist: String? = null,
        newAlbum: String? = null,
        newAlbumArtist: String? = null,
        newGenre: String? = null,
        newYear: Int = 0,
        newTrackNumber: Int = 0,
        nowMs: Long = System.currentTimeMillis(),
    ): TrackTagOverrideEntity? {
        val blankTitle = track.title.isBlank()
        val blankArtist = track.artist.isBlank() || track.artist.equals("Unknown Artist", ignoreCase = true)
        val blankAlbum = track.album.isBlank() || track.album.equals("Unknown Album", ignoreCase = true)
        val blankAlbumArtist = track.albumArtist.isBlank() || track.albumArtist.equals("Unknown Artist", ignoreCase = true)
        val blankGenre = track.genre.isBlank()
        val blankYear = track.year <= 0
        val blankTrackNo = track.trackNumber <= 0

        val candidate = TrackTagOverrideEntity(
            trackId = track.id,
            title = if (blankTitle) existing?.title?.ifBlank { null } ?: newTitle?.trim()?.ifBlank { null } else existing?.title,
            artist = if (blankArtist) existing?.artist?.ifBlank { null } ?: newArtist?.trim()?.ifBlank { null } else existing?.artist,
            album = if (blankAlbum) existing?.album?.ifBlank { null } ?: newAlbum?.trim()?.ifBlank { null } else existing?.album,
            albumArtist = if (blankAlbumArtist) existing?.albumArtist?.ifBlank { null } ?: newAlbumArtist?.trim()?.ifBlank { null } else existing?.albumArtist,
            genre = if (blankGenre) existing?.genre?.ifBlank { null } ?: newGenre?.trim()?.ifBlank { null } else existing?.genre,
            year = if (blankYear) (existing?.year ?: 0).takeIf { it > 0 } ?: newYear.takeIf { it > 0 } ?: 0 else (existing?.year ?: 0),
            trackNumber = if (blankTrackNo) (existing?.trackNumber ?: 0).takeIf { it > 0 } ?: newTrackNumber.takeIf { it > 0 } ?: 0 else (existing?.trackNumber ?: 0),
            updatedAtMs = nowMs,
        )
        return candidate.takeUnless { it.isEmpty }
    }
}

@Dao
interface TrackTagOverrideDao {
    @Query("SELECT * FROM track_tag_overrides")
    fun observeAll(): Flow<List<TrackTagOverrideEntity>>

    @Query("SELECT * FROM track_tag_overrides WHERE track_id = :trackId")
    suspend fun findByTrackId(trackId: Long): TrackTagOverrideEntity?

    @Upsert
    suspend fun upsert(entity: TrackTagOverrideEntity)

    @Query("DELETE FROM track_tag_overrides WHERE track_id = :trackId")
    suspend fun deleteForTrack(trackId: Long)

    @Query("DELETE FROM track_tag_overrides")
    suspend fun clearAll()
}
