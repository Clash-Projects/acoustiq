package com.clashprojects.acoustiq.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class DspModelsTest {

    @Test
    fun defaultConfigHasTenIsoBandsAndIsBypassed() {
        val cfg = DspConfig()
        assertEquals(10, cfg.bands.size)
        assertEquals(EqFilterType.LOW_SHELF, cfg.bands.first().type)
        assertEquals(EqFilterType.HIGH_SHELF, cfg.bands.last().type)
        assertFalse(cfg.isEngaged())
        assertEquals("Bypassed", cfg.summaryLabel())
        assertEquals(0f, cfg.effectivePreampDb(), 1e-4f)
    }

    @Test
    fun peakingEqFlatZeroDbIsIdentityAndNotEngaged() {
        val cfg = DspConfig(eqEnabled = true)
        assertFalse(cfg.isEngaged())

        val coeffs = DspCurveMath.computeBiquad(EqFilterType.PEAKING, 48000.0, 1000.0, 0.0, 1.414)
        assertEquals(1.0, coeffs.b0, 1e-9)
        assertEquals(0.0, coeffs.b1, 1e-9)
        assertEquals(0.0, coeffs.a1, 1e-9)
        assertEquals(0.0, DspCurveMath.magnitudeDb(coeffs, 48000.0, 1000.0), 1e-9)
    }

    @Test
    fun peakingEqBoostMatchesCenterFrequencyAndAutoPreampProtectsHeadroom() {
        val bands = DspConfig.defaultIsoBands().toMutableList()
        bands[5] = bands[5].copy(gainDb = 6f) // +6 dB at 1 kHz

        val cfgNoAuto = DspConfig(eqEnabled = true, autoPreamp = false, bands = bands)
        assertTrue(cfgNoAuto.isEngaged())
        assertEquals("EQ", cfgNoAuto.summaryLabel())
        val respNoAuto = DspCurveMath.computeResponseDb(cfgNoAuto, 48000.0, floatArrayOf(1000f))
        assertEquals(6.0f, respNoAuto[0], 0.1f)

        val cfgAuto = DspConfig(eqEnabled = true, autoPreamp = true, bands = bands)
        val preamp = cfgAuto.effectivePreampDb(48000.0)
        assertEquals(-6.0f, preamp, 0.15f)
        val respAuto = DspCurveMath.computeResponseDb(
            cfgAuto,
            48000.0,
            floatArrayOf(50f, 1000f, 12000f),
        )
        // Peak at 1 kHz should stay at or below 0 dB thanks to auto preamp.
        assertTrue("Expected <= 0.1 dB peak, got ${respAuto[1]}", respAuto[1] <= 0.1f)
        assertTrue("Low end should be pulled down ~6 dB, got ${respAuto[0]}", abs(respAuto[0] + 6f) < 0.25f)
    }

    @Test
    fun autoPreampCoversANarrowBoostBetweenGridPoints() {
        for (freq in listOf(61f, 1033f, 3377f, 9871f)) {
            val band = EqBand(freqHz = freq, gainDb = 9f, q = EqBand.MAX_Q)
            assertEquals(-9f, DspCurveMath.computeAutoPreampDb(listOf(band)), 0.05f)
        }
    }

    @Test
    fun bandClampingHandlesNonFiniteAndOutOfRangeValues() {
        val dirty = EqBand(freqHz = Float.NaN, gainDb = 99f, q = -5f)
        val clean = dirty.clamped()
        assertEquals(1000f, clean.freqHz, 1e-4f)
        assertEquals(EqBand.MAX_GAIN_DB, clean.gainDb, 1e-4f)
        assertEquals(EqBand.MIN_Q, clean.q, 1e-4f)
    }

    @Test
    fun crossfeedAndLimiterMarkConfigEngagedAndBuildSummary() {
        val cfg = DspConfig(crossfeed = CrossfeedMode.BS2B, limiterEnabled = true)
        assertTrue(cfg.isEngaged())
        assertEquals("BS2B · Limiter", cfg.summaryLabel())
    }

    @Test
    fun nativeDspWrapperIsSafeWithoutNativeLibInJvmTests() {
        val engine = NativeDspEngine()
        engine.use {
            it.configure(48000.0, 2)
            it.applyConfig(DspConfig(eqEnabled = true, crossfeed = CrossfeedMode.CHU_MOY))
            val samples = FloatArray(16) { 0.5f }
            assertFalse(it.processFloat(samples, 8, 2))
            assertFalse(it.isEngaged())
        }
    }
}
