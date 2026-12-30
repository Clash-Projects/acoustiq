package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.lyrics.LyricSpeakerRole
import com.clashprojects.acoustiq.lyrics.LyricsDocument
import com.clashprojects.acoustiq.lyrics.LyricsParser
import com.clashprojects.acoustiq.online.LyricsSyncKind
import com.clashprojects.acoustiq.online.OnlineLookupParsers
import com.clashprojects.acoustiq.online.OnlineLyricsMatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineLookupParserTest {

    @Test
    fun itunesCoverParserUpgradesResolutionAndReadsBlankMetadata() {
        val json = """
            {
              "results": [
                {
                  "trackName": "Blue in Green",
                  "artistName": "Miles Davis",
                  "collectionName": "Kind of Blue",
                  "primaryGenreName": "Jazz",
                  "releaseDate": "1959-08-17T07:00:00Z",
                  "trackNumber": 3,
                  "artworkUrl100": "https://is1-ssl.mzstatic.com/image/thumb/Music/abc/100x100bb.jpg"
                }
              ]
            }
        """.trimIndent()

        val match = OnlineLookupParsers.parseItunesCoverResponse(
            jsonBody = json,
            targetTitle = "Blue in Green",
            targetArtist = "Miles Davis",
            targetAlbum = "Kind of Blue",
        )
        assertNotNull(match)
        assertTrue(match!!.imageUrl.contains("/1000x1000bb."))
        assertEquals(1000, match.widthPx)
        assertEquals("Jazz", match.matchedGenre)
        assertEquals(1959, match.matchedYear)
        assertEquals(3, match.matchedTrackNumber)
    }

    @Test
    fun deezerCoverParserPrefersCoverXlAndMatchesArtist() {
        val json = """
            {
              "data": [
                {
                  "title": "Nardis",
                  "artist": { "name": "Bill Evans" },
                  "album": {
                    "title": "Explorations",
                    "cover_xl": "https://cdn.example/xl.jpg",
                    "cover_big": "https://cdn.example/big.jpg"
                  }
                }
              ]
            }
        """.trimIndent()

        val match = OnlineLookupParsers.parseDeezerCoverResponse(
            jsonBody = json,
            targetTitle = "Nardis",
            targetArtist = "Bill Evans",
            targetAlbum = "Explorations",
        )
        assertNotNull(match)
        assertEquals("https://cdn.example/xl.jpg", match!!.imageUrl)
        assertEquals(1000, match.widthPx)
    }

    @Test
    fun lrclibParserPrefersSyncedAndRejectsDurationMismatch() {
        val json = """
            [
              { "duration": 250.0, "syncedLyrics": "[00:01.00]Wrong length", "plainLyrics": "Wrong" },
              { "duration": 180.5, "plainLyrics": "Plain line" },
              { "duration": 180.2, "syncedLyrics": "[00:02.00]Right line" }
            ]
        """.trimIndent()

        val match = OnlineLookupParsers.parseLrclibResponse(json, targetDurationMs = 180_000L)
        assertNotNull(match)
        assertTrue(match!!.synced)
        assertEquals("[00:02.00]Right line", match.text)

        val noMatch = OnlineLookupParsers.parseLrclibResponse(
            jsonBody = """{ "duration": 99.0, "syncedLyrics": "[00:01.00]Too short" }""",
            targetDurationMs = 200_000L,
        )
        assertNull(noMatch)

        val instrumental = OnlineLookupParsers.parseLrclibResponse(
            jsonBody = """{ "duration": 180.0, "instrumental": true, "plainLyrics": "x" }""",
            targetDurationMs = 180_000L,
        )
        assertNull(instrumental)

        val plainOnly = OnlineLookupParsers.parseLrclibResponse(
            jsonBody = """{ "duration": 180.0, "plainLyrics": "Hello world" }""",
            targetDurationMs = 180_000L,
        )
        assertNotNull(plainOnly)
        assertFalse(plainOnly!!.synced)
    }

    @Test
    fun lrclibAllParserReturnsEveryCandidateSortedSyncedFirstThenDelta() {
        val json = """
            [
              { "trackName": "Song", "artistName": "Artist", "albumName": "Plain Alb", "duration": 180.0, "plainLyrics": "Plain one" },
              { "trackName": "Song", "artistName": "Artist", "albumName": "Far Sync", "duration": 192.0, "syncedLyrics": "[00:01.00]Far" },
              { "trackName": "Song", "artistName": "Artist", "albumName": "Close Sync", "duration": 180.4, "syncedLyrics": "[00:01.00]Close" },
              { "trackName": "Song", "artistName": "Artist", "albumName": "Inst", "duration": 180.0, "instrumental": true }
            ]
        """.trimIndent()

        val all = OnlineLookupParsers.parseAllLrclibResponses(json, targetDurationMs = 180_000L)
        assertEquals(3, all.size)
        assertEquals("Close Sync", all[0].albumName)
        assertTrue(all[0].synced)
        // Accurate-length plain lyrics rank ahead of a 12s-off synced mismatch.
        assertEquals("Plain Alb", all[1].albumName)
        assertFalse(all[1].synced)
        assertEquals("Far Sync", all[2].albumName)
        assertTrue(all[2].synced)

        // Best match applies only when multiple results exist and row 0 is within 3s of track length.
        assertTrue(OnlineLookupParsers.isBestLyricsMatch(all, index = 0, targetDurationMs = 180_000L))
        assertFalse(OnlineLookupParsers.isBestLyricsMatch(all, index = 1, targetDurationMs = 180_000L))
        assertFalse(OnlineLookupParsers.isBestLyricsMatch(all.take(1), index = 0, targetDurationMs = 180_000L))
        assertFalse(OnlineLookupParsers.isBestLyricsMatch(all, index = 0, targetDurationMs = 0L))
        assertFalse(OnlineLookupParsers.isBestLyricsMatch(all.drop(1), index = 0, targetDurationMs = 180_000L))
    }

    @Test
    fun wordSyncedApiConvertsLinesWordsAndBgIntoEnhancedLrc() {
        val json = """
            {
              "title": "Wildest Dreams",
              "artist": "Taylor Swift",
              "album": "1989",
              "duration_ms": 220400,
              "lines": [
                {
                  "start": 8410,
                  "end": 10000,
                  "text": "He said",
                  "isBg": false,
                  "words": [
                    { "text": "He ", "start": 8410 },
                    { "text": "said", "start": 8690 }
                  ]
                },
                {
                  "start": 10200,
                  "end": 11500,
                  "text": "ooh yeah",
                  "isBg": true,
                  "words": [
                    { "text": "ooh", "start": 10200, "end": 10700 },
                    { "text": "yeah", "start": 10800 }
                  ]
                }
              ]
            }
        """.trimIndent()

        val match = OnlineLookupParsers.parseWordSyncedApiResponse(
            jsonBody = json,
            targetTitle = "Wildest Dreams",
            targetArtist = "Taylor Swift",
            targetDurationMs = 220_000L,
        )
        assertNotNull(match)
        assertEquals(LyricsSyncKind.WORD, match!!.syncKind)
        assertTrue(match.text.contains("[00:08.41]<00:08.41>He <00:08.69>said<00:10.00>"))
        assertTrue(match.text.contains("[00:10.20][bg:<00:10.20>ooh <00:10.80>yeah<00:11.50>]"))

        // Round-trip directly through AcoustiQ's existing LyricsParser to verify full compatibility.
        val parsed = LyricsParser.parse(match.text) as LyricsDocument.Synced
        assertEquals(2, parsed.lines.size)
        assertEquals(2, parsed.lines[0].words.size)
        assertEquals(8690L, parsed.lines[0].words[0].endMs)
        assertEquals(10000L, parsed.lines[0].words[1].endMs)
        assertEquals(LyricSpeakerRole.BACKGROUND, parsed.lines[1].speaker)
        assertEquals(2, parsed.lines[1].words.size)
        assertEquals(11500L, parsed.lines[1].words[1].endMs)
    }

    @Test
    fun rejectsMessyMatchesAndDeduplicatesPreferringHigherSyncTier() {
        assertTrue(OnlineLookupParsers.isMessyCandidate("Yellow (Official Video)", "Yellow"))
        assertTrue(OnlineLookupParsers.isMessyCandidate("Yellow (128k)", "Yellow"))
        assertTrue(OnlineLookupParsers.isMessyCandidate("Yellow (Cover)", "Yellow"))
        assertFalse(OnlineLookupParsers.isMessyCandidate("Yellow (Cover)", "Yellow (Cover)"))

        val wrongDuration = OnlineLookupParsers.parseWordSyncedApiResponse(
            jsonBody = """
                {
                  "title": "Yellow",
                  "artist": "Coldplay",
                  "duration_ms": 180000,
                  "lines": [{ "start": 1000, "end": 2000, "text": "Look at the stars", "isBg": false }]
                }
            """.trimIndent(),
            targetTitle = "Yellow",
            targetArtist = "Coldplay",
            targetDurationMs = 266_000L,
            maxDurationDeltaSec = 6.0,
        )
        assertNull(wrongDuration)

        val messy = OnlineLookupParsers.parseWordSyncedApiResponse(
            jsonBody = """
                {
                  "title": "Yellow (Official Video)",
                  "artist": "Coldplay",
                  "duration_ms": 266000,
                  "lines": [{ "start": 1000, "end": 2000, "text": "Look at the stars", "isBg": false }]
                }
            """.trimIndent(),
            targetTitle = "Yellow",
            targetArtist = "Coldplay",
            targetDurationMs = 266_000L,
        )
        assertNull(messy)

        val ranked = OnlineLookupParsers.rankAndDedupeLyrics(
            listOf(
                OnlineLyricsMatch("[00:01.00]Look at the stars", true, 0.2, syncKind = LyricsSyncKind.LINE),
                OnlineLyricsMatch("Look at the stars", false, 0.1, syncKind = LyricsSyncKind.PLAIN),
                OnlineLyricsMatch("[00:01.00]<00:01.00>Look <00:01.40>at <00:01.70>the <00:02.00>stars", true, 0.3, syncKind = LyricsSyncKind.WORD),
            ),
        )
        assertEquals(1, ranked.size)
        assertEquals(LyricsSyncKind.WORD, ranked[0].syncKind)
    }

    @Test
    fun readsCamelCaseDurationMsAndRanksAccurateLengthBeforeWordSync() {
        val json = """
            {
              "title": "Yellow",
              "artist": "Coldplay",
              "durationMs": 266200,
              "lines": [{ "start": 1000, "end": 2000, "text": "Look at the stars", "isBg": false }]
            }
        """.trimIndent()
        val match = OnlineLookupParsers.parseWordSyncedApiResponse(
            jsonBody = json,
            targetTitle = "Yellow",
            targetArtist = "Coldplay",
            targetDurationMs = 266_000L,
        )
        assertNotNull(match)
        assertEquals(266.2, match!!.durationSec!!, 0.01)
        assertEquals(0.2, match.deltaSeconds!!, 0.01)

        // Exact-length line-synced beats far-off word-synced.
        val accurateFirst = OnlineLookupParsers.rankAndDedupeLyrics(
            listOf(
                OnlineLyricsMatch("[00:01.00]<00:01.00>Wrong cut", true, 8.0, syncKind = LyricsSyncKind.WORD),
                OnlineLyricsMatch("[00:01.00]Right cut", true, 0.3, syncKind = LyricsSyncKind.LINE),
            ),
        )
        assertEquals(LyricsSyncKind.LINE, accurateFirst[0].syncKind)

        // Plain text must never earn the "Best match" badge.
        val plainResults = listOf(
            OnlineLyricsMatch("Verse one", false, 0.1, syncKind = LyricsSyncKind.PLAIN),
            OnlineLyricsMatch("Verse two", false, 0.2, syncKind = LyricsSyncKind.PLAIN),
        )
        assertFalse(OnlineLookupParsers.isBestLyricsMatch(plainResults, index = 0, targetDurationMs = 200_000L))

        // Solo "Levitating" beats unrequested "(feat. DaBaby)" inside the exact-duration bucket.
        val versionRanked = OnlineLookupParsers.rankAndDedupeLyrics(
            matches = listOf(
                OnlineLyricsMatch("[00:01.00]<00:01.00>Feat", true, 0.8, trackName = "Levitating (feat. DaBaby)", syncKind = LyricsSyncKind.WORD),
                OnlineLyricsMatch("[00:01.00]Solo", true, 1.0, trackName = "Levitating", syncKind = LyricsSyncKind.LINE),
            ),
            targetTitle = "Levitating",
        )
        assertEquals("Levitating", versionRanked[0].trackName)
    }
}
