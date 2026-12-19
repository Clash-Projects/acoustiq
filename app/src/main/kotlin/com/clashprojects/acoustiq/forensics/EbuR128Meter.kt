package com.clashprojects.acoustiq.forensics

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan

/**
 * Pure Kotlin ITU-R BS.1770-4 / EBU R128 integrated loudness (`LUFS`) and 4x oversampled
 * True Peak (`dBTP`) meter (zero Android dependencies).
 */
class EbuR128Meter(
    private val sampleRate: Int,
    private val channels: Int,
) {
    private class Biquad(
        private val b0: Double,
        private val b1: Double,
        private val b2: Double,
        private val a1: Double,
        private val a2: Double,
    ) {
        private var z1 = 0.0
        private var z2 = 0.0

        fun process(x: Double): Double {
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y
        }
    }

    private val safeRate = sampleRate.coerceAtLeast(8_000)
    private val safeChannels = channels.coerceIn(1, 8)
    private val stepSamples = max(1, safeRate / 10) // 100 ms gating step

    private val preFilters = Array(safeChannels) { createPreFilter(safeRate) }
    private val rlbFilters = Array(safeChannels) { createRlbFilter(safeRate) }

    // 4x polyphase FIR (4 phases x 12 taps) for True Peak oversampling
    private val truePeakHistory = Array(safeChannels) { FloatArray(TP_TAPS) }
    private var tpCursor = 0
    private var maxTruePeakLinear = 0f

    private var stepEnergySum = 0.0
    private var stepSampleCount = 0
    private val stepEnergies = ArrayList<Double>(2048)
    private val blockPowers = ArrayList<Double>(2048)

    fun add(interleaved: FloatArray, frameCount: Int) {
        for (f in 0 until frameCount) {
            val base = f * safeChannels
            var frameWeightedSq = 0.0

            for (ch in 0 until safeChannels) {
                val sample = interleaved[base + ch]
                updateTruePeak(ch, sample)

                val pre = preFilters[ch].process(sample.toDouble())
                val filtered = rlbFilters[ch].process(pre)
                val weight = if (ch >= 3 && safeChannels >= 5) 1.41 else 1.0
                frameWeightedSq += weight * filtered * filtered
            }

            tpCursor = (tpCursor + 1) % TP_TAPS
            stepEnergySum += frameWeightedSq
            stepSampleCount++

            if (stepSampleCount >= stepSamples) {
                val meanStepPower = stepEnergySum / stepSampleCount
                stepEnergies += meanStepPower
                if (stepEnergies.size >= 4) {
                    val idx = stepEnergies.lastIndex
                    val blockPower = (
                        stepEnergies[idx - 3] +
                            stepEnergies[idx - 2] +
                            stepEnergies[idx - 1] +
                            stepEnergies[idx]
                        ) * 0.25
                    blockPowers += blockPower
                }
                stepEnergySum = 0.0
                stepSampleCount = 0
            }
        }
    }

    fun integratedLufs(): Float {
        if (blockPowers.isEmpty()) {
            // Fallback for ultra-short clips (< 400 ms)
            val fallbackPower = if (stepEnergies.isNotEmpty()) {
                stepEnergies.average()
            } else if (stepSampleCount > 0) {
                stepEnergySum / stepSampleCount
            } else {
                0.0
            }
            return if (fallbackPower > 1e-10) {
                (-0.691 + 10.0 * log10(fallbackPower)).toFloat().coerceIn(-70f, 0f)
            } else {
                -70f
            }
        }

        // Gate 1: Absolute threshold at -70 LUFS
        val absGatePower = 10.0.pow((-70.0 + 0.691) / 10.0)
        var absSum = 0.0
        var absCount = 0
        for (p in blockPowers) {
            if (p > absGatePower) {
                absSum += p
                absCount++
            }
        }
        if (absCount == 0) return -70f

        // Gate 2: Relative threshold at (ungated - 10 LU)
        val absAvgPower = absSum / absCount
        val relThresholdLufs = (-0.691 + 10.0 * log10(absAvgPower)) - 10.0
        val relGatePower = 10.0.pow((relThresholdLufs + 0.691) / 10.0)

        var relSum = 0.0
        var relCount = 0
        for (p in blockPowers) {
            if (p > absGatePower && p > relGatePower) {
                relSum += p
                relCount++
            }
        }
        if (relCount == 0) return -70f

        val gatedPower = relSum / relCount
        return if (gatedPower > 1e-10) {
            (-0.691 + 10.0 * log10(gatedPower)).toFloat().coerceIn(-70f, 5f)
        } else {
            -70f
        }
    }

    fun truePeakDbtp(): Float {
        return if (maxTruePeakLinear > 1e-7f) {
            (20f * log10(maxTruePeakLinear)).coerceIn(-96f, 12f)
        } else {
            -96f
        }
    }

    private fun updateTruePeak(ch: Int, sample: Float) {
        val hist = truePeakHistory[ch]
        hist[tpCursor] = sample
        val absDirect = abs(sample)
        if (absDirect > maxTruePeakLinear) maxTruePeakLinear = absDirect

        // Evaluate the 3 fractional sub-sample phases (0.25, 0.50, 0.75)
        for (phase in 1..3) {
            val coeffs = POLYPHASE_4X[phase]
            var acc = 0f
            var idx = tpCursor
            for (k in 0 until TP_TAPS) {
                acc += hist[idx] * coeffs[k]
                idx = if (idx == 0) TP_TAPS - 1 else idx - 1
            }
            val absInterp = abs(acc)
            if (absInterp > maxTruePeakLinear) maxTruePeakLinear = absInterp
        }
    }

    companion object {
        private const val TP_TAPS = 12

        // 48-tap (4x12) Kaiser-windowed sinc polyphase coefficients for 4x True Peak interpolation
        private val POLYPHASE_4X: Array<FloatArray> by lazy {
            val phases = Array(4) { FloatArray(TP_TAPS) }
            val halfSpan = TP_TAPS / 2.0
            for (phase in 0 until 4) {
                val frac = phase / 4.0
                var sum = 0.0
                for (k in 0 until TP_TAPS) {
                    val x = (k - (halfSpan - 1.0)) - frac
                    val sinc = if (abs(x) < 1e-9) 1.0 else sin(PI * x) / (PI * x)
                    val wArg = (k - frac + 0.5) / TP_TAPS
                    val window = 0.5 * (1.0 - cos(2.0 * PI * wArg.coerceIn(0.0, 1.0)))
                    val v = sinc * window
                    phases[phase][k] = v.toFloat()
                    sum += v
                }
                if (abs(sum) > 1e-9) {
                    for (k in 0 until TP_TAPS) {
                        phases[phase][k] = (phases[phase][k] / sum).toFloat()
                    }
                }
            }
            phases
        }

        private fun createPreFilter(fs: Int): Biquad {
            val f0 = 1681.974450955533
            val gDb = 3.999843853973347
            val q = 0.7071752369554196
            val k = tan(PI * f0 / fs)
            val vh = 10.0.pow(gDb / 20.0)
            val vb = vh.pow(0.4996667741545416)
            val a0 = 1.0 + k / q + k * k
            return Biquad(
                b0 = (vh + vb * k / q + k * k) / a0,
                b1 = 2.0 * (k * k - vh) / a0,
                b2 = (vh - vb * k / q + k * k) / a0,
                a1 = 2.0 * (k * k - 1.0) / a0,
                a2 = (1.0 - k / q + k * k) / a0,
            )
        }

        private fun createRlbFilter(fs: Int): Biquad {
            val f0 = 38.13547087602444
            val q = 0.5003270373238773
            val k = tan(PI * f0 / fs)
            val a0 = 1.0 + k / q + k * k
            // BS.1770-4 specifies exact unity high-pass numerator {1, -2, 1} unscaled by a0
            return Biquad(
                b0 = 1.0,
                b1 = -2.0,
                b2 = 1.0,
                a1 = 2.0 * (k * k - 1.0) / a0,
                a2 = (1.0 - k / q + k * k) / a0,
            )
        }
    }
}
