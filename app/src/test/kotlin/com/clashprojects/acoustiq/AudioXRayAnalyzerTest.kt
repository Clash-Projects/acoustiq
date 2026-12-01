package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.playback.AudioXRayAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class AudioXRayAnalyzerTest {

    @Test
    fun detectsPadded16BitInside24BitContainer() {
        val analyzer = AudioXRayAnalyzer(analyzeWindowSamples = 1024)
        // Exact 16-bit PCM quantized samples normalized to [-1, 1): bottom 8 bits of 24-bit word are zero
        val padded = FloatArray(1024) { i ->
            val int16 = (sin(2.0 * PI * 440.0 * i / 44100.0) * 28000.0).toInt()
            int16 / 32768.0f
        }

        analyzer.feed(padded, decoderHas24BitPrecision = true)
        val metrics = analyzer.metrics.value

        assertTrue(metrics.hasMeasuredSamples)
        assertTrue("Expected padded 16-bit detection", metrics.isPadded16Bit)
        assertEquals(16, metrics.effectiveBitDepth)
    }

    @Test
    fun detectsTrue24BitActivity() {
        val analyzer = AudioXRayAnalyzer(analyzeWindowSamples = 1024)
        // True 24-bit integer steps exercise LSBs (0..7)
        val true24 = FloatArray(1024) { i ->
            val s24 = ((sin(2.0 * PI * 997.0 * i / 96000.0) * 6_000_000.0).toInt()) + (i and 0x7F)
            s24.coerceIn(-8_388_608, 8_388_607) / 8_388_608.0f
        }

        analyzer.feed(true24, decoderHas24BitPrecision = true)
        val metrics = analyzer.metrics.value

        assertTrue(metrics.hasMeasuredSamples)
        assertFalse("True 24-bit signal must not be flagged as padded 16-bit", metrics.isPadded16Bit)
        assertEquals(24, metrics.effectiveBitDepth)

        // Ensure 16-bit OEM downmix flag does not falsely accuse 24-bit status
        analyzer.reset()
        analyzer.feed(true24, decoderHas24BitPrecision = false)
        val skipped = analyzer.flushWindow()
        assertFalse(skipped.hasMeasuredSamples)
        assertTrue(skipped.hasDynamicsSample)
        assertFalse(skipped.isPadded16Bit)
    }

    @Test
    fun feedPcm16MeasuresCrestWithoutWaitingFor24Bit() {
        val analyzer = AudioXRayAnalyzer(analyzeWindowSamples = 1024)
        val buf = java.nio.ByteBuffer.allocateDirect(2048).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until 1024) {
            val s16 = (sin(2.0 * PI * 1000.0 * i / 48000.0) * 30000.0).toInt().toShort()
            buf.putShort(s16)
        }
        buf.flip()
        analyzer.feedPcm16(buf, 0, 2048)
        val metrics = analyzer.metrics.value
        assertFalse(metrics.hasMeasuredSamples)
        assertTrue(metrics.hasDynamicsSample)
        assertEquals(3.01f, metrics.crestFactorDb, 0.3f)
    }

    @Test
    fun computesCrestFactorOnSineWave() {
        val analyzer = AudioXRayAnalyzer(analyzeWindowSamples = 2048)
        // Pure sine wave theoretical crest factor = sqrt(2) = +3.01 dB
        val sine = FloatArray(2048) { i ->
            sin(2.0 * PI * 1000.0 * i / 48000.0).toFloat()
        }

        analyzer.feed(sine, decoderHas24BitPrecision = true)
        val metrics = analyzer.metrics.value

        assertEquals(3.01f, metrics.crestFactorDb, 0.25f)
    }
}
