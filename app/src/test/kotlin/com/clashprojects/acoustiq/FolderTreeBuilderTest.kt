package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.library.AudioFormat
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.FolderTreeBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderTreeBuilderTest {

    private fun fakeTrack(id: Long, folderPath: String, fileName: String = "track_$id.flac"): AudioTrack =
        AudioTrack(
            id = id,
            uri = "content://media/external/audio/media/$id",
            filePath = "$folderPath/$fileName",
            title = "Track $id",
            artist = "Artist",
            albumArtist = "Artist",
            album = "Album",
            trackNumber = id.toInt(),
            discNumber = 1,
            durationMs = 240_000L,
            sampleRate = 44100,
            bitDepth = 16,
            bitrateKbps = 900,
            format = AudioFormat.FLAC,
            fileSizeBytes = 25_000_000L,
            dateModified = 1_700_000_000L,
            folderPath = folderPath,
            artworkUri = "content://media/external/audio/albumart/$id",
        )

    @Test
    fun testSingleFolderGroup() {
        val tracks = listOf(
            fakeTrack(1L, "/storage/emulated/0/Music/Jazz"),
            fakeTrack(2L, "/storage/emulated/0/Music/Jazz"),
        )

        val folders = FolderTreeBuilder.build(tracks)
        assertEquals(1, folders.size)
        val jazz = folders.first()
        assertEquals("/storage/emulated/0/Music/Jazz", jazz.path)
        assertEquals("Jazz", jazz.displayName)
        assertEquals(2, jazz.trackCount)
        assertEquals(2, jazz.totalTrackCount)
        assertTrue(jazz.subFolders.isEmpty())
    }

    @Test
    fun testNestedFolderTree() {
        val tracks = listOf(
            fakeTrack(1L, "/Music/Jazz"),
            fakeTrack(2L, "/Music/Jazz/Vocal"),
            fakeTrack(3L, "/Music/Jazz/Vocal"),
        )

        val folders = FolderTreeBuilder.build(tracks)
        assertEquals(1, folders.size)
        val jazz = folders.first()
        assertEquals("/Music/Jazz", jazz.path)
        assertEquals(1, jazz.trackCount)
        assertEquals(3, jazz.totalTrackCount)
        assertEquals(1, jazz.subFolders.size)

        val vocal = jazz.subFolders.first()
        assertEquals("/Music/Jazz/Vocal", vocal.path)
        assertEquals("Vocal", vocal.displayName)
        assertEquals(2, vocal.trackCount)
        assertEquals(2, vocal.totalTrackCount)
    }

    @Test
    fun testTrackCountPerFolder() {
        val tracks = (1L..5L).map { id ->
            fakeTrack(id, "/Music/Jazz")
        }

        val folders = FolderTreeBuilder.build(tracks)
        assertEquals(1, folders.size)
        assertEquals(5, folders.first().trackCount)
        assertEquals(5, folders.first().totalTrackCount)
    }

    @Test
    fun testEmptyInput() {
        val folders = FolderTreeBuilder.build(emptyList())
        assertTrue(folders.isEmpty())
    }
}
