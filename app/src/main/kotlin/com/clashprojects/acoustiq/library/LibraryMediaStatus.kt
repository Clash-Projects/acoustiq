package com.clashprojects.acoustiq.library

import android.content.Context
import com.clashprojects.acoustiq.lyrics.ContainerLyricsReader
import com.clashprojects.acoustiq.online.MediaOverrideStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Lightweight precomputed cover and lyrics presence sets so quick library filters
 * and gap counts run in O(1) per track without touching disk during scrolling.
 */
data class LibraryMediaFlags(
    val coveredIds: Set<Long> = emptySet(),
    val lyricsIds: Set<Long> = emptySet(),
) {
    fun hasCover(track: AudioTrack): Boolean = track.id in coveredIds || !track.artworkUri.isNullOrBlank()
    fun hasLyrics(track: AudioTrack): Boolean = track.id in lyricsIds
}

object LibraryMediaStatus {
    suspend fun scan(
        context: Context,
        tracks: List<AudioTrack>,
    ): LibraryMediaFlags = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val covered = HashSet<Long>(tracks.size)
        val lyrics = HashSet<Long>(tracks.size / 2)
        for (track in tracks) {
            val id = track.id
            if (
                !track.artworkUri.isNullOrBlank() ||
                MediaOverrideStore.hasCustomCover(appContext, id) ||
                MediaOverrideStore.hasOnlineCover(appContext, id)
            ) {
                covered.add(id)
            }
            if (
                MediaOverrideStore.hasCustomLyrics(appContext, id) ||
                MediaOverrideStore.hasOnlineLyrics(appContext, id) ||
                ContainerLyricsReader.hasSidecarFile(track)
            ) {
                lyrics.add(id)
            }
        }
        LibraryMediaFlags(coveredIds = covered, lyricsIds = lyrics)
    }
}
