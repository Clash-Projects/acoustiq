package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.online.OnlineLookupParsers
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
}
