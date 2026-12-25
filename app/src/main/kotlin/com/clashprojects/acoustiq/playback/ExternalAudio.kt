package com.clashprojects.acoustiq.playback

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.clashprojects.acoustiq.library.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The library's own entry for a file another app opened, so likes and play counts keep working, or null. */
fun findInLibrary(opened: AudioTrack, fileName: String, library: List<AudioTrack>): AudioTrack? {
    if (opened.fileSizeBytes <= 0L) return null
    return library.firstOrNull {
        it.fileSizeBytes == opened.fileSizeBytes && it.filePath.substringAfterLast('/') == fileName
    }
}

/** Fills in the tags of a file that is not in the library. */
suspend fun AudioTrack.withTagsFrom(context: Context, uri: Uri): AudioTrack = withContext(Dispatchers.IO) {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, uri)
        fun tag(key: Int) = retriever.extractMetadata(key)?.trim()?.takeIf { it.isNotEmpty() }
        copy(
            title = tag(MediaMetadataRetriever.METADATA_KEY_TITLE) ?: title,
            artist = tag(MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: "Unknown Artist",
            album = tag(MediaMetadataRetriever.METADATA_KEY_ALBUM) ?: "Unknown Album",
            durationMs = tag(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L,
            hasCover = retriever.embeddedPicture != null,
        )
    } catch (_: RuntimeException) {
        // The retriever throws this for formats it cannot read. The player may still know them.
        this@withTagsFrom
    } finally {
        runCatching { retriever.release() }
    }
}
