package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.network.NetworkCoverExtractor
import com.clashprojects.acoustiq.network.NetworkSharePaths
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream

class NetworkPolishTest {

    @Test
    fun formatsTitlesAndShortOriginTags() {
        assertEquals(
            "Aditya Rikhari - Samjho Na",
            NetworkSharePaths.displayTitleWithoutExtension("Aditya Rikhari - Samjho Na.flac"),
        )
        assertEquals(
            "Track.Name.2026",
            NetworkSharePaths.displayTitleWithoutExtension("Track.Name.2026.mp3"),
        )
        assertEquals(
            "Folder.With.Dots",
            NetworkSharePaths.displayTitleWithoutExtension("Folder.With.Dots"),
        )
        assertEquals("WebDAV", NetworkSharePaths.shortOriginTag("Network (WebDAV)"))
        assertEquals("SMB", NetworkSharePaths.shortOriginTag("Network (SMB)"))
        assertNull(NetworkSharePaths.shortOriginTag(null))
        assertEquals(true, NetworkSharePaths.isTemporaryTrackId(-1L))
        assertEquals(false, NetworkSharePaths.isTemporaryTrackId(0L))
        assertEquals(false, NetworkSharePaths.isTemporaryTrackId(42L))
    }

    @Test
    fun extractsEmbeddedCoverFromFlacPrefix() {
        val fakeImage = ByteArray(200) { (it % 127).toByte() }
        val mime = "image/jpeg".toByteArray(Charsets.ISO_8859_1)
        val picBlock = ByteArrayOutputStream().apply {
            writeU32BE(3) // front cover
            writeU32BE(mime.size)
            write(mime)
            writeU32BE(0) // empty description
            writeU32BE(500)
            writeU32BE(500)
            writeU32BE(24)
            writeU32BE(0)
            writeU32BE(fakeImage.size)
            write(fakeImage)
        }.toByteArray()

        val flacPrefix = ByteArrayOutputStream().apply {
            write("fLaC".toByteArray(Charsets.ISO_8859_1))
            write(0x86) // last block + type 6 (PICTURE)
            write((picBlock.size shr 16) and 0xFF)
            write((picBlock.size shr 8) and 0xFF)
            write(picBlock.size and 0xFF)
            write(picBlock)
        }.toByteArray()

        assertArrayEquals(fakeImage, NetworkCoverExtractor.extractEmbeddedCover(flacPrefix))
    }

    @Test
    fun extractsEmbeddedCoverFromId3v2Prefix() {
        val fakeImage = ByteArray(180) { ((it * 3) % 127).toByte() }
        val apicPayload = ByteArrayOutputStream().apply {
            write(0) // ISO-8859-1 encoding
            write("image/png".toByteArray(Charsets.ISO_8859_1))
            write(0) // null terminator
            write(3) // front cover
            write(0) // empty description terminator
            write(fakeImage)
        }.toByteArray()

        val tagSize = 10 + apicPayload.size
        val mp3Prefix = ByteArrayOutputStream().apply {
            write("ID3".toByteArray(Charsets.ISO_8859_1))
            write(3) // v2.3
            write(0)
            write(0)
            writeSyncSafe(tagSize)
            write("APIC".toByteArray(Charsets.ISO_8859_1))
            writeU32BE(apicPayload.size)
            write(0)
            write(0)
            write(apicPayload)
        }.toByteArray()

        assertArrayEquals(fakeImage, NetworkCoverExtractor.extractEmbeddedCover(mp3Prefix))
    }

    private fun ByteArrayOutputStream.writeU32BE(v: Int) {
        write((v ushr 24) and 0xFF)
        write((v ushr 16) and 0xFF)
        write((v ushr 8) and 0xFF)
        write(v and 0xFF)
    }

    private fun ByteArrayOutputStream.writeSyncSafe(v: Int) {
        write((v ushr 21) and 0x7F)
        write((v ushr 14) and 0x7F)
        write((v ushr 7) and 0x7F)
        write(v and 0x7F)
    }
}
