package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.library.AudioFormat
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.online.FilenameTagGuesser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FilenameTagGuesserTest {

    @Test
    fun parsesArtistAlbumTrackNumberAndTitle() {
        val guessed = FilenameTagGuesser.guessFromPath("/storage/emulated/0/Music/Miles Davis/Kind of Blue (1959)/03 - Blue_in_Green.flac")
        assertEquals("Miles Davis", guessed.artist)
        assertEquals("Kind of Blue", guessed.album)
        assertEquals(3, guessed.trackNumber)
        assertEquals("Blue in Green", guessed.title)
    }

    @Test
    fun parsesDiscPrefixAndArtistDashTitleInGenericFolder() {
        val guessed = FilenameTagGuesser.guessFromPath("/storage/emulated/0/Downloads/1-04. Bill Evans - Peace Piece.mp3")
        assertEquals("Bill Evans", guessed.artist)
        assertEquals("Peace Piece", guessed.title)
        assertEquals(4, guessed.trackNumber)
        assertNull(guessed.album)
    }

    @Test
    fun neverSuggestsOverwritingExistingTags() {
        val track = AudioTrack(
            id = 7L,
            uri = "content://media/7",
            filePath = "/storage/emulated/0/Music/Artist/Album/02 - Track Name.flac",
            title = "Real Title",
            artist = "Real Artist",
            albumArtist = "",
            album = "",
            trackNumber = 0,
            discNumber = 1,
            durationMs = 100_000L,
            sampleRate = 44100,
            bitDepth = 16,
            bitrateKbps = 900,
            format = AudioFormat.FLAC,
            fileSizeBytes = 10_000_000L,
            dateModified = 0L,
            folderPath = "/storage/emulated/0/Music/Artist/Album",
        )
        val guessed = FilenameTagGuesser.guessForTrack(track)
        assertNull(guessed.title)
        assertNull(guessed.artist)
        assertEquals("Album", guessed.album)
        assertEquals(2, guessed.trackNumber)
    }
}
