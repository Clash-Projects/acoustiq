package com.clashprojects.acoustiq.dsp

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class EqFilterType(val nativeId: Int, val label: String) {
    PEAKING(0, "Peak"),
    LOW_SHELF(1, "Low Shelf"),
    HIGH_SHELF(2, "High Shelf"),
    LOW_PASS(3, "Low Pass"),
    HIGH_PASS(4, "High Pass"),
}

enum class CrossfeedMode(val nativeId: Int, val label: String, val summary: String) {
    OFF(0, "Off", "Pure stereo separation"),
    BS2B(1, "BS2B", "Balanced headphone blend (700 Hz, -4.5 dB)"),
    CHU_MOY(2, "Chu Moy", "Gentle classic blend (700 Hz, -6.0 dB)"),
    JAN_MEIER(3, "Jan Meier", "Subtle studio blend (650 Hz, -9.5 dB)"),
    SPEAKER_ANGLE(4, "Speaker Angle", "Wider room simulation (850 Hz, -3.5 dB)"),
}

enum class DitherMode(val nativeId: Int, val label: String, val summary: String) {
    AUTO(0, "Auto", "TPDF dither only when stepping down to 16-bit"),
    OFF(1, "Off", "Round directly without adding dither noise"),
    TPDF(2, "TPDF", "Clean triangular dither on 16-bit and 24-bit output"),
    NOISE_SHAPED(3, "Noise-Shaped", "Pushes dither energy toward higher frequencies"),
}

data class EqBand(
    val freqHz: Float,
    val gainDb: Float = 0f,
    val q: Float = 1.414f,
    val type: EqFilterType = EqFilterType.PEAKING,
    val enabled: Boolean = true,
) {
    fun clamped(): EqBand = copy(
        freqHz = if (freqHz.isFinite()) freqHz.coerceIn(10f, 24000f) else 1000f,
        gainDb = if (gainDb.isFinite()) gainDb.coerceIn(MIN_GAIN_DB, MAX_GAIN_DB) else 0f,
        q = if (q.isFinite()) q.coerceIn(MIN_Q, MAX_Q) else 1.414f,
    )

    fun isActive(): Boolean {
        if (!enabled) return false
        return type == EqFilterType.LOW_PASS ||
            type == EqFilterType.HIGH_PASS ||
            abs(gainDb) >= FLAT_EPSILON_DB
    }

    companion object {
        const val MIN_GAIN_DB = -24f
        const val MAX_GAIN_DB = 24f
        const val MIN_Q = 0.1f
        const val MAX_Q = 20f
        const val FLAT_EPSILON_DB = 0.01f
    }
}

