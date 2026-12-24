package com.clashprojects.acoustiq.forensics

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class TrackVerdictKind {
    GENUINE,
    SUSPICIOUS,
    FAKE,
    UNCLEAR,
    LOSSY_EXPECTED,
}

enum class SpectrogramScale { LOG, LINEAR }
enum class SpectrogramChannel { ALL, LEFT, RIGHT }

data class SpectrogramData(
    val columns: Int,
    val rows: Int,
    val nyquistHz: Float,
    val logAll: ByteArray,
    val linAll: ByteArray,
    val logLeft: ByteArray? = null,
    val linLeft: ByteArray? = null,
    val logRight: ByteArray? = null,
    val linRight: ByteArray? = null,
) {
    fun grid(channel: SpectrogramChannel, scale: SpectrogramScale): ByteArray? = when (channel) {
        SpectrogramChannel.ALL -> if (scale == SpectrogramScale.LOG) logAll else linAll
        SpectrogramChannel.LEFT -> if (scale == SpectrogramScale.LOG) logLeft else linLeft
        SpectrogramChannel.RIGHT -> if (scale == SpectrogramScale.LOG) logRight else linRight
    }

    companion object {
        const val MIN_DB = -120f
        const val MAX_DB = 0f

        fun byteToDb(b: Byte): Float {
            val norm = (b.toInt() and 0xFF) / 255f
            return MIN_DB + norm * (MAX_DB - MIN_DB)
        }

        fun dbToByte(db: Float): Byte {
            val norm = ((db - MIN_DB) / (MAX_DB - MIN_DB)).coerceIn(0f, 1f)
            return (norm * 255f).roundToInt().coerceIn(0, 255).toByte()
        }
    }
}

data class WholeTrackReport(
    val title: String,
    val artist: String,
    val album: String,
    val filePath: String,
    val uri: String,
    val formatLabel: String,
    val isLossless: Boolean,
    val sampleRate: Int,
    val statedBitDepth: Int,
    val effectiveBitDepth: Int,
    val channels: Int,
    val durationMs: Long,
    val bitrateKbps: Int,
    val fileSizeBytes: Long,
    val verdictKind: TrackVerdictKind,
    val verdictTitle: String,
    val verdictDetail: String,
    val purityScore: Int,
    val cutoffHz: Float?,
    val reachHz: Float,
    val slopeDbPerKhz: Float,
    val dynamicRangeDb: Int,
    val loudnessLufs: Float,
    val peakDb: Float,
    val clippedRuns: Int,
    val stereoCorrelation: Float?,
    val audioMd5: String?,
    val hasCover: Boolean,
    val hasLyrics: Boolean,
    val scanDurationMs: Long,
    val spectrogram: SpectrogramData,
)

/**
 * Pure Kotlin whole-track streaming spectral and mastering analyzer (zero Android dependencies).
 *
 * Uses an adaptive Blackman-Harris STFT (`4096`/`8192`/`16384` by sample rate), peak-hold +
 * average Welch spectra for brickwall cutoff detection, and per-sample dynamics/stereo meters.
 */
