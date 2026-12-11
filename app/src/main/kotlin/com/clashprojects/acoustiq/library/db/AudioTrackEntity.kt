package com.clashprojects.acoustiq.library.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.clashprojects.acoustiq.library.AudioFormat
import com.clashprojects.acoustiq.library.AudioTrack

/**
 * Room table backing indexed local audio tracks.
 */
@Entity(
    tableName = "audio_tracks",
    indices = [
        Index(value = ["folder_path"]),
        Index(value = ["date_modified"]),
        Index(value = ["album"]),
    ],
)
data class AudioTrackEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: Long,
    @ColumnInfo(name = "uri")
    val uri: String,
    @ColumnInfo(name = "file_path")
    val filePath: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "artist")
    val artist: String,
    @ColumnInfo(name = "album_artist")
    val albumArtist: String,
    @ColumnInfo(name = "album")
    val album: String,
    @ColumnInfo(name = "track_number")
    val trackNumber: Int,
    @ColumnInfo(name = "disc_number")
    val discNumber: Int,
    @ColumnInfo(name = "duration_ms")
    val durationMs: Long,
    @ColumnInfo(name = "sample_rate")
    val sampleRate: Int,
    @ColumnInfo(name = "bit_depth")
    val bitDepth: Int,
    @ColumnInfo(name = "bitrate_kbps")
    val bitrateKbps: Int,
    @ColumnInfo(name = "format")
    val format: String,
    @ColumnInfo(name = "file_size_bytes")
    val fileSizeBytes: Long,
    @ColumnInfo(name = "date_modified")
    val dateModified: Long,
    @ColumnInfo(name = "folder_path")
    val folderPath: String,
    @ColumnInfo(name = "album_id")
    val albumId: Long,
    @ColumnInfo(name = "artwork_uri")
    val artworkUri: String?,
    @ColumnInfo(name = "has_cover")
    val hasCover: Boolean,
    @ColumnInfo(name = "has_lrc_sidecar")
    val hasLrcSidecar: Boolean,
    @ColumnInfo(name = "lrc_path")
    val lrcPath: String?,
    @ColumnInfo(name = "audio_md5")
    val audioMd5: String?,
    @ColumnInfo(name = "date_indexed")
    val dateIndexed: Long,
    @ColumnInfo(name = "is_liked")
    val isLiked: Boolean = false,
    @ColumnInfo(name = "play_count")
    val playCount: Int = 0,
    @ColumnInfo(name = "total_listened_ms")
    val totalListenedMs: Long = 0L,
    @ColumnInfo(name = "skip_count")
    val skipCount: Int = 0,
    @ColumnInfo(name = "last_played_at_ms")
    val lastPlayedAtMs: Long = 0L,
    @ColumnInfo(name = "genre")
    val genre: String = "",
    @ColumnInfo(name = "year")
    val year: Int = 0,
) {
    fun toDomain(): AudioTrack = AudioTrack(
        id = id,
        uri = uri,
        filePath = filePath,
        title = title,
        artist = artist,
        albumArtist = albumArtist,
        album = album,
        trackNumber = trackNumber,
        discNumber = discNumber,
        durationMs = durationMs,
        sampleRate = sampleRate,
        bitDepth = bitDepth,
        bitrateKbps = bitrateKbps,
        format = AudioFormat.entries.firstOrNull { it.name == format } ?: AudioFormat.OTHER,
        fileSizeBytes = fileSizeBytes,
        dateModified = dateModified,
        folderPath = folderPath,
        albumId = albumId,
        artworkUri = artworkUri,
        hasCover = hasCover,
        hasLrcSidecar = hasLrcSidecar,
        lrcPath = lrcPath,
        audioMd5 = audioMd5,
        isLiked = isLiked,
        playCount = playCount,
        totalListenedMs = totalListenedMs,
        skipCount = skipCount,
        lastPlayedAtMs = lastPlayedAtMs,
        genre = genre,
        year = year,
    )

    companion object {
        fun fromDomain(track: AudioTrack, indexedAtSeconds: Long): AudioTrackEntity = AudioTrackEntity(
            id = track.id,
            uri = track.uri,
            filePath = track.filePath,
            title = track.title,
            artist = track.artist,
            albumArtist = track.albumArtist,
            album = track.album,
            trackNumber = track.trackNumber,
            discNumber = track.discNumber,
            durationMs = track.durationMs,
            sampleRate = track.sampleRate,
            bitDepth = track.bitDepth,
            bitrateKbps = track.bitrateKbps,
            format = track.format.name,
            fileSizeBytes = track.fileSizeBytes,
            dateModified = track.dateModified,
            folderPath = track.folderPath,
            albumId = track.albumId,
            artworkUri = track.artworkUri,
            hasCover = track.hasCover,
            hasLrcSidecar = track.hasLrcSidecar,
            lrcPath = track.lrcPath,
            audioMd5 = track.audioMd5,
            dateIndexed = indexedAtSeconds,
            isLiked = track.isLiked,
            playCount = track.playCount,
            totalListenedMs = track.totalListenedMs,
            skipCount = track.skipCount,
            lastPlayedAtMs = track.lastPlayedAtMs,
            genre = track.genre,
            year = track.year,
        )
    }
}
