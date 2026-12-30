package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.network.OfflineSaver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineSaverTest {

    @Test
    fun sanitizesUnsafeNamesAndPreservesExtension() {
        assertEquals(
            "Midnight.flac",
            OfflineSaver.sanitizeFileName("../../music/Midnight.flac"),
        )
        assertEquals(
            "Artist_ Track _Live_.mp3",
            OfflineSaver.sanitizeFileName("Artist: Track *Live?.mp3"),
        )
        assertEquals(
            "track.wav",
            OfflineSaver.sanitizeFileName("...wav", fallbackExt = "wav"),
        )
        assertEquals(
            "Audio.flac",
            OfflineSaver.sanitizeFileName("Audio", fallbackExt = "flac"),
        )
    }

    @Test
    fun detectsAlreadySavedFilesCaseInsensitively() {
        val existing = listOf("Midnight.flac" to 25_000_000L, "Song.mp3" to 4_000_000L)
        assertTrue(OfflineSaver.isAlreadySaved("midnight.flac", 25_000_000L, existing))
        assertTrue(OfflineSaver.isAlreadySaved("song.mp3", -1L, existing))
        assertFalse(OfflineSaver.isAlreadySaved("midnight.flac", 30_000_000L, existing))
        assertFalse(OfflineSaver.isAlreadySaved("other.flac", 25_000_000L, existing))
    }

    @Test
    fun resolvesAudioMimeTypes() {
        assertEquals("audio/flac", OfflineSaver.mimeTypeFor("a.flac"))
        assertEquals("audio/mpeg", OfflineSaver.mimeTypeFor("a.mp3"))
        assertEquals("audio/wav", OfflineSaver.mimeTypeFor("a.wav"))
        assertEquals("audio/mp4", OfflineSaver.mimeTypeFor("a.m4a"))
        assertEquals("audio/ogg", OfflineSaver.mimeTypeFor("a.ogg"))
    }
}
