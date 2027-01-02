package com.clashprojects.acoustiq.library.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import com.clashprojects.acoustiq.library.AudioTrack
import kotlinx.coroutines.flow.Flow

/** Bitmask flags identifying fields explicitly edited by the user inside AcoustiQ. */
object TagOverrideFields {
    const val TITLE = 1 shl 0
    const val ARTIST = 1 shl 1
    const val ALBUM = 1 shl 2
    const val ALBUM_ARTIST = 1 shl 3
    const val GENRE = 1 shl 4
    const val YEAR = 1 shl 5
    const val TRACK_NUMBER = 1 shl 6
}

/**
 * DB-only metadata overrides so rescans never wipe manual, online-filled, or guessed tags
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
    @ColumnInfo(name = "manual_fields")
    val manualFields: Int = 0,
    @ColumnInfo(name = "updated_at_ms")
    val updatedAtMs: Long = 0L,
) {
    val isEmpty: Boolean
        get() = manualFields == 0 &&
            title.isNullOrBlank() &&
            artist.isNullOrBlank() &&
            album.isNullOrBlank() &&
            albumArtist.isNullOrBlank() &&
            genre.isNullOrBlank() &&
            year <= 0 &&
            trackNumber <= 0

    fun isManual(flag: Int): Boolean = (manualFields and flag) != 0
}

/** Pure helper merging manual edits (always win) and auto-filled overrides (blanks only). */
object TagOverrideMerger {
    fun merge(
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
            title = when {
                override.isManual(TagOverrideFields.TITLE) && !override.title.isNullOrBlank() -> override.title
                blankTitle && !override.title.isNullOrBlank() -> override.title
                else -> track.title
            },
            artist = when {
                override.isManual(TagOverrideFields.ARTIST) -> override.artist.orEmpty()
                blankArtist && !override.artist.isNullOrBlank() -> override.artist
                else -> track.artist
            },
            album = when {
                override.isManual(TagOverrideFields.ALBUM) -> override.album.orEmpty()
                blankAlbum && !override.album.isNullOrBlank() -> override.album
                else -> track.album
            },
            albumArtist = when {
                override.isManual(TagOverrideFields.ALBUM_ARTIST) -> override.albumArtist.orEmpty()
                blankAlbumArtist && !override.albumArtist.isNullOrBlank() -> override.albumArtist
                else -> track.albumArtist
            },
            genre = when {
                override.isManual(TagOverrideFields.GENRE) -> override.genre.orEmpty()
                blankGenre && !override.genre.isNullOrBlank() -> override.genre
                else -> track.genre
            },
            year = when {
                override.isManual(TagOverrideFields.YEAR) -> override.year.coerceAtLeast(0)
                blankYear && override.year > 0 -> override.year
                else -> track.year
            },
            trackNumber = when {
                override.isManual(TagOverrideFields.TRACK_NUMBER) -> override.trackNumber.coerceAtLeast(0)
                blankTrackNo && override.trackNumber > 0 -> override.trackNumber
                else -> track.trackNumber
            },
        )
    }

    fun mergeBlankFieldsOnly(
        track: AudioTrack,
        override: TrackTagOverrideEntity?,
    ): AudioTrack = merge(track, override)

    /** Builds a merged override row that never touches manual fields and only fills currently blank fields. */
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
        val manual = existing?.manualFields ?: 0
        val blankTitle = track.title.isBlank()
        val blankArtist = track.artist.isBlank() || track.artist.equals("Unknown Artist", ignoreCase = true)
        val blankAlbum = track.album.isBlank() || track.album.equals("Unknown Album", ignoreCase = true)
        val blankAlbumArtist = track.albumArtist.isBlank() || track.albumArtist.equals("Unknown Artist", ignoreCase = true)
        val blankGenre = track.genre.isBlank()
        val blankYear = track.year <= 0
        val blankTrackNo = track.trackNumber <= 0

        fun textField(flag: Int, isBlank: Boolean, existingVal: String?, candidate: String?): String? = when {
            (manual and flag) != 0 -> existingVal
            isBlank -> existingVal?.ifBlank { null } ?: candidate?.trim()?.ifBlank { null }
            else -> existingVal
        }

        fun intField(flag: Int, isBlank: Boolean, existingVal: Int, candidate: Int): Int = when {
            (manual and flag) != 0 -> existingVal
            isBlank -> existingVal.takeIf { it > 0 } ?: candidate.takeIf { it > 0 } ?: 0
            else -> existingVal
        }

        val candidate = TrackTagOverrideEntity(
            trackId = track.id,
            title = textField(TagOverrideFields.TITLE, blankTitle, existing?.title, newTitle),
            artist = textField(TagOverrideFields.ARTIST, blankArtist, existing?.artist, newArtist),
            album = textField(TagOverrideFields.ALBUM, blankAlbum, existing?.album, newAlbum),
            albumArtist = textField(TagOverrideFields.ALBUM_ARTIST, blankAlbumArtist, existing?.albumArtist, newAlbumArtist),
            genre = textField(TagOverrideFields.GENRE, blankGenre, existing?.genre, newGenre),
            year = intField(TagOverrideFields.YEAR, blankYear, existing?.year ?: 0, newYear),
            trackNumber = intField(TagOverrideFields.TRACK_NUMBER, blankTrackNo, existing?.trackNumber ?: 0, newTrackNumber),
            manualFields = manual,
            updatedAtMs = nowMs,
        )
        return candidate.takeUnless { it.isEmpty }
    }

    /**
     * Builds a manual override row comparing edited values against [rawTrack].
     * Fields that match the embedded tag drop their manual flag so no-op overrides are not retained.
     */
    fun buildManualUpdate(
        rawTrack: AudioTrack,
        title: String,
        artist: String,
        album: String,
        albumArtist: String,
        genre: String,
        year: Int,
        trackNumber: Int,
        nowMs: Long = System.currentTimeMillis(),
    ): TrackTagOverrideEntity? {
        var mask = 0

        fun diffText(flag: Int, edited: String, raw: String): String? {
            val clean = edited.trim()
            return if (clean == raw.trim()) {
                null
            } else {
                mask = mask or flag
                clean.ifBlank { null }
            }
        }

        fun diffInt(flag: Int, edited: Int, raw: Int): Int {
            val clean = edited.coerceAtLeast(0)
            val cleanRaw = raw.coerceAtLeast(0)
            return if (clean == cleanRaw) {
                0
            } else {
                mask = mask or flag
                clean
            }
        }

        val cleanTitle = title.trim()
        val storedTitle = if (cleanTitle.isEmpty() || cleanTitle == rawTrack.title.trim()) {
            null
        } else {
            mask = mask or TagOverrideFields.TITLE
            cleanTitle
        }

        val candidate = TrackTagOverrideEntity(
            trackId = rawTrack.id,
            title = storedTitle,
            artist = diffText(TagOverrideFields.ARTIST, artist, rawTrack.artist),
            album = diffText(TagOverrideFields.ALBUM, album, rawTrack.album),
            albumArtist = diffText(TagOverrideFields.ALBUM_ARTIST, albumArtist, rawTrack.albumArtist),
            genre = diffText(TagOverrideFields.GENRE, genre, rawTrack.genre),
            year = diffInt(TagOverrideFields.YEAR, year, rawTrack.year),
            trackNumber = diffInt(TagOverrideFields.TRACK_NUMBER, trackNumber, rawTrack.trackNumber),
            manualFields = mask,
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
