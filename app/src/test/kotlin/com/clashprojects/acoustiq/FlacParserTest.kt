package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.forensics.FlacParser
import com.clashprojects.acoustiq.forensics.ForensicStatus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class FlacParserTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun buildStreamInfoBytes(
        sampleRate: Int,
        channels: Int,
        bitDepth: Int,
        totalSamples: Long,
        md5Bytes: ByteArray = ByteArray(16) { (it + 1).toByte() },
    ): ByteArray {
        val data = ByteArray(34)
        // bytes 0..9: min/max block size & frame size (zeroed for synthetic fixture)
        data[10] = ((sampleRate ushr 12) and 0xFF).toByte()
        data[11] = ((sampleRate ushr 4) and 0xFF).toByte()
        val chBits = (channels - 1) and 0x07
        val bdMinus1 = (bitDepth - 1) and 0x1F
        data[12] = (((sampleRate and 0x0F) shl 4) or (chBits shl 1) or ((bdMinus1 ushr 4) and 0x01)).toByte()
        data[13] = (((bdMinus1 and 0x0F) shl 4) or ((totalSamples ushr 32) and 0x0FL).toInt()).toByte()
        data[14] = ((totalSamples ushr 24) and 0xFFL).toByte()
        data[15] = ((totalSamples ushr 16) and 0xFFL).toByte()
        data[16] = ((totalSamples ushr 8) and 0xFFL).toByte()
        data[17] = (totalSamples and 0xFFL).toByte()
        System.arraycopy(md5Bytes, 0, data, 18, 16)
        return data
    }

    private fun buildVorbisCommentBytes(vendor: String, comments: List<String>): ByteArray {
        val vendorBytes = vendor.toByteArray(Charsets.UTF_8)
        val out = ByteArrayOutputStream()
        fun writeLeInt(value: Int) {
            val b = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array()
            out.write(b)
        }
        writeLeInt(vendorBytes.size)
        out.write(vendorBytes)
        writeLeInt(comments.size)
        for (c in comments) {
            val cb = c.toByteArray(Charsets.UTF_8)
            writeLeInt(cb.size)
            out.write(cb)
        }
        return out.toByteArray()
    }

    private fun writeMetadataBlock(out: ByteArrayOutputStream, blockType: Int, isLast: Boolean, payload: ByteArray) {
        val b0 = ((if (isLast) 0x80 else 0x00) or (blockType and 0x7F)).toByte()
        val len = payload.size
        out.write(
            byteArrayOf(
                b0,
                ((len ushr 16) and 0xFF).toByte(),
                ((len ushr 8) and 0xFF).toByte(),
                (len and 0xFF).toByte(),
            )
        )
        out.write(payload)
    }

    @Test
    fun testFlacMagicHeaderDetection() = runBlocking {
        val invalidFile = tempFolder.newFile("not_a_flac.flac")
        invalidFile.writeBytes("ID3\u0003\u0000fake".toByteArray())

        val invalidResult = FlacParser.analyzeFile(invalidFile.absolutePath, deepDsp = false)
        assertNotNull(invalidResult.error)
        assertEquals(ForensicStatus.UNVERIFIED, invalidResult.status)

        val validFile = tempFolder.newFile("valid.flac")
        val out = ByteArrayOutputStream()
        out.write("fLaC".toByteArray(Charsets.US_ASCII))
        writeMetadataBlock(
            out,
            blockType = 0,
            isLast = true,
            payload = buildStreamInfoBytes(sampleRate = 44100, channels = 2, bitDepth = 16, totalSamples = 441000L),
        )
        validFile.writeBytes(out.toByteArray())

        val validResult = FlacParser.analyzeFile(validFile.absolutePath, deepDsp = false)
        assertNull(validResult.error)
        assertEquals(44100, validResult.sampleRate)
    }

    @Test
    fun testStreamInfoBitPacking() {
        val streamInfo = buildStreamInfoBytes(
            sampleRate = 96000,
            channels = 2,
            bitDepth = 24,
            totalSamples = 96000L * 185L,
        )

        val parsed = FlacParser.parseStreamInfoBlock(streamInfo)
        assertNotNull(parsed)
        assertEquals(96000, parsed!!.sampleRate)
        assertEquals(2, parsed.channels)
        assertEquals(24, parsed.bitDepth)
        assertEquals(96000L * 185L, parsed.totalSamples)
    }

    @Test
    fun testVorbisCommentParsing() {
        val payload = buildVorbisCommentBytes(
            vendor = "reference libFLAC 1.4.3",
            comments = listOf(
                "TITLE=So What",
                "ARTIST=Miles Davis",
                "ALBUM=Kind of Blue",
                "ALBUMARTIST=Miles Davis",
                "REPLAYGAIN_TRACK_GAIN=-5.24 dB",
            ),
        )
        val tags = mutableMapOf<String, String>()
        FlacParser.parseVorbisCommentBlock(payload, tags)

        assertEquals("So What", tags["title"])
        assertEquals("Miles Davis", tags["artist"])
        assertEquals("Kind of Blue", tags["album"])
        assertEquals("Miles Davis", tags["albumartist"])
        assertEquals(-5.24, FlacParser.parseReplayGainDb(tags["replaygain_track_gain"])!!, 0.001)
    }

    @Test
    fun testAudioMd5Extraction() {
        val nonZeroMd5 = ByteArray(16) { idx -> (0xA0 + idx).toByte() }
        val parsedNonZero = FlacParser.parseStreamInfoBlock(
            buildStreamInfoBytes(44100, 2, 16, 44100L, nonZeroMd5)
        )
        assertEquals("a0a1a2a3a4a5a6a7a8a9aaabacadaeaf", parsedNonZero?.audioMd5)

        val zeroMd5 = ByteArray(16) { 0 }
        val parsedZero = FlacParser.parseStreamInfoBlock(
            buildStreamInfoBytes(44100, 2, 16, 44100L, zeroMd5)
        )
        assertNull(parsedZero?.audioMd5)
    }

    @Test
    fun testDurationCalculation() {
        val file = tempFolder.newFile("duration_test.flac")
        val out = ByteArrayOutputStream()
        out.write("fLaC".toByteArray(Charsets.US_ASCII))
        writeMetadataBlock(
            out,
            blockType = 0,
            isLast = true,
            payload = buildStreamInfoBytes(
                sampleRate = 44100,
                channels = 2,
                bitDepth = 16,
                totalSamples = 44100L * 240L,
            ),
        )
        file.writeBytes(out.toByteArray())

        val info = FlacParser.parseMetadataSync(file)
        assertNull(info.error)
        assertEquals(240.0, info.durationSec, 0.001)
        assertEquals("4m 00s", info.durationStr)
    }

    @Test
    fun testShallowScanReturnsUntested() = runBlocking {
        val file = tempFolder.newFile("shallow_test.flac")
        val out = ByteArrayOutputStream()
        out.write("fLaC".toByteArray(Charsets.US_ASCII))
        writeMetadataBlock(
            out,
            blockType = 0,
            isLast = false,
            payload = buildStreamInfoBytes(
                sampleRate = 48000,
                channels = 2,
                bitDepth = 24,
                totalSamples = 48000L * 120L,
            ),
        )
        writeMetadataBlock(
            out,
            blockType = 4,
            isLast = true,
            payload = buildVorbisCommentBytes(
                vendor = "AcoustiQ Test",
                comments = listOf(
                    "TITLE=Ambergris",
                    "ARTIST=Benson",
                    "ALBUM=Sessions",
                ),
            ),
        )
        file.writeBytes(out.toByteArray())

        val info = FlacParser.analyzeFile(file.absolutePath, deepDsp = false)
        assertNull(info.error)
        assertEquals(ForensicStatus.UNTESTED, info.status)
        assertEquals(0, info.score)
        assertEquals("UNTESTED", info.shortBadge)
        assertEquals("Ambergris", info.title)
        assertEquals("Benson", info.artist)
        assertEquals(48000, info.sampleRate)
        assertEquals(24, info.bitDepth)
    }
}
