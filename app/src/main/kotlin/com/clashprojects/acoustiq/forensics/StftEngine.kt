package com.clashprojects.acoustiq.forensics

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class DspResult(
    val cutoffKhz: Double,
    val slopeDropDb: Double,
    val score: Int,
    val verdict: String,
    val status: ForensicStatus,
    val isFake24: Boolean,
    val spectrumBands: List<Float>,
    val spectrogramMatrix: List<List<Float>>,
    val displayMaxKhz: Double,
)

/**
 * Pure Kotlin STFT spectral forensic analyzer (zero Android dependencies).
 *
 * 1:1 mathematical port of AcoustiQ's Cooley-Tukey Radix-2 FFT + Welch PSD cutoff engine:
 * 1. Computes Hann-windowed 2048-sample FFT slices and linear Power Spectral Density.
 * 2. Averages linear power across slices for true Welch PSD in dB.
 * 3. Determines reference mid-band acoustic energy (1 kHz - 5 kHz) and detects cutoff at
 *    `(midEnergy - 38 dB)` with 3-consecutive-bin validation.
 * 4. Measures brickwall roll-off steepness and psychoacoustic subband holes (15 kHz - 21 kHz).
 * 5. Scores continuity from 10 to 99 with Hi-Res integrity and zero-padded 24-bit guards.
 */
object StftEngine {

    const val FFT_SIZE = 2048
    private const val HALF_SIZE = FFT_SIZE / 2
    private const val MIN_POWER = 1e-12

    fun unverifiedResult(): DspResult = DspResult(
        cutoffKhz = 0.0,
        slopeDropDb = 0.0,
        score = 0,
        verdict = "Audio stream decode error (File unreadable or corrupt)",
        status = ForensicStatus.UNVERIFIED,
        isFake24 = false,
        spectrumBands = List(128) { 0.05f },
        spectrogramMatrix = emptyList(),
        displayMaxKhz = 24.0,
    )

