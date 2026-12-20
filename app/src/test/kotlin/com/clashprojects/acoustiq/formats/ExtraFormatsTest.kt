package com.clashprojects.acoustiq.formats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ExtraFormatsTest {

    @Test
    fun wavExtensible32BitFloatHeaderAndSamplesDecodeCleanly() {
        val out = ByteArrayOutputStream()
        val samples = floatArrayOf(0.0f, 0.5f, -0.5f, 1.0f) // 2 stereo frames
        val dataBytes = samples.size * 4
        val fmtSize = 40
        val riffSize = 4 + (8 + fmtSize) + (8 + dataBytes)

        val buf = ByteBuffer.allocate(8 + riffSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray(Charsets.ISO_8859_1))
        buf.putInt(riffSize)
        buf.put("WAVE".toByteArray(Charsets.ISO_8859_1))
        buf.put("fmt ".toByteArray(Charsets.ISO_8859_1))
        buf.putInt(fmtSize)
        buf.putShort(0xFFFE.toShort()) // WAVE_FORMAT_EXTENSIBLE
        buf.putShort(2)                // stereo
        buf.putInt(96000)              // 96 kHz
        buf.putInt(96000 * 2 * 4)      // byte rate
        buf.putShort(8)                // block align
        buf.putShort(32)               // bits per sample
        buf.putShort(22)               // cbSize
        buf.putShort(32)               // valid bits
        buf.putInt(0x3)                // channel mask (FL | FR)
        buf.putInt(0x0003)             // SUBTYPE IEEE FLOAT
        buf.put(ByteArray(12))
        buf.put("data".toByteArray(Charsets.ISO_8859_1))
        buf.putInt(dataBytes)
        samples.forEach { buf.putFloat(it) }
        out.write(buf.array())

        val tmp = File.createTempFile("ext_float_", ".wav")
        try {
            tmp.writeBytes(out.toByteArray())
            val reader = WavExtensibleReader.open(tmp)
            assertNotNull(reader)
            reader!!.use {
                assertEquals(96000, it.info.sampleRateHz)
                assertEquals(2, it.info.channels)
                assertEquals(32, it.info.bitDepth)
                assertTrue(it.info.isFloat)
                assertEquals(2L, it.info.totalFrames)
                assertEquals("WAV (Ext Float)", it.info.formatLabel)

                val decoded = FloatArray(4)
                assertEquals(2, it.readFloatFrames(decoded, 2))
                assertEquals(0.0f, decoded[0], 1e-5f)
                assertEquals(0.5f, decoded[1], 1e-5f)
                assertEquals(-0.5f, decoded[2], 1e-5f)
                assertEquals(1.0f, decoded[3], 1e-5f)

                it.seekToFrame(1L)
                val second = FloatArray(2)
                assertEquals(1, it.readFloatFrames(second, 1))
                assertEquals(-0.5f, second[0], 1e-5f)
                assertEquals(1.0f, second[1], 1e-5f)
            }
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun aiffHeaderParsesExtended80RateAndDecodes16BitBigEndian() {
        // IEEE 80-bit extended representation of 44100.0 Hz:
        // exp = 16383 + 15 = 0x400E, mantissa = 44100 * 2^48 = 0xAC44_0000_0000_0000
        val ext44100 = byteArrayOf(
            0x40, 0x0E,
            0xAC.toByte(), 0x44, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
        )
        val pcmSamples = shortArrayOf(0, 16384, -16384, 8192) // 2 stereo frames
        val ssndPayloadSize = 8 + pcmSamples.size * 2
        val formSize = 4 + (8 + 18) + (8 + ssndPayloadSize)

        val buf = ByteBuffer.allocate(8 + formSize).order(ByteOrder.BIG_ENDIAN)
        buf.put("FORM".toByteArray(Charsets.ISO_8859_1))
        buf.putInt(formSize)
        buf.put("AIFF".toByteArray(Charsets.ISO_8859_1))
        buf.put("COMM".toByteArray(Charsets.ISO_8859_1))
        buf.putInt(18)
        buf.putShort(2) // channels
        buf.putInt(2)   // frames
        buf.putShort(16)
        buf.put(ext44100)
        buf.put("SSND".toByteArray(Charsets.ISO_8859_1))
        buf.putInt(ssndPayloadSize)
        buf.putInt(0) // offset
        buf.putInt(0) // blockSize
        pcmSamples.forEach { buf.putShort(it) }

        val tmp = File.createTempFile("test_", ".aiff")
        try {
            tmp.writeBytes(buf.array())
            val reader = AiffReader.open(tmp)
            assertNotNull(reader)
            reader!!.use {
                assertEquals(44100, it.info.sampleRateHz)
                assertEquals(2, it.info.channels)
                assertEquals(16, it.info.bitDepth)
                assertTrue(it.info.isBigEndian)
                val decoded = FloatArray(4)
                assertEquals(2, it.readFloatFrames(decoded, 2))
                assertEquals(0.0f, decoded[0], 1e-4f)
                assertEquals(0.5f, decoded[1], 1e-4f)
                assertEquals(-0.5f, decoded[2], 1e-4f)
                assertEquals(0.25f, decoded[3], 1e-4f)
            }
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun dsfAndDffHeadersParseAndDeinterleavePlanarBytes() {
        // Synthetic DSF (DSD64, stereo, blockSize=4, 1 block per channel)
        val blockSize = 4
        val dataBytes = blockSize * 2
        val dsf = ByteBuffer.allocate(92 + dataBytes).order(ByteOrder.LITTLE_ENDIAN)
        dsf.put("DSD ".toByteArray(Charsets.ISO_8859_1))
        dsf.putLong(28L)
        dsf.putLong((92 + dataBytes).toLong())
        dsf.putLong(0L)
        dsf.put("fmt ".toByteArray(Charsets.ISO_8859_1))
        dsf.putLong(52L)
        dsf.putInt(1)       // format version
        dsf.putInt(0)       // format id (DSD raw)
        dsf.putInt(2)       // channel type (stereo)
        dsf.putInt(2)       // channel num
        dsf.putInt(2822400) // DSD64
        dsf.putInt(1)       // LSB-first
        dsf.putLong(32L)    // sample count per channel
        dsf.putInt(blockSize)
        dsf.putInt(0)       // reserved
        dsf.put("data".toByteArray(Charsets.ISO_8859_1))
        dsf.putLong((12 + dataBytes).toLong())
        dsf.put(byteArrayOf(1, 2, 3, 4))     // Left block
        dsf.put(byteArrayOf(10, 20, 30, 40)) // Right block

        val dsfTmp = File.createTempFile("test_", ".dsf")
        try {
            dsfTmp.writeBytes(dsf.array())
            val reader = DsdFileReader.open(dsfTmp, dacSupports176k = false)
            assertNotNull(reader)
            reader!!.use {
                assertTrue(it.isDsf)
                assertTrue(it.info.lsbFirst)
                assertEquals(2822400, it.info.dsdBitRateHz)
                assertEquals(88200, it.info.sampleRateHz)
                val l = ByteArray(4)
                val r = ByteArray(4)
                assertEquals(4, it.readPlanarBytes(l, r, 4))
                assertEquals(1, l[0].toInt())
                assertEquals(4, l[3].toInt())
                assertEquals(10, r[0].toInt())
                assertEquals(40, r[3].toInt())
            }
        } finally {
            dsfTmp.delete()
        }

        // Verify target rate helper for DSD64/DSD128 and 48k-based DSD.
        assertEquals(88200, NativeDsdDecimator.chooseTargetPcmRate(2822400, dacSupports176k = false))
        assertEquals(176400, NativeDsdDecimator.chooseTargetPcmRate(2822400, dacSupports176k = true))
        assertEquals(96000, NativeDsdDecimator.chooseTargetPcmRate(3072000, dacSupports176k = false))
        assertNull(WavExtensibleReader.parseHeader(byteArrayOf(0, 1, 2, 3)))
    }

    @Test
    fun dffHeaderParsesAndDeinterleavesMsbFirstBytes() {
        val cmpr = ByteBuffer.allocate(12 + 4 + 14).order(ByteOrder.BIG_ENDIAN).apply {
            put("CMPR".toByteArray(Charsets.ISO_8859_1))
            putLong(18L)
            put("DSD ".toByteArray(Charsets.ISO_8859_1))
            put(ByteArray(14))
        }.array()
        val fsChunk = ByteBuffer.allocate(12 + 4).order(ByteOrder.BIG_ENDIAN).apply {
            put("FS  ".toByteArray(Charsets.ISO_8859_1))
            putLong(4L)
            putInt(2822400)
        }.array()
        val chnlChunk = ByteBuffer.allocate(12 + 2 + 8).order(ByteOrder.BIG_ENDIAN).apply {
            put("CHNL".toByteArray(Charsets.ISO_8859_1))
            putLong(10L)
            putShort(2)
            put("SLFTSRGT".toByteArray(Charsets.ISO_8859_1))
        }.array()
        val propBodySize = 4L + fsChunk.size + chnlChunk.size + cmpr.size
        val prop = ByteBuffer.allocate(12 + propBodySize.toInt()).order(ByteOrder.BIG_ENDIAN).apply {
            put("PROP".toByteArray(Charsets.ISO_8859_1))
            putLong(propBodySize)
            put("SND ".toByteArray(Charsets.ISO_8859_1))
            put(fsChunk)
            put(chnlChunk)
            put(cmpr)
        }.array()
        val dsdPayload = byteArrayOf(0x11, 0x22, 0x33, 0x44, 0x55, 0x66)
        val dsdChunk = ByteBuffer.allocate(12 + dsdPayload.size).order(ByteOrder.BIG_ENDIAN).apply {
            put("DSD ".toByteArray(Charsets.ISO_8859_1))
            putLong(dsdPayload.size.toLong())
            put(dsdPayload)
        }.array()
        val total = 16 + prop.size + dsdChunk.size
        val fileBytes = ByteBuffer.allocate(total).order(ByteOrder.BIG_ENDIAN).apply {
            put("FRM8".toByteArray(Charsets.ISO_8859_1))
            putLong((total - 12).toLong())
            put("DSD ".toByteArray(Charsets.ISO_8859_1))
            put(prop)
            put(dsdChunk)
        }.array()

        val parsed = DsdFileReader.parseHeader(fileBytes, dacSupports176k = true)
        assertNotNull(parsed)
        assertEquals(false, parsed!!.second)
        assertEquals(false, parsed.first.lsbFirst)
        assertEquals(176400, parsed.first.sampleRateHz)
        assertEquals(2822400, parsed.first.dsdBitRateHz)
    }
}
