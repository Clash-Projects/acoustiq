package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.forensics.ForensicStatus
import com.clashprojects.acoustiq.forensics.StftEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class StftEngineTest {

    @Test
    fun testCooleyTukeyFftSingleFrequency() {
        val n = StftEngine.FFT_SIZE
        val sampleRate = 44100
        val targetHz = 1000.0
        val real = DoubleArray(n) { i ->
            sin(2.0 * PI * targetHz * i / sampleRate)
        }
        val imag = DoubleArray(n)

        StftEngine.cooleyTukeyFft(real, imag, n)

        val half = n / 2
        var peakBin = 0
        var peakMag = -1.0
        var totalMag = 0.0
        for (k in 0 until half) {
            val mag = sqrt(real[k] * real[k] + imag[k] * imag[k])
            totalMag += mag
            if (mag > peakMag) {
                peakMag = mag
                peakBin = k
            }
        }
        val expectedBin = (targetHz * n / sampleRate) // ~46.44
        assertTrue("Expected peak near bin 46, got $peakBin", peakBin in 45..48)
        val meanMag = totalMag / half
        assertTrue("Peak should dominate noise floor", peakMag > meanMag * 20.0)
    }

    @Test
    fun testWelchPsdNotAllZero() {
        val rng = Random(42)
        val samples = FloatArray(StftEngine.FFT_SIZE * 8) { (rng.nextDouble() * 2.0 - 1.0).toFloat() }
        val result = StftEngine.analyzePcm(samples, sampleRate = 44100)

        val uniqueValues = result.spectrumBands.distinct().size
        assertTrue("PSD spectrum bands must show variance across frequencies", uniqueValues > 5)
    }

    @Test
    fun testCutoffDetectionAtNyquist() {
        val rng = Random(1337)
        val sampleRate = 44100
        val samples = FloatArray(StftEngine.FFT_SIZE * 16) {
            (rng.nextDouble() * 2.0 - 1.0).toFloat() * 0.5f
        }

        val result = StftEngine.analyzePcm(samples, sampleRate = sampleRate)
        val nyquistKhz = sampleRate / 2000.0
        assertTrue(
            "Flat broadband noise should retain high cutoff near Nyquist ($nyquistKhz), got ${result.cutoffKhz}",
            result.cutoffKhz >= nyquistKhz - 1.5,
        )
    }

    @Test
    fun testCutoffDetectionMp3Fake() {
        val sampleRate = 44100
        val n = StftEngine.FFT_SIZE * 16
        // Dense broadband comb (~85 Hz spacing) capped at 15.8 kHz (simulates hard MP3 lowpass filter)
        val freqs = buildList {
            var f = 200.0
            while (f <= 15800.0) {
                add(f)
                f += 85.0
            }
        }
        val samples = FloatArray(n) { idx ->
            val t = idx.toDouble() / sampleRate.toDouble()
            var acc = 0.0
            for (j in freqs.indices) {
                acc += sin(2.0 * PI * freqs[j] * t + (j * 0.37))
            }
            (acc / freqs.size).toFloat()
        }

        val result = StftEngine.analyzePcm(samples, sampleRate = sampleRate)
        assertTrue(
            "Expected cutoff below 17.0 kHz for 15.8 kHz bandlimited signal, got ${result.cutoffKhz}",
            result.cutoffKhz < 17.0,
        )
        assertTrue("Expected FAKE or SUSPICIOUS status, got ${result.status}", result.status != ForensicStatus.GENUINE)
        assertEquals(ForensicStatus.FAKE, result.status)
    }

    @Test
    fun testScoreBounds() {
        val rng = Random(99)
        val noise = FloatArray(StftEngine.FFT_SIZE * 6) { (rng.nextDouble() * 2.0 - 1.0).toFloat() }
        val rNoise = StftEngine.analyzePcm(noise, sampleRate = 44100)
        assertTrue(rNoise.score in 0..99)

        val rFake24 = StftEngine.analyzePcm(noise, sampleRate = 96000, statedBitDepth = 24, isFake24 = true)
        assertTrue(rFake24.score in 0..99)
        assertEquals(ForensicStatus.FAKE, rFake24.status)

        val tooShort = StftEngine.analyzePcm(FloatArray(512), sampleRate = 44100)
        assertEquals(0, tooShort.score)
        assertEquals(ForensicStatus.UNVERIFIED, tooShort.status)
    }

    @Test
    fun test128BandNormalization() {
        val rng = Random(7)
        val samples = FloatArray(StftEngine.FFT_SIZE * 8) { (rng.nextDouble() * 2.0 - 1.0).toFloat() }
        val result = StftEngine.analyzePcm(samples, sampleRate = 44100)

        assertEquals(128, result.spectrumBands.size)
        assertTrue(result.spectrumBands.all { it in 0.0f..1.0f })
        assertEquals(96, result.spectrogramMatrix.size)
    }
}