    fun analyzePcm(
        rawSamples: FloatArray,
        sampleRate: Int,
        statedBitDepth: Int = 16,
        isFake24: Boolean = false,
    ): DspResult {
        if (rawSamples.size < FFT_SIZE || sampleRate <= 0) {
            return unverifiedResult()
        }

        val nyquistKhz = sampleRate / 2000.0
        val numSlices = rawSamples.size / FFT_SIZE

        val accumPower = DoubleArray(HALF_SIZE)
        val sliceDbList = ArrayList<DoubleArray>(numSlices)

        val window = hannWindow(FFT_SIZE)
        val sliceWork = DoubleArray(FFT_SIZE)

        for (s in 0 until numSlices) {
            val base = s * FFT_SIZE
            for (i in 0 until FFT_SIZE) {
                sliceWork[i] = rawSamples[base + i].toDouble() * window[i]
            }
            val powerSlice = computePowerSliceFromWindowed(sliceWork, sampleRate)
            val psdDbSlice = DoubleArray(HALF_SIZE)
            for (i in 0 until HALF_SIZE) {
                accumPower[i] += powerSlice[i]
                val safePower = max(powerSlice[i], MIN_POWER)
                psdDbSlice[i] = 10.0 * log10(safePower)
            }
            sliceDbList += psdDbSlice
        }

        val welchPsdDb = DoubleArray(HALF_SIZE)
        val invSlices = if (numSlices > 0) 1.0 / numSlices else 1.0
        for (i in 0 until HALF_SIZE) {
            val avgPower = max(accumPower[i] * invSlices, MIN_POWER)
            welchPsdDb[i] = 10.0 * log10(avgPower)
        }

        val binWidthKhz = nyquistKhz / HALF_SIZE

        // Reference band (1 kHz - 5 kHz) median energy
        val idx1k = (1.0 / binWidthKhz).roundToInt().coerceIn(0, HALF_SIZE - 1)
        val idx5k = (5.0 / binWidthKhz).roundToInt().coerceIn(0, HALF_SIZE - 1)
        val midBand = ArrayList<Double>(max(1, idx5k - idx1k + 1))
        for (i in idx1k..idx5k) {
            midBand += welchPsdDb[i]
        }
        midBand.sort()
        val midEnergy = if (midBand.isNotEmpty()) midBand[midBand.size / 2] else -40.0

        // Cutoff detection at (midEnergy - 38 dB) with 3-consecutive-bin guard
        val thresholdDb = midEnergy - 38.0
        var cutoffIdx = HALF_SIZE - 1
        for (i in (HALF_SIZE - 3) downTo 2) {
            if (welchPsdDb[i] >= thresholdDb &&
                welchPsdDb[i - 1] >= thresholdDb &&
                welchPsdDb[i - 2] >= thresholdDb
            ) {
                cutoffIdx = i
                break
            }
        }

        val rawCutoffKhz = ((cutoffIdx * binWidthKhz) * 10.0).roundToInt() / 10.0
        val cutoffKhz = rawCutoffKhz.coerceIn(min(10.0, nyquistKhz), nyquistKhz)

        // Brickwall roll-off slope between cutoff and cutoff + 1.5 kHz
        val idxCutoff = (cutoffKhz / binWidthKhz).roundToInt().coerceIn(0, HALF_SIZE - 1)
        val idxAfter = ((cutoffKhz + 1.5) / binWidthKhz).roundToInt().coerceIn(0, HALF_SIZE - 1)
        val energyAtCutoff = welchPsdDb[idxCutoff]
        val energyAfter = welchPsdDb[idxAfter]
        val slopeDropDb = (((energyAtCutoff - energyAfter).coerceIn(0.0, 60.0)) * 10.0).roundToInt() / 10.0

        // Psychoacoustic spectral holes in 15 - 21 kHz
        val idx15k = (15.0 / binWidthKhz).roundToInt().coerceIn(0, HALF_SIZE - 1)
        val idx21k = (min(21.0, nyquistKhz) / binWidthKhz).roundToInt().coerceIn(0, HALF_SIZE - 1)
        var emptyBins = 0
        var totalHiBins = 0
        val holeThreshold = midEnergy - 48.0
        if (idx21k >= idx15k) {
            for (i in idx15k..idx21k) {
                totalHiBins++
                if (welchPsdDb[i] < holeThreshold) {
                    emptyBins++
                }
            }
        }
        val emptySubbandsRatio = if (totalHiBins > 0) emptyBins.toDouble() / totalHiBins else 0.0

        val displayMaxKhz = max(
            cutoffKhz,
            if (cutoffKhz > 23.5 && nyquistKhz > 24.0) nyquistKhz else min(nyquistKhz, 24.0),
        )
        val maxDisplayBin = min(
            HALF_SIZE,
            max(1, ((displayMaxKhz / nyquistKhz) * HALF_SIZE).roundToInt()),
        )

        // 96x96 Spectrogram matrix + adaptive dynamic range scaling (15th percentile to max)
        val targetCols = 96
        val targetRows = 96
        val colStep = max(1, (numSlices - 1) / targetCols)
        val binStep = max(1, maxDisplayBin / targetRows)

        val rawMatrix = ArrayList<DoubleArray>(targetCols)
        val allDb = ArrayList<Double>(targetCols * targetRows)

        for (s in 0 until numSlices) {
            if (s % colStep == 0 && rawMatrix.size < targetCols) {
                val psdSlice = sliceDbList[s]
                val rowEnergies = DoubleArray(targetRows)
                for (r in 0 until targetRows) {
                    var sumDb = 0.0
                    val startB = r * binStep
                    var count = 0
                    var k = 0
                    while (k < binStep && (startB + k) < maxDisplayBin) {
                        sumDb += psdSlice[startB + k]
                        count++
                        k++
                    }
                    val avgDb = if (count > 0) sumDb / count else -120.0
                    rowEnergies[r] = avgDb
                    allDb += avgDb
                }
                rawMatrix += rowEnergies
            }
        }

        allDb.sort()
        val vmin = if (allDb.isNotEmpty()) allDb[floor(allDb.size * 0.15).toInt()] else -100.0
        val vmax = if (allDb.isNotEmpty()) allDb.last() else -20.0
        val dynamicRange = max(30.0, vmax - vmin)

        val spectrogramMatrix = ArrayList<List<Float>>(targetCols)
        for (col in rawMatrix) {
            val scaled = List(col.size) { idx ->
                ((col[idx] - vmin) / dynamicRange).toFloat().coerceIn(0.02f, 1.0f)
            }
            spectrogramMatrix += scaled
        }
        while (spectrogramMatrix.size < targetCols) {
            spectrogramMatrix += if (spectrogramMatrix.isNotEmpty()) {
                spectrogramMatrix.last().toList()
            } else {
                List(targetRows) { 0.04f }
            }
        }

        // Continuous dynamic forensic scoring (10..99)
        val baseScore = when {
            cutoffKhz >= 21.0 -> {
                val nyquistRange = max(1.0, nyquistKhz - 21.0)
                val progress = ((cutoffKhz - 21.0) / nyquistRange).coerceIn(0.0, 1.0)
                95.0 + 4.0 * progress
            }
            cutoffKhz >= 18.5 -> {
                val progress = (cutoffKhz - 18.5) / 2.5
                78.0 + 17.0 * progress
            }
            cutoffKhz >= 16.0 -> {
                val progress = (cutoffKhz - 16.0) / 2.5
                38.0 + 40.0 * progress
            }
            else -> {
                val progress = max(0.0, (cutoffKhz - 10.0) / 6.0)
                10.0 + 28.0 * min(1.0, progress)
            }
        }

        val penaltyBrickwall = min(18.0, max(0.0, (slopeDropDb - 14.0) * 0.75))
        val penaltyHoles = min(15.0, max(0.0, (emptySubbandsRatio - 0.05) * 60.0))
        val rawScore = baseScore - penaltyBrickwall - penaltyHoles

        var score: Int
        var verdict: String
        var status: ForensicStatus

        if (sampleRate > 48000) {
            val rateKhz = sampleRate / 1000
            when {
                cutoffKhz < 22.5 -> {
                    score = rawScore.coerceIn(10.0, 30.0).roundToInt()
                    verdict = "Upscaled Hi-Res ($rateKhz kHz · ${formatOneDecimal(cutoffKhz)} kHz cutoff)"
                    status = ForensicStatus.FAKE
                }
                cutoffKhz < 24.0 -> {
                    score = rawScore.coerceIn(10.0, 55.0).roundToInt()
                    verdict = "Early Cutoff (${formatOneDecimal(cutoffKhz)} kHz shelf)"
                    status = ForensicStatus.SUSPICIOUS
                }
                else -> {
                    score = rawScore.coerceIn(10.0, 99.0).roundToInt()
                    verdict = "Hi-Res Studio Master ($rateKhz kHz)"
                    status = ForensicStatus.GENUINE
                }
            }
        } else {
            score = rawScore.coerceIn(10.0, 99.0).roundToInt()
            val cStr = formatOneDecimal(cutoffKhz)
            when {
                score >= 90 -> {
                    verdict = "Studio Master · Full Bandwidth ($cStr kHz)"
                    status = ForensicStatus.GENUINE
                }
                score >= 80 -> {
                    verdict = "Lossless ($cStr kHz roll-off)"
                    status = ForensicStatus.GENUINE
                }
                score >= 65 -> {
                    verdict = "Likely 320 kbps Upscale ($cStr kHz cutoff)"
                    status = ForensicStatus.SUSPICIOUS
                }
                score >= 50 -> {
                    verdict = "Suspect Lossy Upscale ($cStr kHz cutoff)"
                    status = ForensicStatus.SUSPICIOUS
                }
                score >= 30 -> {
                    verdict = "Likely Lossy Transcode ($cStr kHz cutoff)"
                    status = ForensicStatus.FAKE
                }
                else -> {
                    verdict = "Heavy Compression Upscale ($cStr kHz)"
                    status = ForensicStatus.FAKE
                }
            }
        }

        if (isFake24) {
            score = (score * 0.75).roundToInt().coerceIn(10, 99)
            verdict = "Zero-Padded 24-bit · $verdict"
            status = ForensicStatus.FAKE
        }

        // 128 normalized Welch spectrum bands
        val numBands = 128
        val bandStep = max(1, maxDisplayBin / numBands)
        val bands = List(numBands) { b ->
            var sum = 0.0
            val start = b * bandStep
            var count = 0
            var k = 0
            while (k < bandStep && (start + k) < maxDisplayBin) {
                sum += welchPsdDb[start + k]
                count++
                k++
            }
            val avgDb = if (count > 0) sum / count else -120.0
            ((avgDb - vmin) / dynamicRange).toFloat().coerceIn(0.04f, 1.0f)
        }

        return DspResult(
            cutoffKhz = cutoffKhz,
            slopeDropDb = slopeDropDb,
            score = score,
            verdict = verdict,
            status = status,
            isFake24 = isFake24,
            spectrumBands = bands,
            spectrogramMatrix = spectrogramMatrix,
            displayMaxKhz = displayMaxKhz,
        )
    }