data class DspConfig(
    val eqEnabled: Boolean = false,
    val manualPreampDb: Float = 0f,
    val autoPreamp: Boolean = true,
    val bands: List<EqBand> = defaultIsoBands(),
    val crossfeed: CrossfeedMode = CrossfeedMode.OFF,
    val limiterEnabled: Boolean = false,
    val limiterCeilingDbfs: Float = DEFAULT_LIMITER_CEILING_DBFS,
    val dither: DitherMode = DitherMode.AUTO,
) {
    fun effectivePreampDb(sampleRateHz: Double = 48000.0): Float {
        if (!eqEnabled) return 0f
        val autoHeadroom = if (autoPreamp) DspCurveMath.computeAutoPreampDb(bands, sampleRateHz) else 0f
        val safeManual = if (manualPreampDb.isFinite()) manualPreampDb else 0f
        return (safeManual + autoHeadroom).coerceIn(MIN_PREAMP_DB, MAX_PREAMP_DB)
    }

    fun isEngaged(sampleRateHz: Double = 48000.0): Boolean {
        val eqActive = eqEnabled && (
            abs(effectivePreampDb(sampleRateHz)) >= EqBand.FLAT_EPSILON_DB ||
                bands.take(MAX_EQ_BANDS).any { it.isActive() }
            )
        return eqActive || crossfeed != CrossfeedMode.OFF || limiterEnabled
    }

    fun summaryLabel(): String {
        val parts = buildList {
            if (eqEnabled && bands.take(MAX_EQ_BANDS).any { it.isActive() }) add("EQ")
            if (crossfeed != CrossfeedMode.OFF) add(crossfeed.label)
            if (limiterEnabled) add("Limiter")
        }
        return if (parts.isEmpty()) "Bypassed" else parts.joinToString(" · ")
    }

    companion object {
        const val MAX_EQ_BANDS = 10
        const val MIN_PREAMP_DB = -24f
        const val MAX_PREAMP_DB = 12f
        const val DEFAULT_LIMITER_CEILING_DBFS = -0.3f

        val ISO_FREQUENCIES_HZ: FloatArray = floatArrayOf(
            31f, 63f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f,
        )

        fun defaultIsoBands(): List<EqBand> = ISO_FREQUENCIES_HZ.mapIndexed { idx, freq ->
            val type = when (idx) {
                0 -> EqFilterType.LOW_SHELF
                ISO_FREQUENCIES_HZ.lastIndex -> EqFilterType.HIGH_SHELF
                else -> EqFilterType.PEAKING
            }
            val q = if (type == EqFilterType.PEAKING) 1.414f else 0.707f
            EqBand(freqHz = freq, gainDb = 0f, q = q, type = type, enabled = true)
        }
    }
}

/**
 * Pure Kotlin RBJ biquad math mirror of DspChain.cpp for unit tests and fast curve previews
 * when native libraries are unavailable.
 */
object DspCurveMath {
    data class BiquadCoeffs(
        val b0: Double = 1.0,
        val b1: Double = 0.0,
        val b2: Double = 0.0,
        val a1: Double = 0.0,
        val a2: Double = 0.0,
    )

    private const val MIN_FREQ_HZ = 10.0
    private const val AUTO_PREAMP_GRID_POINTS = 128

