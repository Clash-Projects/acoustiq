package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.online.OnlineQueryCleaner
import org.junit.Assert.assertEquals
import org.junit.Test

class OnlineQueryCleanerTest {

    @Test
    fun stripsMp3UpsampleAndKeepsMeaningfulSubtitleWithFallback() {
        val candidates = OnlineQueryCleaner.buildCandidates(
            rawTitle = "A Sky Full of Stars (MP3 Upsample)",
            rawArtist = "Coldplay",
        )
        assertEquals(1, candidates.size)
        assertEquals("A Sky Full of Stars", candidates[0].title)
        assertEquals("Coldplay", candidates[0].artist)
    }

    @Test
    fun keepsAcousticFirstAndAddsAllBracketStrippedFallback() {
        val candidates = OnlineQueryCleaner.buildCandidates(
            rawTitle = "Yellow (Acoustic) [FLAC 24-bit]",
            rawArtist = "Coldplay feat. Someone",
        )
        assertEquals(2, candidates.size)
        assertEquals("Yellow (Acoustic)", candidates[0].title)
        assertEquals("Coldplay feat. Someone", candidates[0].artist)
        assertEquals("Yellow", candidates[1].title)
        assertEquals("Coldplay", candidates[1].artist)
    }

    @Test
    fun stripsOfficialVideoAndRemasterTags() {
        val candidates = OnlineQueryCleaner.buildCandidates(
            rawTitle = "Time (Official Audio) (2011 Remastered)",
            rawArtist = "Pink Floyd",
        )
        assertEquals(1, candidates.size)
        assertEquals("Time", candidates[0].title)
    }
}
