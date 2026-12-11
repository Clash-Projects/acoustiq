package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.lyrics.LyricSpeakerRole
import com.clashprojects.acoustiq.lyrics.LyricsDocument
import com.clashprojects.acoustiq.lyrics.LyricsFormatHint
import com.clashprojects.acoustiq.lyrics.LyricsParser
import com.clashprojects.acoustiq.lyrics.LyricsSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsParserTest {

    @Test
    fun parsesCompressedLrcWithOffsetAndTranslations() {
        val raw = """
            [ti:Sample Song]
            [offset:500]
            [00:10.00][00:25.50]Chorus line
            [00:10.00]Chorus translation
            [00:15.25]Second verse
        """.trimIndent()

        val doc = LyricsParser.parse(raw, source = LyricsSource.SIDECAR_LRC)
        assertTrue(doc is LyricsDocument.Synced)
        val synced = doc as LyricsDocument.Synced
        assertEquals(3, synced.lines.size)
        assertEquals(9_500L, synced.lines[0].startMs)
        assertEquals("Chorus line", synced.lines[0].text)
        assertEquals("Chorus translation", synced.lines[0].translation)
        assertEquals(14_750L, synced.lines[1].startMs)
        assertEquals(25_000L, synced.lines[2].startMs)
        assertEquals(0, synced.activeLineIndexAt(10_000L))
        assertEquals(2, synced.activeLineIndexAt(26_000L))
    }

    @Test
    fun parsesEnhancedLrcWordTimingsAndSpeakers() {
        val raw = """
            [00:05.00] v2: <00:05.00>Hello <00:05.50>world
            [00:07.00] [bg: echo line]
        """.trimIndent()

        val doc = LyricsParser.parse(raw) as LyricsDocument.Synced
        assertEquals(2, doc.lines.size)
        assertEquals(LyricSpeakerRole.SECONDARY, doc.lines[0].speaker)
        assertEquals("Hello world", doc.lines[0].text)
        assertEquals(2, doc.lines[0].words.size)
        assertEquals(5_000L, doc.lines[0].words[0].startMs)
        assertEquals(5_500L, doc.lines[0].words[1].startMs)
        assertEquals(LyricSpeakerRole.BACKGROUND, doc.lines[1].speaker)
        assertEquals("echo line", doc.lines[1].text)
    }

    @Test
    fun parsesSrtSubtitles() {
        val raw = """
            1
            00:00:04,200 --> 00:00:07,800
            First <i>subtitle</i> line

            2
            00:00:08,000 --> 00:00:11,000
            Second line
        """.trimIndent()

        val doc = LyricsParser.parse(raw, source = LyricsSource.SIDECAR_SRT) as LyricsDocument.Synced
        assertEquals(2, doc.lines.size)
        assertEquals(4_200L, doc.lines[0].startMs)
        assertEquals(7_800L, doc.lines[0].endMs)
        assertEquals("First subtitle line", doc.lines[0].text)
    }

    @Test
    fun parsesTtmlWithNestedWordSpans() {
        val raw = """
            <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata">
              <body>
                <div>
                  <p begin="00:00:12.000" end="00:00:15.500" ttm:agent="v2">
                    <span begin="00:00:12.000" end="00:00:13.200">Pure </span>
                    <span begin="00:00:13.200" end="00:00:15.000">audio</span>
                  </p>
                </div>
              </body>
            </tt>
        """.trimIndent()

        val doc = LyricsParser.parse(
            rawText = raw,
            formatHint = LyricsFormatHint.AUTO,
            source = LyricsSource.SIDECAR_TTML,
        ) as LyricsDocument.Synced
        assertEquals(1, doc.lines.size)
        assertEquals(LyricSpeakerRole.SECONDARY, doc.lines[0].speaker)
        assertEquals(2, doc.lines[0].words.size)
        assertEquals(12_000L, doc.lines[0].words[0].startMs)
        assertEquals("Pure", doc.lines[0].words[0].text.trim())
    }

    @Test
    fun fallsBackToUnsyncedForPlainTextOrAllZeroLrc() {
        val plain = LyricsParser.parse("Line one\nLine two")
        assertTrue(plain is LyricsDocument.Unsynced)
        assertEquals(2, (plain as LyricsDocument.Unsynced).lines.size)

        val empty = LyricsParser.parse("   ")
        assertTrue(empty is LyricsDocument.Empty)

        val allZeroLrc = LyricsParser.parse("[00:00.00]Fake line one\n[00:00.00]Fake line two")
        assertTrue(allZeroLrc is LyricsDocument.Unsynced)
    }

    @Test
    fun detectsIntroAndMidTrackInterludesOnlyWhenLineEndIsKnown() {
        // Plain line-synced LRC holds long slow lines until next timestamp without bogus dots
        val plainLongPhrase = """
            [00:08.00]First slow devotional line
            [00:30.00]Next devotional line
        """.trimIndent()
        val syncedPlain = LyricsParser.parse(plainLongPhrase) as LyricsDocument.Synced
        assertEquals(1, syncedPlain.interludes.size)
        assertEquals(-1, syncedPlain.interludes[0].afterLineIndex)
        assertEquals(8_000L, syncedPlain.interludes[0].endMs)
        assertEquals(null, syncedPlain.interludeAt(22_000L))
        assertEquals(0, syncedPlain.activeLineIndexAt(22_000L))

        // Word-synced LRC and explicit blank LRC markers produce genuine mid-track interludes
        val withExplicitBreak = """
            [00:08.00]<00:08.00>First <00:09.00>vocal <00:10.00>line
            [00:30.00]After instrumental solo
            [00:34.00]
            [00:42.00]Final chorus
        """.trimIndent()
        val syncedWithGaps = LyricsParser.parse(withExplicitBreak) as LyricsDocument.Synced
        assertEquals(3, syncedWithGaps.interludes.size)
        assertEquals(-1, syncedWithGaps.interludes[0].afterLineIndex)
        assertEquals(0, syncedWithGaps.interludes[1].afterLineIndex)
        assertEquals(30_000L, syncedWithGaps.interludes[1].endMs)
        assertEquals(1, syncedWithGaps.interludes[2].afterLineIndex)
        assertEquals(34_000L, syncedWithGaps.interludes[2].startMs)
        assertEquals(42_000L, syncedWithGaps.interludes[2].endMs)
        assertEquals(0, syncedWithGaps.interludeAt(22_000L)?.afterLineIndex)
        assertEquals(1, syncedWithGaps.interludeAt(36_000L)?.afterLineIndex)
    }

    @Test
    fun preservesWordTimingsAcrossCompressedMultiTimestampLrc() {
        val raw = """
            [00:10.00][00:30.00]<00:10.00>Shine <00:10.50>bright
            [00:15.00]Verse line
        """.trimIndent()

        val synced = LyricsParser.parse(raw) as LyricsDocument.Synced
        assertEquals(3, synced.lines.size)
        assertEquals(2, synced.lines[0].words.size)
        assertEquals(10_000L, synced.lines[0].words[0].startMs)
        assertEquals(10_500L, synced.lines[0].words[1].startMs)

        assertEquals(2, synced.lines[2].words.size)
        assertEquals(30_000L, synced.lines[2].words[0].startMs)
        assertEquals(30_500L, synced.lines[2].words[1].startMs)
    }

    @Test
    fun supportsOverlappingDuetLineActivity() {
        val raw = """
            [00:05.00]Lead vocal
            [00:07.00]Backing echo
            [00:10.00]Next phrase
        """.trimIndent()

        val synced = LyricsParser.parse(raw) as LyricsDocument.Synced
        assertTrue(synced.isLineActivelySungAt(0, 5_500L))
        assertTrue(synced.isLineActivelySungAt(1, 7_500L))
        assertTrue(!synced.isLineActivelySungAt(0, 10_500L))
    }

    @Test
    fun stripsBogusZeroTimestampsAndMetadataOnUnsyncedFallback() {
        val raw = """
            [ti:Peher]
            [ar:Third Hour]
            [00:00.00]
            [00:00.00]Peher nu peher mai
            [00:00.00]Tere shehar mai
            [Chorus]
            [00:00.00]<00:00.00>Kese gujarenge ye raate (Ooh)
        """.trimIndent()

        val doc = LyricsParser.parse(raw) as LyricsDocument.Unsynced
        assertEquals(
            listOf(
                "Peher nu peher mai",
                "Tere shehar mai",
                "[Chorus]",
                "Kese gujarenge ye raate (Ooh)",
            ),
            doc.lines,
        )
    }
}
