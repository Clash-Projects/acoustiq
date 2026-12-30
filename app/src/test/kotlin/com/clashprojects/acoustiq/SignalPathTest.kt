package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.playback.AudioXRayMetrics
import com.clashprojects.acoustiq.playback.EM_DASH
import com.clashprojects.acoustiq.playback.OutputRoute
import com.clashprojects.acoustiq.playback.SignalPathEvaluator
import com.clashprojects.acoustiq.playback.SignalPathInput
import com.clashprojects.acoustiq.playback.SignalPathVerdict
import com.clashprojects.acoustiq.playback.SignalStageKind
import com.clashprojects.acoustiq.playback.StageState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalPathTest {

    @Test
    fun usbDirectClockMatchedIsBitPerfect() {
        val report = SignalPathEvaluator.evaluate(
            SignalPathInput(
                sourceFormatLabel = "FLAC",
                sourceRateHz = 96000,
                sourceBitDepth = 24,
                isLosslessSource = true,
                decoderName = "MediaCodec (audio/flac)",
                outputRateHz = 96000,
                outputBitDepth = 24,
                route = OutputRoute.USB_DIRECT,
                driverLabel = "USB Direct (UAC 2.0 · HW Vol)",
                endpointLabel = "FiiO KA13",
                isUsbDirectActive = true,
                isUsbClockMatched = true,
                isUsbHardwareVolume = true,
                appGain = 1.0f,
            )
        )

        assertTrue(report.isBitPerfect)
        assertEquals(SignalPathVerdict.BIT_PERFECT, report.verdict)
    }

    @Test
    fun usbDirectSoftwareVolumeIsNotBitPerfect() {
        val report = SignalPathEvaluator.evaluate(
            SignalPathInput(
                sourceFormatLabel = "FLAC",
                sourceRateHz = 96000,
                sourceBitDepth = 24,
                isLosslessSource = true,
                decoderName = "MediaCodec (audio/flac)",
                outputRateHz = 96000,
                outputBitDepth = 24,
                route = OutputRoute.USB_DIRECT,
                driverLabel = "USB Direct (UAC 2.0 · SW Gain)",
                endpointLabel = "USB DAC",
                isUsbDirectActive = true,
                isUsbClockMatched = true,
                isUsbHardwareVolume = false,
                appGain = 1.0f,
            )
        )

        assertFalse(report.isBitPerfect)
    }

    @Test
    fun usbDirectResampledIsNotBitPerfect() {
        val report = SignalPathEvaluator.evaluate(
            SignalPathInput(
                sourceFormatLabel = "FLAC",
                sourceRateHz = 88200,
                sourceBitDepth = 24,
                isLosslessSource = true,
                outputRateHz = 96000,
                outputBitDepth = 24,
                route = OutputRoute.USB_DIRECT,
                driverLabel = "USB Direct",
                endpointLabel = "USB DAC",
                isUsbDirectActive = true,
                isUsbClockMatched = false,
                isResampled = true,
            )
        )

        assertFalse(report.isBitPerfect)
        assertEquals(SignalPathVerdict.MIXED_OR_LOSSY, report.verdict)
        val resamplerStage = report.stages.first { it.kind == SignalStageKind.RESAMPLER }
        assertEquals(StageState.LOSSY, resamplerStage.state)
    }

    @Test
    fun usbDirectWithDspActiveIsNotBitPerfect() {
        val report = SignalPathEvaluator.evaluate(
            SignalPathInput(
                sourceFormatLabel = "FLAC",
                sourceRateHz = 44100,
                sourceBitDepth = 16,
                isLosslessSource = true,
                outputRateHz = 44100,
                outputBitDepth = 16,
                route = OutputRoute.USB_DIRECT,
                driverLabel = "USB Direct",
                endpointLabel = "USB DAC",
                isUsbDirectActive = true,
                isUsbClockMatched = true,
                dspActive = true,
                dspSummary = "10-Band EQ + Crossfeed",
            )
        )

        assertFalse(report.isBitPerfect)
        assertEquals(SignalPathVerdict.MIXED_OR_LOSSY, report.verdict)
    }

    @Test
    fun oboeMmapInternalIsDirectToHalNotBitPerfect() {
        val report = SignalPathEvaluator.evaluate(
            SignalPathInput(
                sourceFormatLabel = "FLAC",
                sourceRateHz = 48000,
                sourceBitDepth = 24,
                isLosslessSource = true,
                outputRateHz = 48000,
                outputBitDepth = 24,
                route = OutputRoute.WIRED_HEADSET,
                driverLabel = "AAudio Exclusive (MMAP)",
                endpointLabel = "Wired Headphones",
                isOboeMmapActive = true,
                xRayMetrics = AudioXRayMetrics(hasMeasuredSamples = true, effectiveBitDepth = 24, isPadded16Bit = false),
            )
        )

        assertFalse(report.isBitPerfect)
        assertTrue(report.directToHal)
        assertEquals(SignalPathVerdict.DIRECT_TO_HAL, report.verdict)
    }

    @Test
    fun bluetoothMarksMixedOrLossy() {
        val report = SignalPathEvaluator.evaluate(
            SignalPathInput(
                sourceFormatLabel = "FLAC",
                sourceRateHz = 44100,
                sourceBitDepth = 16,
                isLosslessSource = true,
                outputRateHz = 44100,
                outputBitDepth = 16,
                route = OutputRoute.BLUETOOTH_A2DP,
                driverLabel = "AAudio Exclusive (MMAP)",
                endpointLabel = "Sony WH-1000XM5",
                isOboeMmapActive = true,
            )
        )

        assertFalse(report.isBitPerfect)
        assertFalse(report.directToHal)
        assertEquals(SignalPathVerdict.MIXED_OR_LOSSY, report.verdict)
        val outStage = report.stages.first { it.kind == SignalStageKind.OUTPUT }
        assertEquals(StageState.LOSSY, outStage.state)
    }

    @Test
    fun systemVolumeAttenuationFlagsStage() {
        val report = SignalPathEvaluator.evaluate(
            SignalPathInput(
                sourceFormatLabel = "FLAC",
                sourceRateHz = 48000,
                sourceBitDepth = 16,
                isLosslessSource = true,
                outputRateHz = 48000,
                outputBitDepth = 16,
                route = OutputRoute.SPEAKER,
                systemVolume = 8,
                systemVolumeMax = 15,
                systemVolumeFixed = false,
            )
        )

        val gainStage = report.stages.first { it.kind == SignalStageKind.GAIN_VOLUME }
        assertEquals(StageState.LOSSY, gainStage.state)
        assertTrue(gainStage.value.contains("8/15"))
    }

    @Test
    fun unknownValuesRenderEmDash() {
        val idle = SignalPathEvaluator.evaluate(SignalPathInput())
        val source = idle.stages.first { it.kind == SignalStageKind.SOURCE }
        val decoder = idle.stages.first { it.kind == SignalStageKind.DECODER }
        val xray = idle.stages.first { it.kind == SignalStageKind.AUDIO_XRAY }
        val resampler = idle.stages.first { it.kind == SignalStageKind.RESAMPLER }

        assertEquals(EM_DASH, source.value)
        assertEquals(EM_DASH, decoder.value)
        assertEquals(EM_DASH, xray.value)
        assertEquals(EM_DASH, resampler.value)
    }

    @Test
    fun networkSourceOriginDisplaysHonestly() {
        val report = SignalPathEvaluator.evaluate(
            SignalPathInput(
                sourceFormatLabel = "FLAC",
                sourceOriginLabel = "Network (WebDAV)",
                sourceRateHz = 96000,
                sourceBitDepth = 24,
                isLosslessSource = true,
                outputRateHz = 96000,
                outputBitDepth = 24,
                route = OutputRoute.OBOE_MMAP,
                isOboeMmapActive = true,
                appGain = 1.0f,
            )
        )
        assertEquals("Network (WebDAV)", report.sourceOriginLabel)
        assertEquals(SignalPathVerdict.DIRECT_TO_HAL, report.verdict)
        val source = report.stages.first { it.kind == SignalStageKind.SOURCE }
        assertTrue(source.detail.contains("Network (WebDAV)"))
        assertTrue(source.detail.contains("lossless"))
    }
}
