package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.library.AudioFormat
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.db.TagOverrideMerger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TagOverrideMergeTest {

    private fun baseTrack() = AudioTrack(
        id = 11L,
        uri = "content://media/11",
        filePath = "/music/song.flac",
        title = "Original Title",
        artist = "Original Artist",
        albumArtist = "",
        album = "Original Album",
        trackNumber = 0,
        discNumber = 1,
        durationMs = 200_000L,
        sampleRate = 96000,
        bitDepth = 24,
        bitrateKbps = 2800,
        format = AudioFormat.FLAC,
        fileSizeBytes = 40_000_000L,
        dateModified = 0L,
        folderPath = "/music",
        genre = "",
        year = 0,
    )

    @Test
    fun onlyFillsBlankFieldsAndNeverOverwritesExistingTags() {
        val track = baseTrack()
        val update = TagOverrideMerger.buildBlankOnlyUpdate(
            track = track,
            existing = null,
            newTitle = "Wrong Title",
            newArtist = "Wrong Artist",
            newAlbum = "Wrong Album",
            newAlbumArtist = "Filled Album Artist",
            newGenre = "Jazz",
            newYear = 1965,
            newTrackNumber = 4,
        )
        assertNotNull(update)
        val merged = TagOverrideMerger.mergeBlankFieldsOnly(track, update)
        assertEquals("Original Title", merged.title)
        assertEquals("Original Artist", merged.artist)
        assertEquals("Original Album", merged.album)
        assertEquals("Filled Album Artist", merged.albumArtist)
        assertEquals("Jazz", merged.genre)
        assertEquals(1965, merged.year)
        assertEquals(4, merged.trackNumber)
    }

    @Test
    fun returnsNullUpdateWhenNothingBlankCanBeFilled() {
        val fullTrack = baseTrack().copy(
            albumArtist = "AA",
            genre = "Rock",
            year = 2020,
            trackNumber = 1,
        )
        val update = TagOverrideMerger.buildBlankOnlyUpdate(
            track = fullTrack,
            existing = null,
            newTitle = "X",
            newArtist = "Y",
            newAlbum = "Z",
            newGenre = "Pop",
            newYear = 1999,
            newTrackNumber = 9,
        )
        assertNull(update)
    }
}
