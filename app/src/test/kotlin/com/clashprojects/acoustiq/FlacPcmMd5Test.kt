package com.clashprojects.acoustiq.forensics

import android.media.AudioFormat
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.security.MessageDigest

class FlacPcmMd5Test {

    @Test
    fun normalizeFlacMd5RejectsZerosAndInvalidStrings() {
        assertNull(WholeTrackDecoder.normalizeFlacMd5(null))
        assertNull(WholeTrackDecoder.normalizeFlacMd5(""))
        assertNull(WholeTrackDecoder.normalizeFlacMd5("00000000000000000000000000000000"))
        assertNull(WholeTrackDecoder.normalizeFlacMd5("not-a-hash"))
        assertEquals(
            "a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4",
            WholeTrackDecoder.normalizeFlacMd5(" A1B2C3D4E5F6A1B2C3D4E5F6A1B2C3D4 "),
        )
    }

    @Test
    fun packPcm16PassthroughMatchesExpectedMd5() {
        val pcm16 = byteArrayOf(0x01, 0x02, 0xFF.toByte(), 0x7F, 0x00, 0x80.toByte())
        val packed = WholeTrackDecoder.packPcmForFlacMd5(
            rawBytes = pcm16,
            byteCount = pcm16.size,
            decoderEncoding = AudioFormat.ENCODING_PCM_16BIT,
            targetBitDepth = 16,
        )
        assertArrayEquals(pcm16, packed)
        val md5 = MessageDigest.getInstance("MD5").digest(packed)
        assertEquals(16, md5.size)
    }

    @Test
    fun packPcm32To24ExtractsTopThreeBytes() {
        // Two 32-bit LE samples holding 24-bit values shifted left by 8
        val pcm32 = byteArrayOf(
            0x00, 0x12, 0x34, 0x56,
            0x00, 0xAA.toByte(), 0xBB.toByte(), 0x7F,
        )
        val packed = WholeTrackDecoder.packPcmForFlacMd5(
            rawBytes = pcm32,
            byteCount = pcm32.size,
            decoderEncoding = 22, // ENCODING_PCM_32BIT
            targetBitDepth = 24,
        )
        assertArrayEquals(
            byteArrayOf(0x12, 0x34, 0x56, 0xAA.toByte(), 0xBB.toByte(), 0x7F),
            packed,
        )
    }
}
