package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.lyrics.LyricSpeakerRole
import com.clashprojects.acoustiq.lyrics.LyricsDocument
import com.clashprojects.acoustiq.lyrics.LyricsParser
import com.clashprojects.acoustiq.online.LyricsProviderParsers
import com.clashprojects.acoustiq.online.LyricsSyncKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsProviderParsersTest {

    @Test
    fun parsesYouLyPlusSyllabusAndBackgroundFlagsIntoEnhancedLrc() {
        val json = """
            {
              "type": "Word",
              "lyrics": [
                {
                  "time": 9379,
                  "duration": 1200,
                  "text": "If you wanna",
                  "syllabus": [
                    { "time": 9379, "duration": 200, "text": "If " },
                    { "time": 9579, "duration": 220, "text": "you " },
                    { "time": 9799, "duration": 300, "text": "wanna" }
                  ]
                },
                {
                  "time": 10700,
                  "duration": 900,
                  "text": "ooh yeah",
                  "element": { "isBackground": true }
                }
              ]
            }
        """.trimIndent()

        val match = LyricsProviderParsers.parseYouLyPlusResponse(
            jsonBody = json,
            targetTitle = "Levitating",
            targetArtist = "Dua Lipa",
            targetDurationMs = 203_000L,
        )
        assertNotNull(match)
        assertEquals(LyricsSyncKind.WORD, match!!.syncKind)
        assertTrue(match.text.contains("[00:09.38]<00:09.38>If <00:09.58>you <00:09.80>wanna<00:10.10>"))
        assertTrue(match.text.contains("[00:10.70][bg:ooh yeah]"))

        val doc = LyricsParser.parse(match.text) as LyricsDocument.Synced
        assertEquals(2, doc.lines.size)
        assertEquals(3, doc.lines[0].words.size)
        assertEquals(LyricSpeakerRole.BACKGROUND, doc.lines[1].speaker)
    }

    @Test
    fun parsesBetterLyricsTtmlPayloadAndPreservesWordTimingAndBackgroundRole() {
        val json = """
            {
              "ttml": "<tt xmlns=\"http://www.w3.org/ns/ttml\" itunes:timing=\"Word\"><body><div><p begin=\"9.500\" end=\"11.000\"><span begin=\"9.500\" end=\"9.800\">If</span> <span begin=\"9.850\" end=\"10.200\">you</span></p><p begin=\"11.200\" end=\"12.000\" ttm:role=\"x-bg\">ooh</p></div></body></tt>"
            }
        """.trimIndent()

        val match = LyricsProviderParsers.parseBetterLyricsResponse(
            jsonBody = json,
            targetTitle = "Levitating",
            targetArtist = "Dua Lipa",
            targetDurationMs = 203_000L,
        )
        assertNotNull(match)
        assertEquals(LyricsSyncKind.WORD, match!!.syncKind)

        val doc = LyricsParser.parse(match.text) as LyricsDocument.Synced
        assertEquals(2, doc.lines.size)
        assertEquals(2, doc.lines[0].words.size)
        assertEquals(LyricSpeakerRole.BACKGROUND, doc.lines[1].speaker)

        assertNull(
            LyricsProviderParsers.parseBetterLyricsResponse("""{"ttml":""}""", "X", "Y", 100_000L),
        )
    }
}