    fun computeBiquad(
        type: EqFilterType,
        sampleRateHz: Double,
        freqHz: Double,
        gainDb: Double,
        q: Double,
    ): BiquadCoeffs {
        val fs = max(8000.0, sampleRateHz)
        val f0 = freqHz.coerceIn(MIN_FREQ_HZ, max(MIN_FREQ_HZ, fs * 0.49))
        val safeQ = q.coerceIn(EqBand.MIN_Q.toDouble(), EqBand.MAX_Q.toDouble())
        val safeGain = gainDb.coerceIn(EqBand.MIN_GAIN_DB.toDouble(), EqBand.MAX_GAIN_DB.toDouble())

        val isGainFilter = type == EqFilterType.PEAKING ||
            type == EqFilterType.LOW_SHELF ||
            type == EqFilterType.HIGH_SHELF
        if (isGainFilter && abs(safeGain) < EqBand.FLAT_EPSILON_DB) {
            return BiquadCoeffs()
        }

        val w0 = 2.0 * PI * f0 / fs
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / (2.0 * safeQ)
        val a = 10.0.pow(safeGain / 40.0)

        val b0: Double
        val b1: Double
        val b2: Double
        val a0: Double
        val a1: Double
        val a2: Double

        when (type) {
            EqFilterType.PEAKING -> {
                b0 = 1.0 + alpha * a
                b1 = -2.0 * cosW0
                b2 = 1.0 - alpha * a
                a0 = 1.0 + alpha / a
                a1 = -2.0 * cosW0
                a2 = 1.0 - alpha / a
            }
            EqFilterType.LOW_SHELF -> {
                val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
                b0 = a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)
                b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)
                b2 = a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)
                a0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
                a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW0)
                a2 = (a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha
            }
            EqFilterType.HIGH_SHELF -> {
                val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
                b0 = a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)
                b1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)
                b2 = a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)
                a0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
                a1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW0)
                a2 = (a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha
            }
            EqFilterType.LOW_PASS -> {
                b0 = (1.0 - cosW0) * 0.5
                b1 = 1.0 - cosW0
                b2 = (1.0 - cosW0) * 0.5
                a0 = 1.0 + alpha
                a1 = -2.0 * cosW0
                a2 = 1.0 - alpha
            }
            EqFilterType.HIGH_PASS -> {
                b0 = (1.0 + cosW0) * 0.5
                b1 = -(1.0 + cosW0)
                b2 = (1.0 + cosW0) * 0.5
                a0 = 1.0 + alpha
                a1 = -2.0 * cosW0
                a2 = 1.0 - alpha
            }
        }

        if (abs(a0) < 1e-12 || !a0.isFinite()) return BiquadCoeffs()
        return BiquadCoeffs(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
    }

    fun magnitudeDb(c: BiquadCoeffs, sampleRateHz: Double, freqHz: Double): Double {
        val fs = max(8000.0, sampleRateHz)
        val w = 2.0 * PI * freqHz.coerceIn(MIN_FREQ_HZ, max(MIN_FREQ_HZ, fs * 0.49)) / fs
        val cw = cos(w)
        val sw = sin(w)
        val c2w = cos(2.0 * w)
        val s2w = sin(2.0 * w)

        val numRe = c.b0 + c.b1 * cw + c.b2 * c2w
        val numIm = -(c.b1 * sw + c.b2 * s2w)
        val denRe = 1.0 + c.a1 * cw + c.a2 * c2w
        val denIm = -(c.a1 * sw + c.a2 * s2w)

        val numSq = numRe * numRe + numIm * numIm
        val denSq = denRe * denRe + denIm * denIm
        if (denSq <= 1e-18 || numSq <= 1e-18) return -120.0
        return 10.0 * log10(numSq / denSq)
    }

    fun computeAutoPreampDb(bands: List<EqBand>, sampleRateHz: Double = 48000.0): Float {
        val enabled = bands.take(DspConfig.MAX_EQ_BANDS).filter { it.enabled }.map { it.clamped() }
        val active = enabled.map { computeBiquad(it.type, sampleRateHz, it.freqHz.toDouble(), it.gainDb.toDouble(), it.q.toDouble()) }
        if (active.isEmpty()) return 0f

        val fs = max(8000.0, sampleRateHz)
        val fMin = 20.0
        val fMax = min(20000.0, fs * 0.48)
        val logRatio = ln(fMax / fMin)
        var maxPeakDb = 0.0
        fun measure(freq: Double) {
            var total = 0.0
            for (c in active) total += magnitudeDb(c, fs, freq)
            if (total > maxPeakDb) maxPeakDb = total
        }
        for (p in 0 until AUTO_PREAMP_GRID_POINTS) {
            val t = p.toDouble() / (AUTO_PREAMP_GRID_POINTS - 1)
            measure(fMin * exp(t * logRatio))
        }
        // A narrow boost fits between two grid points, so its own centre is measured too.
        for (band in enabled) measure(band.freqHz.toDouble())
        return (-maxPeakDb).coerceIn(DspConfig.MIN_PREAMP_DB.toDouble(), 0.0).toFloat()
    }

    fun computeResponseDb(
        config: DspConfig,
        sampleRateHz: Double,
        freqsHz: FloatArray,
    ): FloatArray {
        val out = FloatArray(freqsHz.size)
        if (!config.eqEnabled) return out
        val preamp = config.effectivePreampDb(sampleRateHz).toDouble()
        val active = config.bands.take(DspConfig.MAX_EQ_BANDS)
            .filter { it.enabled }
            .map { b ->
                val safe = b.clamped()
                computeBiquad(safe.type, sampleRateHz, safe.freqHz.toDouble(), safe.gainDb.toDouble(), safe.q.toDouble())
            }
        for (i in freqsHz.indices) {
            var total = preamp
            val f = freqsHz[i].toDouble()
            for (c in active) total += magnitudeDb(c, sampleRateHz, f)
            out[i] = total.toFloat()
        }
        return out
    }
}