    internal fun computePowerSlice(samples: FloatArray, sampleRate: Int): DoubleArray {
        val window = hannWindow(FFT_SIZE)
        val real = DoubleArray(FFT_SIZE) { i ->
            (if (i < samples.size) samples[i].toDouble() else 0.0) * window[i]
        }
        return computePowerSliceFromWindowed(real, sampleRate)
    }

    private fun computePowerSliceFromWindowed(windowedReal: DoubleArray, sampleRate: Int): DoubleArray {
        val real = windowedReal.copyOf()
        val imag = DoubleArray(FFT_SIZE)
        cooleyTukeyFft(real, imag, FFT_SIZE)

        val scale = FFT_SIZE.toDouble() * sampleRate.toDouble()
        return DoubleArray(HALF_SIZE) { i ->
            (real[i] * real[i] + imag[i] * imag[i]) / scale
        }
    }

    /** In-place iterative Radix-2 Cooley-Tukey FFT. Exposed internally for direct math verification. */
    internal fun cooleyTukeyFft(real: DoubleArray, imag: DoubleArray, n: Int) {
        var j = 0
        for (i in 0 until n - 1) {
            if (i < j) {
                val tr = real[i]
                real[i] = real[j]
                real[j] = tr

                val ti = imag[i]
                imag[i] = imag[j]
                imag[j] = ti
            }
            var k = n / 2
            while (k <= j) {
                j -= k
                k /= 2
            }
            j += k
        }

        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            val wLenReal = cos(ang)
            val wLenImag = sin(ang)

            var i = 0
            while (i < n) {
                var wReal = 1.0
                var wImag = 0.0
                val halfLen = len / 2

                for (k in 0 until halfLen) {
                    val u = i + k
                    val v = u + halfLen

                    val vr = real[v] * wReal - imag[v] * wImag
                    val vi = real[v] * wImag + imag[v] * wReal

                    real[v] = real[u] - vr
                    imag[v] = imag[u] - vi
                    real[u] += vr
                    imag[u] += vi

                    val nextWReal = wReal * wLenReal - wImag * wLenImag
                    wImag = wReal * wLenImag + wImag * wLenReal
                    wReal = nextWReal
                }
                i += len
            }
            len = len shl 1
        }
    }

    private fun hannWindow(size: Int): DoubleArray = DoubleArray(size) { i ->
        0.5 * (1.0 - cos((2.0 * PI * i) / (size - 1)))
    }

    private fun formatOneDecimal(value: Double): String {
        val tenths = (value * 10.0).roundToInt()
        val whole = tenths / 10
        val frac = kotlin.math.abs(tenths % 10)
        return "$whole.$frac"
    }
}
