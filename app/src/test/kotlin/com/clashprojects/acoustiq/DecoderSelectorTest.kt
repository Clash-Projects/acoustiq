package com.clashprojects.acoustiq

import org.junit.Assert.assertEquals
import org.junit.Test

class DecoderSelectorTest {

    @Test
    fun referenceAospFlacDecoderBeatsVendorDecoders() {
        val deviceList = listOf(
            "c2.mtk.flac.decoder",
            "OMX.SEC.FLAC.Decoder",
            "c2.android.flac.decoder",
            "OMX.google.flac.decoder",
        )
        val ordered = NativeAudioEngine.sortDecodersByReliability(deviceList)
        assertEquals("c2.android.flac.decoder", ordered.first())
        assertEquals(0, NativeAudioEngine.audioDecoderPriority("OMX.google.flac.decoder"))
        assertEquals(2, NativeAudioEngine.audioDecoderPriority("c2.mtk.flac.decoder"))
        assertEquals(2, NativeAudioEngine.audioDecoderPriority("OMX.SEC.FLAC.Decoder"))
    }

    @Test
    fun demotesExynosAndColorOsDecodersBelowGeneric() {
        val candidates = listOf(
            "c2.exynos.aac.decoder",
            "OMX.coloros.mp3.decoder",
            "c2.qti.aac.decoder",
        )
        val ordered = NativeAudioEngine.sortDecodersByReliability(candidates)
        assertEquals("c2.qti.aac.decoder", ordered.first())
    }
}
