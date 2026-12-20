package com.clashprojects.acoustiq.dsp

import com.clashprojects.acoustiq.playback.OutputRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class DspSprint6CTest {

    @Test
    fun replayGainResolvesFallbackAndCapsClippingAboveMinus03Dbfs() {
        val info = ReplayGainInfo(
            trackGainDb = 5.0,
            albumGainDb = null,
            trackPeak = 0.9,
        )
        // Track peak 0.9 -> max safe gain = -0.3 - 20*log10(0.9) ≈ +0.615 dB
        val capped = info.resolveGainDb(ReplayGainMode.TRACK)
        assertTrue("Expected clipped gain <= 0.65 dB, got $capped", capped <= 0.65 && capped > 0.55)
        // Album falls back to track gain when album tag is absent.
        assertEquals(capped, info.resolveGainDb(ReplayGainMode.ALBUM), 1e-6)
        assertEquals(0.0, info.resolveGainDb(ReplayGainMode.OFF), 1e-6)
    }

    @Test
    fun replayGainParsesId3TxxxAndRva2Frames() {
        val txxxPayload = ByteArrayOutputStream().apply {
            write(0) // ISO-8859-1
            write("REPLAYGAIN_TRACK_GAIN".toByteArray(Charsets.ISO_8859_1))
            write(0)
            write("-4.25 dB".toByteArray(Charsets.ISO_8859_1))
        }.toByteArray()

        val rva2Payload = ByteArrayOutputStream().apply {
            write("album".toByteArray(Charsets.ISO_8859_1))
            write(0)
            write(1) // master volume channel
            // -2.5 dB * 512 = -1280 = 0xFB00
            write(0xFB)
            write(0x00)
            write(16) // peak bits
            write(0)
        }.toByteArray()

        val frames = ByteArrayOutputStream().apply {
            write("TXXX".toByteArray(Charsets.ISO_8859_1))
            write(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(txxxPayload.size).array())
            write(byteArrayOf(0, 0))
            write(txxxPayload)
            write("RVA2".toByteArray(Charsets.ISO_8859_1))
            write(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(rva2Payload.size).array())
            write(byteArrayOf(0, 0))
            write(rva2Payload)
        }.toByteArray()

        val size = frames.size
        val header = ByteArray(10).apply {
            this[0] = 'I'.code.toByte()
            this[1] = 'D'.code.toByte()
            this[2] = '3'.code.toByte()
            this[3] = 3 // ID3v2.3
            this[6] = ((size ushr 21) and 0x7F).toByte()
            this[7] = ((size ushr 14) and 0x7F).toByte()
            this[8] = ((size ushr 7) and 0x7F).toByte()
            this[9] = (size and 0x7F).toByte()
        }

        val parsed = ReplayGainReader.parseId3v2Bytes(header + frames)
        assertEquals(-4.25, parsed.trackGainDb!!, 1e-4)
        assertEquals(-2.5, parsed.albumGainDb!!, 1e-3)
        assertEquals("ID3 TXXX", parsed.sourceTag)
    }

    @Test
    fun replayGainParsesR128AndSoundCheckHex() {
        // R128 = -1280 Q7.8 -> -5.0 dB relative to -23 LUFS -> +5.0 shift = 0.0 dB
        val r128 = ReplayGainReader.parseVorbisCommentPairs(mapOf("R128_TRACK_GAIN" to "-1280"))
        assertEquals(0.0, r128.trackGainDb!!, 1e-4)
        assertEquals("R128", r128.sourceTag)

        // SoundCheck 1000 (0x000003E8) -> 10*log10(1) - 2 = -2.0 dB
        val sc = ReplayGainReader.parseSoundCheckHex("000003E8 000003E8 00000000 00000000")
        assertEquals(-2.0, sc!!, 1e-3)
    }

    @Test
    fun presetImporterParsesAutoEqAndRespectsTenBandCap() {
        val autoEq = """
            Preamp: -6.2 dB
            Filter 1: ON LSC Fc 105 Hz Gain 4.5 dB Q 0.70
            Filter 2: ON PK Fc 250 Hz Gain -2.0 dB Q 1.40
            Filter 3: ON PK Fc 500 Hz Gain 0.2 dB Q 2.00
            Filter 4: ON PK Fc 1000 Hz Gain -3.5 dB Q 1.80
            Filter 5: ON PK Fc 2000 Hz Gain 1.5 dB Q 1.20
            Filter 6: ON PK Fc 3000 Hz Gain 5.0 dB Q 2.50
            Filter 7: ON PK Fc 4000 Hz Gain -1.2 dB Q 3.00
            Filter 8: ON PK Fc 6000 Hz Gain 2.8 dB Q 2.10
            Filter 9: ON PK Fc 8000 Hz Gain -4.0 dB Q 1.90
            Filter 10: ON PK Fc 10000 Hz Gain 1.1 dB Q 1.40
            Filter 11: ON HSC Fc 12000 Hz Gain 3.2 dB Q 0.70
            Filter 12: OFF PK Fc 16000 Hz Gain 6.0 dB Q 1.00
        """.trimIndent()

        val preset = PresetImporter.importText(autoEq, "Studio Cans")
        assertNotNull(preset)
        assertEquals("Studio Cans", preset!!.name)
        assertEquals("AutoEQ", preset.sourceFormat)
        assertEquals(-6.2f, preset.preampDb, 1e-3f)
        assertEquals(10, preset.bands.size)
        assertEquals(EqFilterType.LOW_SHELF, preset.bands.first().type)
        // Disabled 16 kHz filter should have been dropped first.
        assertTrue(preset.bands.none { it.freqHz == 16000f })
    }

    @Test
    fun facJsonExportAndImportRoundTrips() {
        val original = DspConfig(
            eqEnabled = true,
            manualPreampDb = -2.5f,
            crossfeed = CrossfeedMode.JAN_MEIER,
            bands = DspConfig.defaultIsoBands().mapIndexed { idx, b ->
                if (idx == 0) b.copy(gainDb = 3.5f) else b
            },
        )
        val json = PresetImporter.exportFacJson("Desk Setup", original)
        val parsed = PresetImporter.importText(json)
        assertNotNull(parsed)
        assertEquals("Desk Setup", parsed!!.name)
        assertEquals("FAC", parsed.sourceFormat)
        assertEquals(-2.5f, parsed.preampDb, 1e-3f)
        assertEquals(CrossfeedMode.JAN_MEIER, parsed.crossfeed)
        assertEquals(3.5f, parsed.bands.first().gainDb, 1e-3f)
    }

    @Test
    fun dspRouteKeyMapsOutputRoutesCleanly() {
        assertEquals(DspRouteKey.USB_DAC, DspRouteKey.fromOutputRoute(OutputRoute.USB_DIRECT))
        assertEquals(DspRouteKey.BLUETOOTH, DspRouteKey.fromOutputRoute(OutputRoute.BLUETOOTH_A2DP))
        assertEquals(DspRouteKey.BLUETOOTH, DspRouteKey.fromOutputRoute(OutputRoute.BLUETOOTH_LE))
        assertEquals(DspRouteKey.WIRED, DspRouteKey.fromOutputRoute(OutputRoute.WIRED_HEADSET))
        assertEquals(DspRouteKey.SPEAKER, DspRouteKey.fromOutputRoute(OutputRoute.SPEAKER))
        assertEquals(DspRouteKey.SPEAKER, DspRouteKey.fromOutputRoute(OutputRoute.OBOE_MMAP))
    }
}
