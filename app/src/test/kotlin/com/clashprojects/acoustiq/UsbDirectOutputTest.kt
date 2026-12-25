package com.clashprojects.acoustiq

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UsbDirectOutputTest {

    @Test
    fun parseFeatureUnitIds_prioritizesPlaybackOutputTerminalChainOverMicChain() {
        // Synthetic USB descriptor:
        // - AudioControl interface (class=1, sub=1)
        // - Capture FeatureUnit 0x05 (for mic OutputTerminal 0x0201)
        // - Playback FeatureUnit 0x09 (source=0x01) -> Playback OutputTerminal 0x0302 (Headphones, source=0x09)
        val raw = byteArrayOf(
            // Interface descriptor: len=9, type=0x04, iface=0, alt=0, eps=0, class=1, sub=1, proto=0, str=0
            9, 0x04, 0, 0, 0, 1, 1, 0, 0,
            // Capture Feature Unit 0x05 (source=0x04)
            7, 0x24, 0x06, 0x05, 0x04, 1, 0,
            // Mic Output Terminal 0x0201 (type=0x0201 LE: 0x01, 0x02), source=0x05
            9, 0x24, 0x03, 0x07, 0x01, 0x02, 0x00, 0x05, 0x00,
            // Playback Feature Unit 0x09 (source=0x01)
            7, 0x24, 0x06, 0x09, 0x01, 1, 0,
            // Playback Headphones Output Terminal 0x0302 (type=0x0302 LE: 0x02, 0x03), source=0x09
            9, 0x24, 0x03, 0x0B, 0x02, 0x03, 0x00, 0x09, 0x00,
        )

        val ids = UacFeatureVolume.parseFeatureUnitIds(raw)
        assertEquals(listOf(0x09, 0x05), ids)
    }

    @Test
    fun monoToStereo_duplicatesWholeSamples() {
        assertArrayEquals(
            byteArrayOf(1, 2, 3, 1, 2, 3, 4, 5, 6, 4, 5, 6),
            ExclusivePcmGain.monoToStereo(byteArrayOf(1, 2, 3, 4, 5, 6), bytesPerSample = 3),
        )
    }

    @Test
    fun parseFeatureUnitIds_handlesMalformedOrEmptySafely() {
        assertTrue(UacFeatureVolume.parseFeatureUnitIds(null).isEmpty())
        assertTrue(UacFeatureVolume.parseFeatureUnitIds(byteArrayOf()).isEmpty())
        assertTrue(UacFeatureVolume.parseFeatureUnitIds(byteArrayOf(0, 0x04)).isEmpty())
    }

    @Test
    fun encodedVolume_respectsMuteUnityAndStepAlignment() {
        assertEquals(UacFeatureVolume.MUTE, UacFeatureVolume.encodedVolume(0f))
        assertEquals(0, UacFeatureVolume.encodedVolume(1f, minRaw = -15872, maxRaw = 0, resRaw = 256))

        val mid = UacFeatureVolume.encodedVolume(0.5f, minRaw = -15872, maxRaw = 0, resRaw = 256)
        assertTrue("mid volume ($mid) should be negative and within range", mid in -15872 until 0)
        assertEquals(0, (mid - (-15872)) % 256)
    }

    @Test
    fun perceptualLinearGain_isMonotonicAndBounded() {
        assertEquals(0f, UacFeatureVolume.perceptualLinearGain(0f), 1e-6f)
        assertEquals(1f, UacFeatureVolume.perceptualLinearGain(1f), 1e-6f)
        val low = UacFeatureVolume.perceptualLinearGain(0.25f)
        val high = UacFeatureVolume.perceptualLinearGain(0.75f)
        assertTrue(low > 0f && low < high && high < 1f)
    }

    @Test
    fun exclusivePcmGain_scalesFloatAndPcm16To24WithoutClipping() {
        val floats = floatArrayOf(1.0f, -1.0f, 0.5f, -0.5f)
        ExclusivePcmGain.apply(floats, 0.5f)
        assertArrayEquals(floatArrayOf(0.5f, -0.5f, 0.25f, -0.25f), floats, 1e-5f)

        // 16-bit full scale (+16384 = 0x4000 LE -> 0x00, 0x40) scaled by 0.5 -> +2097152 in 24-bit
        val pcm16 = byteArrayOf(0x00, 0x40, 0x00, 0xC0.toByte())
        val pcm24 = ExclusivePcmGain.scalePcm16To24(pcm16, 0.5f, 0.5f, channels = 2, rampFrames = 0)
        assertEquals(6, pcm24.size)
        val s0 = (pcm24[0].toInt() and 0xFF) or
            ((pcm24[1].toInt() and 0xFF) shl 8) or
            (pcm24[2].toInt() shl 16)
        assertEquals(16384 * 128, s0)
    }

    @Test
    fun attachMaxPinFallbackGain_guardsEarSafetyOnDacReattach() {
        // When Android pins STREAM_MUSIC at 100% on attach, use remembered level
        assertEquals(0.45f, UsbDirectOutput.attachMaxPinFallbackGain(1.0f, 0.45f))
        // When user explicitly moved volume below 100%, trust current reading
        assertNull(UsbDirectOutput.attachMaxPinFallbackGain(0.6f, 0.45f))
        // When no remembered level exists, return null
        assertNull(UsbDirectOutput.attachMaxPinFallbackGain(1.0f, Float.NaN))
    }

    @Test
    fun pickPlayableHardwareRate_selectsExactOrClosestFamilyRate() {
        val singleCrystal = listOf(44100, 48000, 96000, 192000, 384000)
        assertEquals(96000, UsbDirectOutput.pickPlayableHardwareRate(96000, singleCrystal))
        assertEquals(96000, UsbDirectOutput.pickPlayableHardwareRate(88200, singleCrystal))
        assertEquals(192000, UsbDirectOutput.pickPlayableHardwareRate(176400, singleCrystal))
        assertEquals(44100, UsbDirectOutput.pickPlayableHardwareRate(44100, singleCrystal))
    }
}

