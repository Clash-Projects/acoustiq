package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.library.M3uParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class M3uParserTest {

    @Test
    fun testExtInfTitleParsing() {
        val content = """
            #EXTM3U
            #EXTINF:300,Miles Davis - So What
            /storage/emulated/0/Music/Jazz/So What.flac
        """.trimIndent()

        val entries = M3uParser.parse(content, baseDir = "/storage/emulated/0/Playlists")
        assertEquals(1, entries.size)
        assertEquals(300, entries.first().durationSec)
        assertEquals("Miles Davis - So What", entries.first().title)
        assertEquals("/storage/emulated/0/Music/Jazz/So What.flac", entries.first().resolvedPath)
    }

    @Test
    fun testRelativePathResolution() {
        val content = """
            #EXTM3U
            #EXTINF:245,Coltrane - Blue Train
            ../Jazz/Blue Train.flac
        """.trimIndent()

        val entries = M3uParser.parse(content, baseDir = "/storage/emulated/0/Music/Playlists")
        assertEquals(1, entries.size)
        assertEquals("/storage/emulated/0/Music/Jazz/Blue Train.flac", entries.first().resolvedPath)
    }

    @Test
    fun testAbsolutePathPassthrough() {
        val content = """
            /storage/emulated/0/Music/Lossless/Test.flac
            file:///storage/emulated/0/Music/Lossless/Other.wav
        """.trimIndent()

        val entries = M3uParser.parse(content, baseDir = "/storage/emulated/0/Playlists")
        assertEquals(2, entries.size)
        assertEquals("/storage/emulated/0/Music/Lossless/Test.flac", entries[0].resolvedPath)
        assertEquals("/storage/emulated/0/Music/Lossless/Other.wav", entries[1].resolvedPath)
    }

    @Test
    fun testEmptyPlaylist() {
        assertTrue(M3uParser.parse("", baseDir = "/Music").isEmpty())
        assertTrue(M3uParser.parse("#EXTM3U\n   \n", baseDir = "/Music").isEmpty())
    }
}
