package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.library.AudioFormat
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.db.TagOverrideFields
import com.clashprojects.acoustiq.library.db.TagOverrideMerger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test
    fun manualEditOverridesEmbeddedTagsAndAutoFillNeverOverwritesIt() {
        val raw = baseTrack().copy(genre = "Pop", year = 2001)
        val manual = TagOverrideMerger.buildManualUpdate(
            rawTrack = raw,
            title = "Edited Title",
            artist = "Original Artist",
            album = "Edited Album",
            albumArtist = "",
            genre = "Rock",
            year = 2022,
            trackNumber = 0,
        )
        assertNotNull(manual)
        assertTrue(manual!!.isManual(TagOverrideFields.TITLE))
        assertTrue(manual.isManual(TagOverrideFields.ALBUM))
        assertTrue(manual.isManual(TagOverrideFields.GENRE))
        assertTrue(manual.isManual(TagOverrideFields.YEAR))

        // Auto-fill tries to overwrite manual fields and fill blank albumArtist & trackNumber.
        val afterAutoFill = TagOverrideMerger.buildBlankOnlyUpdate(
            track = raw,
            existing = manual,
            newTitle = "Auto Title",
            newAlbum = "Auto Album",
            newAlbumArtist = "Auto Album Artist",
            newGenre = "Auto Genre",
            newYear = 1999,
            newTrackNumber = 7,
        )
        assertNotNull(afterAutoFill)
        val merged = TagOverrideMerger.merge(raw, afterAutoFill)
        assertEquals("Edited Title", merged.title)
        assertEquals("Edited Album", merged.album)
        assertEquals("Rock", merged.genre)
        assertEquals(2022, merged.year)
        assertEquals("Auto Album Artist", merged.albumArtist)
        assertEquals(7, merged.trackNumber)
    }

    @Test
    fun clearingManualFieldOverridesEmbeddedTagAndMatchingRawDropsRow() {
        val raw = baseTrack().copy(genre = "Pop")
        val cleared = TagOverrideMerger.buildManualUpdate(
            rawTrack = raw,
            title = raw.title,
            artist = raw.artist,
            album = raw.album,
            albumArtist = raw.albumArtist,
            genre = "",
            year = raw.year,
            trackNumber = raw.trackNumber,
        )
        assertNotNull(cleared)
        assertTrue(cleared!!.isManual(TagOverrideFields.GENRE))
        assertEquals("", TagOverrideMerger.merge(raw, cleared).genre)

        val noOp = TagOverrideMerger.buildManualUpdate(
            rawTrack = raw,
            title = raw.title,
            artist = raw.artist,
            album = raw.album,
            albumArtist = raw.albumArtist,
            genre = raw.genre,
            year = raw.year,
            trackNumber = raw.trackNumber,
        )
        assertNull(noOp)
    }
}
