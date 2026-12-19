package com.clashprojects.acoustiq.forensics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class WholeTrackAnalyzerTest {

    @Test
    fun genuineFullBandwidthSignalProducesGenuineVerdict() {
        val sampleRate = 48_000
        val totalFrames = sampleRate * 2 // 2 seconds stereo
        val analyzer = WholeTrackAnalyzer(
            sampleRate = sampleRate,
            channels = 2,
            expectedDurationMs = 2_000L,
            isLossless = true,
            statedBitDepth = 16,
        )

        val pcm = FloatArray(totalFrames * 2)
        val freqs = listOf(440.0, 2_000.0, 8_000.0, 15_000.0, 18_500.0, 21_500.0)
        var rng = 0x12345678
        for (f in 0 until totalFrames) {
            val t = f.toDouble() / sampleRate
            var sample = 0.0
            for (hz in freqs) {
                sample += 0.14 * sin(2.0 * PI * hz * t)
            }
            rng = rng * 1664525 + 1013904223
            val dither = ((rng ushr 16) / 65536.0 - 0.5) * 0.015
            val v = (sample + dither).toFloat()
            pcm[f * 2] = v
            pcm[f * 2 + 1] = v * 0.9f
        }
        analyzer.add(pcm, totalFrames)

        val report = analyzer.finish(
            title = "Full Range",
            artist = "Test",
            album = "Lab",
            filePath = "/tmp/full.flac",
            uri = "file:///tmp/full.flac",
            formatLabel = "FLAC",
            bitrateKbps = 1100,
            fileSizeBytes = 200_000L,
            audioMd5 = "0123456789abcdef0123456789abcdef",
            hasCover = true,
            hasLyrics = false,
            scanDurationMs = 120L,
        )

        assertEquals(TrackVerdictKind.GENUINE, report.verdictKind)
        assertTrue("Expected purity >= 85, got ${report.purityScore}", report.purityScore >= 85)
        assertTrue("Expected reach >= 18 kHz, got ${report.reachHz}", report.reachHz >= 18_000f)
        assertEquals(WholeTrackAnalyzer.COLUMNS * WholeTrackAnalyzer.ROWS, report.spectrogram.logAll.size)
        assertNotNull(report.spectrogram.logLeft)
        assertNotNull(report.spectrogram.linRight)
    }

    @Test
    fun brickwallLowpassAt15KhzProducesFakeTranscodeVerdict() {
        val sampleRate = 48_000
        val totalFrames = sampleRate * 2
        val analyzer = WholeTrackAnalyzer(
            sampleRate = sampleRate,
            channels = 2,
            expectedDurationMs = 2_000L,
            isLossless = true,
            statedBitDepth = 16,
        )

        val pcm = FloatArray(totalFrames * 2)
        // Energy only up to 15 kHz, completely silent above
        val freqs = listOf(500.0, 2_000.0, 6_000.0, 11_000.0, 14_800.0)
        for (f in 0 until totalFrames) {
            val t = f.toDouble() / sampleRate
            var sample = 0.0
            for (hz in freqs) {
                sample += 0.15 * sin(2.0 * PI * hz * t)
            }
            val v = sample.toFloat()
            pcm[f * 2] = v
            pcm[f * 2 + 1] = v
        }
        analyzer.add(pcm, totalFrames)

        val report = analyzer.finish(
            title = "Transcode",
            artist = "Test",
            album = "Lab",
            filePath = "/tmp/transcode.flac",
            uri = "file:///tmp/transcode.flac",
            formatLabel = "FLAC",
            bitrateKbps = 900,
            fileSizeBytes = 150_000L,
            audioMd5 = null,
            hasCover = false,
            hasLyrics = false,
            scanDurationMs = 100L,
        )

        assertEquals(TrackVerdictKind.FAKE, report.verdictKind)
        assertTrue("Expected purity <= 49, got ${report.purityScore}", report.purityScore <= 49)
        assertNotNull(report.cutoffHz)
        assertTrue("Expected cutoff < 17 kHz, got ${report.cutoffHz}", report.cutoffHz!! < 17_000f)
    }

    @Test
    fun lossyTrackReportsExpectedLossyWithoutFlaggingFake() {
        val sampleRate = 44_100
        val totalFrames = sampleRate
        val analyzer = WholeTrackAnalyzer(
            sampleRate = sampleRate,
            channels = 1,
            expectedDurationMs = 1_000L,
            isLossless = false,
            statedBitDepth = 16,
        )

        val pcm = FloatArray(totalFrames) { i ->
            (0.25 * sin(2.0 * PI * 1_000.0 * i / sampleRate)).toFloat()
        }
        analyzer.add(pcm, totalFrames)

        val report = analyzer.finish(
            title = "Lossy",
            artist = "Test",
            album = "Lab",
            filePath = "/tmp/song.mp3",
            uri = "file:///tmp/song.mp3",
            formatLabel = "MP3",
            bitrateKbps = 320,
            fileSizeBytes = 40_000L,
            audioMd5 = null,
            hasCover = false,
            hasLyrics = false,
            scanDurationMs = 50L,
        )

        assertEquals(TrackVerdictKind.LOSSY_EXPECTED, report.verdictKind)
    }

    @Test
    fun zeroPadded24BitDetectsEffective16Bit() {
        val sampleRate = 48_000
        val totalFrames = sampleRate
        val analyzer = WholeTrackAnalyzer(
            sampleRate = sampleRate,
            channels = 1,
            expectedDurationMs = 1_000L,
            isLossless = true,
            statedBitDepth = 24,
        )

        // Quantize to 16-bit grid so lowest 8 bits of 24-bit are strictly 0
        val pcm = FloatArray(totalFrames) { i ->
            val raw = 0.4 * sin(2.0 * PI * 1_000.0 * i / sampleRate)
            val s16 = (raw * 32_767.0).toInt().coerceIn(-32_768, 32_767)
            s16 / 32_768f
        }
        analyzer.add(pcm, totalFrames)

        val report = analyzer.finish(
            title = "Fake24",
            artist = "Test",
            album = "Lab",
            filePath = "/tmp/fake24.flac",
            uri = "file:///tmp/fake24.flac",
            formatLabel = "FLAC",
            bitrateKbps = 1200,
            fileSizeBytes = 100_000L,
            audioMd5 = null,
            hasCover = false,
            hasLyrics = false,
            scanDurationMs = 60L,
            isPaddedFake24 = true,
        )

        assertEquals(TrackVerdictKind.FAKE, report.verdictKind)
        assertEquals(16, report.effectiveBitDepth)
        assertTrue("Expected reduced purity score, got ${report.purityScore}", report.purityScore < 80)
    }

    @Test
    fun spectrogramDbQuantizationRoundTripsWithinHalfDb() {
        val db = -42f
        val byteVal = SpectrogramData.dbToByte(db)
        val restored = SpectrogramData.byteToDb(byteVal)
        assertTrue("Expected within 0.5 dB, got $restored", abs(restored - db) <= 0.5f)
    }

    @Test
    fun ebuR128StereoFullScale1KhzSineReadsZeroLufsAndZeroDbtp() {
        val sampleRate = 48_000
        val frames = sampleRate * 2
        val meter = EbuR128Meter(sampleRate = sampleRate, channels = 2)
        val pcm = FloatArray(frames * 2)
        for (i in 0 until frames) {
            val v = sin(2.0 * PI * 997.0 * i / sampleRate).toFloat()
            pcm[i * 2] = v
            pcm[i * 2 + 1] = v
        }
        meter.add(pcm, frames)
        val lufs = meter.integratedLufs()
        val truePeak = meter.truePeakDbtp()
        assertTrue("Expected stereo 0 dBFS 997 Hz sine near 0.0 LUFS, got $lufs", abs(lufs - 0.0f) <= 0.5f)
        assertTrue("Expected True Peak near 0.0 dBTP, got $truePeak", abs(truePeak - 0.0f) <= 0.2f)
    }

    @Test
    fun ttDynamicRangeFullScaleSineReadsZeroDr() {
        val sampleRate = 48_000
        val totalFrames = sampleRate * 4
        val analyzer = WholeTrackAnalyzer(
            sampleRate = sampleRate,
            channels = 2,
            expectedDurationMs = 4_000L,
            isLossless = true,
            statedBitDepth = 16,
        )
        val pcm = FloatArray(totalFrames * 2)
        for (i in 0 until totalFrames) {
            val v = sin(2.0 * PI * 997.0 * i / sampleRate).toFloat()
            pcm[i * 2] = v
            pcm[i * 2 + 1] = v
        }
        analyzer.add(pcm, totalFrames)
        val report = analyzer.finish(
            title = "Sine",
            artist = "Test",
            album = "Lab",
            filePath = "/tmp/sine.flac",
            uri = "file:///tmp/sine.flac",
            formatLabel = "FLAC",
            bitrateKbps = 1411,
            fileSizeBytes = 100_000L,
            audioMd5 = null,
            hasCover = false,
            hasLyrics = false,
            scanDurationMs = 10L,
        )
        assertEquals(0, report.dynamicRangeDb)
    }
}
