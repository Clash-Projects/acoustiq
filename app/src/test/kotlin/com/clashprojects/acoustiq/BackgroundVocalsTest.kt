package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.lyrics.LyricSpeakerRole
import com.clashprojects.acoustiq.lyrics.LyricsDocument
import com.clashprojects.acoustiq.lyrics.LyricsParser
import com.clashprojects.acoustiq.ui.components.findInlineParenthesizedRanges
import com.clashprojects.acoustiq.ui.components.formatBackgroundVocalText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgroundVocalsTest {

    @Test
    fun sameTimestampBackgroundVocalIsNotMergedIntoTranslation() {
        val lrc = """
            [00:10.00]<00:10.00>Main <00:11.00>line<00:14.00>
            [00:10.00][bg:<00:10.00>ooh <00:11.00>yeah<00:12.00>]
            [00:19.00]Next verse
        """.trimIndent()

        val doc = LyricsParser.parse(lrc) as LyricsDocument.Synced
        assertEquals(3, doc.lines.size)
        assertNull(doc.lines[0].translation)
        assertEquals(LyricSpeakerRole.PRIMARY, doc.lines[0].speaker)
        assertEquals(LyricSpeakerRole.BACKGROUND, doc.lines[1].speaker)
        assertEquals(2, doc.lines[1].words.size)

        // Both main and background vocal sweep simultaneously at 11.2s.
        assertTrue(doc.isLineActivelySungAt(0, 11_200L))
        assertTrue(doc.isLineActivelySungAt(1, 11_200L))

        // No bogus interlude between 12s (bg end) and 19s? Wait: main ends at 14s, gap 14s..19s = 5s.
        // At 12.5s the main line is still singing, so no interlude may trigger there.
        assertNull(doc.interludeAt(12_500L))
    }

    @Test
    fun wrapsBackgroundVocalTextInParensWithoutDoubleWrapping() {
        assertEquals("(ooh yeah)", formatBackgroundVocalText("ooh yeah"))
        assertEquals("(ooh yeah)", formatBackgroundVocalText("(ooh yeah)"))
        assertEquals("（yeah）", formatBackgroundVocalText("（yeah）"))
        assertEquals("", formatBackgroundVocalText("   "))
    }

    @Test
    fun promotesStandaloneParenthesizedLinesAndFindsInlineBackingSpans() {
        val lrc = """
            [00:10.00]Oh, when I'm like this
            [00:13.00](Hey, hey, hey)
            [00:16.00](हाँ)
            [00:19.00](First) words (Second)
        """.trimIndent()
        val doc = LyricsParser.parse(lrc) as LyricsDocument.Synced
        assertEquals(LyricSpeakerRole.PRIMARY, doc.lines[0].speaker)
        assertEquals(LyricSpeakerRole.BACKGROUND, doc.lines[1].speaker)
        assertEquals(LyricSpeakerRole.BACKGROUND, doc.lines[2].speaker)
        assertEquals(LyricSpeakerRole.PRIMARY, doc.lines[3].speaker)

        val hindiLine = "जब पूछे, \"यहाँ कौन है best?\" (Best)"
        val hindiRanges = findInlineParenthesizedRanges(hindiLine)
        assertEquals(1, hindiRanges.size)
        assertEquals("(Best)", hindiLine.substring(hindiRanges[0]))

        val engLine = "It's me, I guess (me, I guess)"
        val engRanges = findInlineParenthesizedRanges(engLine)
        assertEquals(1, engRanges.size)
        assertEquals("(me, I guess)", engLine.substring(engRanges[0]))
    }
}