class WholeTrackAnalyzer(
    private val sampleRate: Int,
    private val channels: Int,
    expectedDurationMs: Long,
    private val isLossless: Boolean,
    private val statedBitDepth: Int,
) {
    companion object {
        const val COLUMNS = 160
        const val ROWS = 96
        private const val LOG_LOW_HZ = 20f
        private const val MAX_FRAMES_PER_COL = 14
        private const val LOSSY_CEILING_HZ = 20_500f
        private const val UPSAMPLED_CEILING_HZ = 24_500f
        private const val WALL_DB_SPAN = 19f
        private const val LOWEST_FLOOR_DB = -140f
        private const val SOUND_AT_TOP_DB = -110f
    }

    private val safeRate = sampleRate.coerceAtLeast(8_000)
    private val safeChannels = channels.coerceIn(1, 8)
    private val stereo = safeChannels >= 2

    private val fftSize = when {
        safeRate <= 48_000 -> 4_096
        safeRate <= 96_000 -> 8_192
        else -> 16_384
    }
    private val half = fftSize / 2
    private val mask = fftSize - 1
    private val nyquistHz = safeRate / 2f
    private val binHz = safeRate.toFloat() / fftSize

    private val expectedFrames = max(safeRate.toLong(), (expectedDurationMs.coerceAtLeast(1_000L) * safeRate) / 1_000L)
    private val hop = max(fftSize / 4, ceil(expectedFrames.toDouble() / (COLUMNS * MAX_FRAMES_PER_COL)).toInt())

    // Blackman-Harris 4-term window suppresses bass sidelobes so treble cutoffs stay sharp
    private val window = FloatArray(fftSize) { i ->
        val x = 2.0 * PI * i / (fftSize - 1)
        (0.35875 - 0.48829 * cos(x) + 0.14128 * cos(2 * x) - 0.01168 * cos(3 * x)).toFloat()
    }
    private val calibration = 1f / (window.sum() / 2f).let { it * it }
    private val re = FloatArray(fftSize)
    private val im = FloatArray(fftSize)
    private val cosTable = FloatArray(half) { cos(2.0 * PI * it / fftSize).toFloat() }
    private val sinTable = FloatArray(half) { sin(2.0 * PI * it / fftSize).toFloat() }
    private val reversed = IntArray(fftSize).also { table ->
        val bits = log2(fftSize.toDouble()).toInt()
        for (i in table.indices) table[i] = Integer.reverse(i) ushr (32 - bits)
    }

    private val leftRing = FloatArray(fftSize)
    private val rightRing = FloatArray(fftSize)
    private var written = 0L
    private var nextStart = 0L

    private val powerLeft = FloatArray(half + 1)
    private val powerRight = FloatArray(half + 1)
    private val powerAll = FloatArray(half + 1)
    private val avgPower = DoubleArray(half + 1)
    private val peakPower = FloatArray(half + 1)
    private var spectraCount = 0

    private val logLow = FloatArray(ROWS)
    private val logHigh = FloatArray(ROWS)
    private val linLow = FloatArray(ROWS)
    private val linHigh = FloatArray(ROWS)
    private val sums = Array(if (stereo) 6 else 2) { FloatArray(COLUMNS * ROWS) }
    private val colFrames = IntArray(COLUMNS)

    // Dynamics (Pleasurize / TT-DR 3s blocks), EBU R128 loudness, True Peak & stereo accumulators
    private val ebuMeter = EbuR128Meter(safeRate, safeChannels)
    private var totalFrames = 0L
    private var clipStreak = 0
    private var clippedRuns = 0
    private val drChannels = if (stereo) 2 else 1
    private val drBlockLength = safeRate * 3
    private var drBlockFill = 0
    private val drBlockPeak = FloatArray(drChannels)
    private val drBlockSq = DoubleArray(drChannels)
    private val drChannelPeaks = Array(drChannels) { ArrayList<Float>(128) }
    private val drChannelRms = Array(drChannels) { ArrayList<Float>(128) }

    private var sumL2 = 0.0
    private var sumR2 = 0.0
    private var sumLR = 0.0

    init {
        val ratio = (nyquistHz / LOG_LOW_HZ).toDouble()
        for (r in 0 until ROWS) {
            logLow[r] = (LOG_LOW_HZ * ratio.pow(r.toDouble() / ROWS)).toFloat() / binHz
            logHigh[r] = (LOG_LOW_HZ * ratio.pow((r + 1.0) / ROWS)).toFloat() / binHz
            linLow[r] = r * half.toFloat() / ROWS
            linHigh[r] = (r + 1) * half.toFloat() / ROWS
        }
    }

    val decodedMs: Long
        get() = totalFrames * 1_000L / safeRate

    fun add(interleaved: FloatArray, frameCount: Int) {
        ebuMeter.add(interleaved, frameCount)
        for (f in 0 until frameCount) {
            val base = f * safeChannels
            val l = interleaved[base]
            val r = if (stereo) interleaved[base + 1] else l

            val at = (written and mask.toLong()).toInt()
            leftRing[at] = l
            rightRing[at] = if (stereo) r else 0f
            written++
            if (written - nextStart == fftSize.toLong()) {
                analyzeFrame()
                nextStart += hop
            }

            val absL = abs(l)
            var framePeak = absL
            if (absL > drBlockPeak[0]) drBlockPeak[0] = absL
            drBlockSq[0] += l.toDouble() * l
            if (stereo) {
                val absR = abs(r)
                framePeak = max(framePeak, absR)
                if (absR > drBlockPeak[1]) drBlockPeak[1] = absR
                drBlockSq[1] += r.toDouble() * r
                sumL2 += l * l
                sumR2 += r * r
                sumLR += l * r
            }
            if (framePeak >= 0.9999f) {
                clipStreak++
                if (clipStreak == 3) clippedRuns++
            } else {
                clipStreak = 0
            }

            if (++drBlockFill == drBlockLength) closeDrBlock()
            totalFrames++
        }
    }

    private fun closeDrBlock() {
        if (drBlockFill <= 0) return
        for (c in 0 until drChannels) {
            drChannelPeaks[c] += drBlockPeak[c]
            // TT-DR scales RMS by sqrt(2) so a full-scale sine reads DR 0
            drChannelRms[c] += sqrt(2.0 * drBlockSq[c] / drBlockFill).toFloat()
            drBlockPeak[c] = 0f
            drBlockSq[c] = 0.0
        }
        drBlockFill = 0
    }

    fun spectrogramPreview(): ByteArray = quantizeGrid(sums[0])

    fun finish(
        title: String,
        artist: String,
        album: String,
        filePath: String,
        uri: String,
        formatLabel: String,
        bitrateKbps: Int,
        fileSizeBytes: Long,
        audioMd5: String?,
        hasCover: Boolean,
        hasLyrics: Boolean,
        scanDurationMs: Long,
        isPaddedFake24: Boolean = false,
    ): WholeTrackReport {
        val durationMs = decodedMs
        val avgSpec = FloatArray(half + 1) { i ->
            if (spectraCount > 0) (avgPower[i] / spectraCount).toFloat() else 0f
        }

        val isFake24 = isLossless && statedBitDepth >= 24 && isPaddedFake24
        val effectiveBits = when {
            !isLossless -> statedBitDepth
            isFake24 -> 16
            else -> statedBitDepth
        }

        val fidelity = evaluateFidelity(avgSpec, isFake24, formatLabel)
        if (drBlockFill >= safeRate || (drChannelPeaks[0].isEmpty() && drBlockFill > 0)) {
            closeDrBlock()
        }
        val dr = computeDynamicRange()

        val lufs = ebuMeter.integratedLufs()
        val peakDb = ebuMeter.truePeakDbtp()

        val correlation = if (stereo && sumL2 > 1e-9 && sumR2 > 1e-9) {
            (sumLR / sqrt(sumL2 * sumR2)).toFloat().coerceIn(-1f, 1f)
        } else {
            null
        }

        val specData = SpectrogramData(
            columns = COLUMNS,
            rows = ROWS,
            nyquistHz = nyquistHz,
            logAll = quantizeGrid(sums[0]),
            linAll = quantizeGrid(sums[1]),
            logLeft = if (stereo) quantizeGrid(sums[2]) else null,
            linLeft = if (stereo) quantizeGrid(sums[3]) else null,
            logRight = if (stereo) quantizeGrid(sums[4]) else null,
            linRight = if (stereo) quantizeGrid(sums[5]) else null,
        )

        return WholeTrackReport(
            title = title,
            artist = artist,
            album = album,
            filePath = filePath,
            uri = uri,
            formatLabel = formatLabel,
            isLossless = isLossless,
            sampleRate = safeRate,
            statedBitDepth = statedBitDepth,
            effectiveBitDepth = effectiveBits,
            channels = safeChannels,
            durationMs = durationMs,
            bitrateKbps = bitrateKbps,
            fileSizeBytes = fileSizeBytes,
            verdictKind = fidelity.kind,
            verdictTitle = fidelity.title,
            verdictDetail = fidelity.detail,
            purityScore = fidelity.purityScore,
            cutoffHz = fidelity.cutoffHz,
            reachHz = fidelity.reachHz,
            slopeDbPerKhz = fidelity.slopeDbPerKhz,
            dynamicRangeDb = dr,
            loudnessLufs = lufs,
            peakDb = peakDb,
            clippedRuns = clippedRuns,
            stereoCorrelation = correlation,
            audioMd5 = audioMd5,
            hasCover = hasCover,
            hasLyrics = hasLyrics,
            scanDurationMs = scanDurationMs,
            spectrogram = specData,
        )
    }

    // Pleasurize / TT Dynamic Range: 2nd-loudest block peak over RMS of loudest 20% blocks, averaged per channel
    private fun computeDynamicRange(): Int {
        var totalDr = 0.0
        var counted = 0
        for (c in 0 until drChannels) {
            val peaks = drChannelPeaks[c]
            val rmsList = drChannelRms[c]
            if (peaks.isEmpty()) continue
            val sortedPeaks = peaks.sorted()
            val secondPeak = if (sortedPeaks.size >= 2) sortedPeaks[sortedPeaks.size - 2] else sortedPeaks.last()
            val sortedRms = rmsList.sorted()
            val topCount = max(1, (sortedRms.size * 0.2).toInt())
            var sumSq = 0.0
            for (i in sortedRms.size - topCount until sortedRms.size) {
                val r = sortedRms[i].toDouble()
                sumSq += r * r
            }
            val topRms = sqrt(sumSq / topCount)
            if (topRms > 1e-9 && secondPeak > 1e-9f) {
                totalDr += max(0.0, 20.0 * log10(secondPeak / topRms))
                counted++
            }
        }
        return if (counted > 0) (totalDr / counted).roundToInt().coerceIn(0, 24) else 0
    }

    private data class FidelityOutcome(
        val kind: TrackVerdictKind,
        val title: String,
        val detail: String,
        val purityScore: Int,
        val cutoffHz: Float?,
        val reachHz: Float,
        val slopeDbPerKhz: Float,
    )

    private fun evaluateFidelity(
        average: FloatArray,
        isFake24: Boolean,
        formatLabel: String,
    ): FidelityOutcome {
        if (spectraCount == 0) {
            return FidelityOutcome(
                kind = TrackVerdictKind.UNCLEAR,
                title = "Not Enough Audio Data",
                detail = "The file was too short or silent to measure high-frequency energy.",
                purityScore = 0,
                cutoffHz = null,
                reachHz = 0f,
                slopeDbPerKhz = 0f,
            )
        }

        val smoothRadius = max(1, (150f / binHz).roundToInt())
        val avgDb = smoothDb(average, smoothRadius)
        val lastBin = min(avgDb.lastIndex, (nyquistHz * 0.995f / binHz).toInt())
        val firstBin = (1_000f / binHz).toInt().coerceAtMost(lastBin)
        val idx5k = (5_000f / binHz).toInt().coerceIn(firstBin, lastBin)

        val midBand = avgDb.copyOfRange(firstBin, idx5k + 1).sorted()
        val midEnergyDb = if (midBand.isNotEmpty()) midBand[midBand.size / 2] else -40f

        val topFrom = (nyquistHz * 0.975f / binHz).toInt().coerceIn(firstBin, lastBin)
        val topSlice = avgDb.copyOfRange(topFrom, lastBin + 1).sorted()
        val topLevel = topSlice[topSlice.size / 2]
        val floor = max(topLevel, LOWEST_FLOOR_DB)

        val reachThreshold = floor + 12f
        val reachBin = if (topLevel > SOUND_AT_TOP_DB) {
            lastBin
        } else {
            (lastBin downTo firstBin).firstOrNull { avgDb[it] > reachThreshold } ?: firstBin
        }
        val reachHz = reachBin * binHz

        val wall = findBrickwallDrop(avgDb, firstBin, lastBin, floor, midEnergyDb)
        val cutoffHz = wall?.first
        val slope = wall?.second ?: 0f

        // Upper-band spectral holes (15 - 21 kHz) relative to mid-band reference
        val idx15k = (15_000f / binHz).toInt().coerceIn(0, lastBin)
        val idx21k = (min(21_000f, nyquistHz) / binHz).toInt().coerceIn(0, lastBin)
        var emptyBins = 0
        var totalHiBins = 0
        val holeThreshold = midEnergyDb - 48f
        if (idx21k >= idx15k) {
            for (i in idx15k..idx21k) {
                totalHiBins++
                if (avgDb[i] < holeThreshold) emptyBins++
            }
        }
        val emptyRatio = if (totalHiBins > 0) emptyBins.toDouble() / totalHiBins else 0.0

        val effectiveCutoffKhz = ((cutoffHz ?: reachHz) / 1000.0).coerceIn(0.0, nyquistHz / 1000.0)
        val baseScore = when {
            effectiveCutoffKhz >= 21.0 -> {
                val range = max(1.0, (nyquistHz / 1000.0) - 21.0)
                val progress = ((effectiveCutoffKhz - 21.0) / range).coerceIn(0.0, 1.0)
                95.0 + 4.0 * progress
            }
            effectiveCutoffKhz >= 18.5 -> 78.0 + 17.0 * ((effectiveCutoffKhz - 18.5) / 2.5)
            effectiveCutoffKhz >= 16.0 -> 38.0 + 40.0 * ((effectiveCutoffKhz - 16.0) / 2.5)
            else -> 10.0 + 28.0 * min(1.0, max(0.0, (effectiveCutoffKhz - 10.0) / 6.0))
        }
        val isBrickwallTarget = cutoffHz != null &&
            (cutoffHz < LOSSY_CEILING_HZ || (safeRate >= 88_200 && cutoffHz < UPSAMPLED_CEILING_HZ))
        val penaltyWall = if (isBrickwallTarget) min(18.0, max(0.0, (slope - 14.0) * 0.75)) else 0.0
        val penaltyHoles = min(15.0, max(0.0, (emptyRatio - 0.05) * 60.0))
        var purity = (baseScore - penaltyWall - penaltyHoles).coerceIn(10.0, 99.0).roundToInt()
        if (isFake24) {
            purity = (purity * 0.75).roundToInt().coerceIn(10, 99)
        }

        if (!isLossless) {
            val cutStr = cutoffHz?.let { formatKhz(it) } ?: formatKhz(reachHz)
            return FidelityOutcome(
                kind = TrackVerdictKind.LOSSY_EXPECTED,
                title = "Lossy Format ($formatLabel)",
                detail = "Lossy compression trims high frequencies around $cutStr. This is normal for $formatLabel.",
                purityScore = purity,
                cutoffHz = cutoffHz,
                reachHz = reachHz,
                slopeDbPerKhz = slope,
            )
        }

        val hasBrickwallLossy = cutoffHz != null && cutoffHz < LOSSY_CEILING_HZ
        if (hasBrickwallLossy && isFake24) {
            purity = purity.coerceAtMost(45)
            return FidelityOutcome(
                kind = TrackVerdictKind.FAKE,
                title = "Lossy Transcode in 24-bit",
                detail = "Cuts off sharply at ${formatKhz(cutoffHz)} and uses 16-bit audio inside a 24-bit file.",
                purityScore = purity,
                cutoffHz = cutoffHz,
                reachHz = reachHz,
                slopeDbPerKhz = slope,
            )
        }

        if (isFake24) {
            return FidelityOutcome(
                kind = TrackVerdictKind.FAKE,
                title = "Padded 24-bit File",
                detail = "Saved as 24-bit, but carries only 16-bit audio with blank filler bits.",
                purityScore = purity,
                cutoffHz = cutoffHz,
                reachHz = reachHz,
                slopeDbPerKhz = slope,
            )
        }

        return when {
            hasBrickwallLossy -> {
                purity = purity.coerceAtMost(49)
                FidelityOutcome(
                    kind = TrackVerdictKind.FAKE,
                    title = "Likely Lossy Transcode",
                    detail = "Sound cuts off sharply at ${formatKhz(cutoffHz)}, likely converted from an MP3 or AAC file.",
                    purityScore = purity,
                    cutoffHz = cutoffHz,
                    reachHz = reachHz,
                    slopeDbPerKhz = slope,
                )
            }

            safeRate >= 88_200 && cutoffHz != null && cutoffHz < UPSAMPLED_CEILING_HZ -> {
                purity = purity.coerceIn(10, 55)
                FidelityOutcome(
                    kind = TrackVerdictKind.SUSPICIOUS,
                    title = "Likely Upscaled Hi-Res",
                    detail = "Saved in a ${safeRate / 1000} kHz file, though measured energy drops off around ${formatKhz(cutoffHz)}.",
                    purityScore = purity,
                    cutoffHz = cutoffHz,
                    reachHz = reachHz,
                    slopeDbPerKhz = slope,
                )
            }

            safeRate >= 88_200 && reachHz < UPSAMPLED_CEILING_HZ -> {
                purity = purity.coerceIn(30, 65)
                FidelityOutcome(
                    kind = TrackVerdictKind.SUSPICIOUS,
                    title = "Limited Hi-Res Range",
                    detail = "Saved in a ${safeRate / 1000} kHz file, but sound fades out by ${formatKhz(reachHz)}.",
                    purityScore = purity,
                    cutoffHz = null,
                    reachHz = reachHz,
                    slopeDbPerKhz = slope,
                )
            }

            reachHz >= min(18_000f, nyquistHz * 0.8f) -> FidelityOutcome(
                kind = TrackVerdictKind.GENUINE,
                title = if (safeRate >= 88_200) "Full-Range Hi-Res Master" else "Genuine Lossless Master",
                detail = "Full sound range up to ${formatKhz(reachHz)} with no compression cutoff.",
                purityScore = purity.coerceAtLeast(80),
                cutoffHz = cutoffHz,
                reachHz = reachHz,
                slopeDbPerKhz = slope,
            )

            else -> FidelityOutcome(
                kind = TrackVerdictKind.UNCLEAR,
                title = "Quiet Upper Range (Unclear)",
                detail = "Sound fades gently near ${formatKhz(reachHz)} with no hard cut. Soft recordings can naturally roll off early.",
                purityScore = purity.coerceIn(45, 79),
                cutoffHz = cutoffHz,
                reachHz = reachHz,
                slopeDbPerKhz = slope,
            )
        }
    }

    private fun findBrickwallDrop(
        avgDb: FloatArray,
        firstBin: Int,
        lastBin: Int,
        floor: Float,
        midEnergyDb: Float,
    ): Pair<Float, Float>? {
        val span = max(2, (1_500f / binHz).roundToInt())
        val from = max(firstBin, (4_000f / binHz).toInt())
        var bestAt = -1
        var bestDrop = 0f

        val tailFloorAvg = max(floor + 12f, midEnergyDb - 38f)
        val minSignalDb = midEnergyDb - 40f

        // Scan downward from Nyquist; require real signal before the drop and no high-band energy peak above it
        var suffixMaxAvg = -140f
        for (i in lastBin downTo (from + span)) {
            if (avgDb[i] > suffixMaxAvg) suffixMaxAvg = avgDb[i]

            val candidate = i - span
            if (avgDb[candidate] < minSignalDb) continue
            val drop = avgDb[candidate] - avgDb[i]
            if (drop >= WALL_DB_SPAN && drop > bestDrop && suffixMaxAvg <= tailFloorAvg) {
                bestDrop = drop
                bestAt = candidate
            }
        }
        if (bestAt < 0) return null

        val after = bestAt + span
        val level = avgDb[bestAt]
        var knee = bestAt
        while (knee < after && avgDb[knee + 1] > level - 6f) knee++
        return (knee * binHz) to bestDrop
    }

    private fun smoothDb(power: FloatArray, radius: Int): FloatArray {
        val prefix = DoubleArray(power.size + 1)
        for (i in power.indices) prefix[i + 1] = prefix[i] + power[i]
        return FloatArray(power.size) { i ->
            val a = max(0, i - radius)
            val b = min(power.size, i + radius + 1)
            val avg = (prefix[b] - prefix[a]) / (b - a)
            if (avg > 1e-14) (10.0 * log10(avg)).toFloat().coerceAtLeast(-140f) else -140f
        }
    }

    private fun analyzeFrame() {
        val oldest = (written and mask.toLong()).toInt()
        for (i in 0 until fftSize) {
            val at = (oldest + i) and mask
            val j = reversed[i]
            re[j] = leftRing[at] * window[i]
            im[j] = rightRing[at] * window[i]
        }
        fft()

        // Extract left and right real spectra from a single complex FFT pass
        for (k in 0..half) {
            val nk = (fftSize - k) and mask
            val ar = re[k]
            val ai = im[k]
            val br = re[nk]
            val bi = im[nk]
            val l = ((ar + br) * (ar + br) + (ai - bi) * (ai - bi)) * 0.25f * calibration
            powerLeft[k] = l
            if (stereo) {
                val r = ((ar - br) * (ar - br) + (ai + bi) * (ai + bi)) * 0.25f * calibration
                powerRight[k] = r
                val combined = (l + r) * 0.5f
                powerAll[k] = combined
                avgPower[k] += combined.toDouble()
                val mx = max(l, r)
                if (mx > peakPower[k]) peakPower[k] = mx
            } else {
                powerAll[k] = l
                avgPower[k] += l.toDouble()
                if (l > peakPower[k]) peakPower[k] = l
            }
        }
        spectraCount++

        val centre = nextStart + half
        val col = (centre * COLUMNS / expectedFrames).toInt().coerceIn(0, COLUMNS - 1)
        colFrames[col]++
        val base = col * ROWS
        foldInto(powerAll, logLow, logHigh, sums[0], base)
        foldInto(powerAll, linLow, linHigh, sums[1], base)
        if (stereo) {
            foldInto(powerLeft, logLow, logHigh, sums[2], base)
            foldInto(powerLeft, linLow, linHigh, sums[3], base)
            foldInto(powerRight, logLow, logHigh, sums[4], base)
            foldInto(powerRight, linLow, linHigh, sums[5], base)
        }
    }

    private fun foldInto(
        power: FloatArray,
        low: FloatArray,
        high: FloatArray,
        dest: FloatArray,
        base: Int,
    ) {
        for (r in 0 until ROWS) {
            val a = low[r]
            val b = high[r]
            val value = if (b - a < 1f) {
                val x = (a + b) * 0.5f
                val i0 = x.toInt().coerceIn(0, half - 1)
                val u = x - i0
                power[i0] * (1f - u) + power[i0 + 1] * u
            } else {
                var loudest = 0f
                val to = min(b.toInt(), half)
                for (i in a.toInt()..to) {
                    if (power[i] > loudest) loudest = power[i]
                }
                loudest
            }
            dest[base + r] += value
        }
    }

    private fun quantizeGrid(rawSums: FloatArray): ByteArray {
        val out = ByteArray(COLUMNS * ROWS)
        for (c in 0 until COLUMNS) {
            val count = colFrames[c]
            if (count <= 0) continue
            val inv = 1f / count
            val base = c * ROWS
            for (r in 0 until ROWS) {
                val p = rawSums[base + r] * inv
                val db = if (p > 1e-12f) 10f * log10(p) else SpectrogramData.MIN_DB
                out[base + r] = SpectrogramData.dbToByte(db)
            }
        }
        return out
    }

    private fun fft() {
        var step = 1
        while (step < fftSize) {
            val jump = step shl 1
            val tableStep = fftSize / jump
            for (group in 0 until step) {
                val twiddleIdx = group * tableStep
                val wr = cosTable[twiddleIdx]
                val wi = -sinTable[twiddleIdx]
                var i = group
                while (i < fftSize) {
                    val j = i + step
                    val tr = wr * re[j] - wi * im[j]
                    val ti = wr * im[j] + wi * re[j]
                    re[j] = re[i] - tr
                    im[j] = im[i] - ti
                    re[i] += tr
                    im[i] += ti
                    i += jump
                }
            }
            step = jump
        }
    }

    private fun formatKhz(hz: Float): String {
        val tenths = (hz / 100f).roundToInt()
        return "${tenths / 10}.${tenths % 10} kHz"
    }
}
