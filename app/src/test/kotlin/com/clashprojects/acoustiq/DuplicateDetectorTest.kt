package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.forensics.DuplicateDetector
import com.clashprojects.acoustiq.forensics.FlacInfo
import com.clashprojects.acoustiq.forensics.ForensicStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DuplicateDetectorTest {

    private fun fakeFlac(
        path: String,
        title: String = "So What",
        artist: String = "Miles Davis",
        durationSec: Double = 544.0,
        sampleRate: Int = 44100,
        bitDepth: Int = 16,
        bitrateKbps: Int = 900,
        fileSizeMb: Float = 35.0f,
        score: Int = 95,
        status: ForensicStatus = ForensicStatus.GENUINE,
        hasLyrics: Boolean = false,
        hasCover: Boolean = true,
        audioMd5: String? = null,
    ): FlacInfo = FlacInfo(
        filePath = path,
        fileName = path.substringAfterLast('/'),
        fileSizeMb = fileSizeMb,
        title = title,
        artist = artist,
        album = "Kind of Blue",
        sampleRate = sampleRate,
        bitDepth = bitDepth,
        channels = 2,
        durationSec = durationSec,
        durationStr = "9m 04s",
        bitrateKbps = bitrateKbps,
        hasCover = hasCover,
        cutoffKhz = 22.0,
        maxKhz = 22.05,
        slopeDropDb = 6.0,
        score = score,
        verdict = "Test",
        status = status,
        isFake24 = false,
        hasLyrics = hasLyrics,
        audioMd5 = audioMd5,
    )

    @Test
    fun testMd5ExactMatchGrouping() {
        val md5 = "11223344556677889900aabbccddeeff"
        val smaller = fakeFlac("/Music/A/track.flac", fileSizeMb = 28.0f, audioMd5 = md5)
        val larger = fakeFlac("/Music/B/track_copy.flac", fileSizeMb = 34.0f, audioMd5 = md5)

        val groups = DuplicateDetector.findDuplicates(listOf(smaller, larger))
        assertEquals(1, groups.size)
        assertTrue(groups.first().isMd5Identical)
        assertEquals(smaller.filePath, groups.first().acoustiqPickPath)
        assertEquals(34.0f, groups.first().wastedMb, 0.01f)
    }

    @Test
    fun testNormalizeStripsOfficialVideo() {
        assertEquals("song title", DuplicateDetector.normalize("Song Title (Official Video)"))
        assertEquals("song title", DuplicateDetector.normalize("Song Title [Remastered] feat. Guest"))
    }

    @Test
    fun testMetadataGroupingWithDurationTolerance() {
        val studioA = fakeFlac("/Music/1.flac", durationSec = 210.0)
        val studioB = fakeFlac("/Music/2.flac", durationSec = 213.0) // 3s diff -> same cluster
        val liveMix = fakeFlac("/Music/3_live.flac", durationSec = 219.0) // 6s / 9s diff -> separate

        val groups = DuplicateDetector.findDuplicates(listOf(studioA, studioB, liveMix))
        assertEquals(1, groups.size)
        assertEquals(2, groups.first().items.size)
        assertTrue(groups.first().items.none { it.info.filePath == liveMix.filePath })
    }

    @Test
    fun testPickSelectsGenuineOverFake() {
        val genuine = fakeFlac(
            path = "/Music/genuine.flac",
            score = 94,
            status = ForensicStatus.GENUINE,
            fileSizeMb = 38.0f,
        )
        val fake = fakeFlac(
            path = "/Music/upscale.flac",
            score = 22,
            status = ForensicStatus.FAKE,
            fileSizeMb = 22.0f,
        )

        val groups = DuplicateDetector.findDuplicates(listOf(fake, genuine))
        assertEquals(1, groups.size)
        assertEquals(genuine.filePath, groups.first().acoustiqPickPath)
    }

    @Test
    fun testPickSelectsLyricsWinner() {
        val noLyrics = fakeFlac("/Music/plain.flac", hasLyrics = false, hasCover = true)
        val withLyrics = fakeFlac("/Music/synced.flac", hasLyrics = true, hasCover = true)

        val groups = DuplicateDetector.findDuplicates(listOf(noLyrics, withLyrics))
        assertEquals(1, groups.size)
        assertEquals(withLyrics.filePath, groups.first().acoustiqPickPath)
    }

    @Test
    fun testNoFalsePositiveDifferentArtist() {
        val a = fakeFlac("/Music/a.flac", title = "Intro", artist = "Artist One")
        val b = fakeFlac("/Music/b.flac", title = "Intro", artist = "Artist Two")

        val groups = DuplicateDetector.findDuplicates(listOf(a, b))
        assertTrue(groups.isEmpty())
    }
}
