package com.clashprojects.acoustiq.library

import android.net.Uri

/**
 * Canonical track representation shared across Library, Playback, and Inspect layers.
 *
 * Uses [String] URIs so domain logic ([FolderTreeBuilder], [PlaylistRepository]) stays
 * pure Kotlin and unit-testable on the JVM without Robolectric stubs.
 */
data class AudioTrack(
    val id: Long,
    val uri: String,
    val filePath: String,
    val title: String,
    val artist: String,
    val albumArtist: String,
    val album: String,
    val trackNumber: Int,
    val discNumber: Int,
    val durationMs: Long,
    val sampleRate: Int,
    val bitDepth: Int,
    val bitrateKbps: Int,
    val format: AudioFormat,
    val fileSizeBytes: Long,
    val dateModified: Long,
    val folderPath: String,
    val albumId: Long = 0L,
    val artworkUri: String? = null,
    val hasCover: Boolean = false,
    val hasLrcSidecar: Boolean = false,
    val lrcPath: String? = null,
    val audioMd5: String? = null,
    val isLiked: Boolean = false,
    val playCount: Int = 0,
    val totalListenedMs: Long = 0L,
    val skipCount: Int = 0,
    val lastPlayedAtMs: Long = 0L,
    val genre: String = "",
    val year: Int = 0,
) {
    /** Android [Uri] for content resolution and Media3 playback. */
    val contentUri: Uri
        get() = Uri.parse(uri)

    /** Effective grouping artist (`AlbumArtist` when present, falling back to `Artist`). */
    val effectiveAlbumArtist: String
        get() = albumArtist.ifBlank { artist }.ifBlank { "Unknown Artist" }
}
