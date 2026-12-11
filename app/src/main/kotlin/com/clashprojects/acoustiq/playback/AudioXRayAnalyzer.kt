package com.clashprojects.acoustiq.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

data class AudioXRayMetrics(
    val hasMeasuredSamples: Boolean = false,
    val hasDynamicsSample: Boolean = false,
    val effectiveBitDepth: Int = 16,
    val isPadded16Bit: Boolean = false,
    val activeBitsMask: Int = 0,
    val bitGrid: BooleanArray = BooleanArray(24) { false },
    val dcOffsetPercent: Float = 0f,
    val crestFactorDb: Float = 0f,
    val theoreticalSnrDb: Float = 96.0f,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AudioXRayMetrics) return false
        return hasMeasuredSamples == other.hasMeasuredSamples &&
            hasDynamicsSample == other.hasDynamicsSample &&
            effectiveBitDepth == other.effectiveBitDepth &&
            isPadded16Bit == other.isPadded16Bit &&
            activeBitsMask == other.activeBitsMask &&
            kotlin.math.abs(crestFactorDb - other.crestFactorDb) < 0.05f &&
            bitGrid.contentEquals(other.bitGrid)
    }

    override fun hashCode(): Int {
        var result = hasMeasuredSamples.hashCode()
        result = 31 * result + hasDynamicsSample.hashCode()
        result = 31 * result + effectiveBitDepth
        result = 31 * result + isPadded16Bit.hashCode()
        result = 31 * result + activeBitsMask
        result = 31 * result + bitGrid.contentHashCode()
        return result
    }
}

/**
 * Thread-safe, decoder-encoding-aware live PCM bit-depth X-Ray analyzer.
 *
 * Fixes two issues found when auditing ClashPlayer's draft:
 * 1. Synchronizes [reset] against [feed] so track switches never tear accumulator state.
 * 2. Requires `decoderHas24BitPrecision` before flagging a file as padded 16-bit so Android
 *    MediaCodec 16-bit downmixes on older devices never produce false-positive accusations.
 */
class AudioXRayAnalyzer(
    private val analyzeWindowSamples: Int = 32_768,
) {
    private val lock = Any()

    private val _metrics = MutableStateFlow(AudioXRayMetrics())
    val metrics: StateFlow<AudioXRayMetrics> = _metrics.asStateFlow()

    private var sampleCounter = 0
    private var bitOrMask = 0
    private var sumSamples = 0.0
    private var sumSquares = 0.0
    private var peakSample = 0.0f
    private var windowSaw24BitPrecision = false

    fun feed(
        samples: FloatArray,
        offset: Int = 0,
        count: Int = samples.size - offset,
        decoderHas24BitPrecision: Boolean = true,
    ) {
        if (count <= 0) return

        var snapshotToPublish: AudioXRayMetrics? = null
        synchronized(lock) {
            if (decoderHas24BitPrecision) {
                windowSaw24BitPrecision = true
            }
            val end = (offset + count).coerceAtMost(samples.size)
            for (i in offset.coerceAtLeast(0) until end) {
                val s = samples[i]
                if (!s.isFinite()) continue
                val absS = abs(s)
                if (absS > peakSample) peakSample = absS
                sumSamples += s
                sumSquares += s * s

                if (decoderHas24BitPrecision) {
                    val int24 = (s * 8388608.0f).toInt().coerceIn(-8388608, 8388607)
                    bitOrMask = bitOrMask or (int24 and 0xFFFFFF)
                } else {
                    val int16 = (s * 32768.0f).toInt().coerceIn(-32768, 32767)
                    bitOrMask = bitOrMask or ((int16 shl 8) and 0xFFFF00)
                }

                sampleCounter++
                if (sampleCounter >= analyzeWindowSamples) {
                    snapshotToPublish = computeWindowMetricsLocked()
                    clearWindowLocked()
                }
            }
        }

        snapshotToPublish?.let { newMetrics ->
            if (_metrics.value != newMetrics) {
                _metrics.value = newMetrics
            }
        }
    }

    /** Zero-allocation feed for 16-bit PCM [java.nio.ByteBuffer] streams so direct MMAP/USB also updates dynamics. */
    fun feedPcm16(buffer: java.nio.ByteBuffer, offset: Int, byteSize: Int) {
        val sampleCount = byteSize / 2
        if (sampleCount <= 0) return

        var snapshotToPublish: AudioXRayMetrics? = null
        val savedPos = buffer.position()
        synchronized(lock) {
            buffer.position(offset)
            for (i in 0 until sampleCount) {
                val raw16 = buffer.short.toInt()
                val s = raw16 / 32768.0f
                val absS = abs(s)
                if (absS > peakSample) peakSample = absS
                sumSamples += s
                sumSquares += s * s
                bitOrMask = bitOrMask or ((raw16 shl 8) and 0xFFFF00)

                sampleCounter++
                if (sampleCounter >= analyzeWindowSamples) {
                    snapshotToPublish = computeWindowMetricsLocked()
                    clearWindowLocked()
                }
            }
        }
        buffer.position(savedPos)

        snapshotToPublish?.let { newMetrics ->
            if (_metrics.value != newMetrics) {
                _metrics.value = newMetrics
            }
        }
    }

    /** Forces publication of accumulated samples (useful for short test buffers). */
    fun flushWindow(): AudioXRayMetrics {
        val snapshot = synchronized(lock) {
            val metrics = if (sampleCounter > 0) computeWindowMetricsLocked() else _metrics.value
            clearWindowLocked()
            metrics
        }
        _metrics.value = snapshot
        return snapshot
    }

    fun reset() {
        synchronized(lock) {
            clearWindowLocked()
        }
        _metrics.value = AudioXRayMetrics()
    }

    private fun computeWindowMetricsLocked(): AudioXRayMetrics {
        val n = max(1, sampleCounter)
        val dcOffset = (sumSamples / n.toDouble()).toFloat() * 100.0f
        val rms = sqrt(max(1e-12, sumSquares / n.toDouble())).toFloat()
        val crestFactor = if (rms > 1e-6f) {
            (20.0 * log10((peakSample / rms).toDouble())).toFloat().coerceIn(0f, 40f)
        } else {
            0.0f
        }

        if (!windowSaw24BitPrecision) {
            val mask16 = bitOrMask and 0xFFFF00
            val grid16 = BooleanArray(24) { bit -> ((mask16 ushr bit) and 1) == 1 }
            return AudioXRayMetrics(
                hasMeasuredSamples = false,
                hasDynamicsSample = sampleCounter > 0,
                effectiveBitDepth = 16,
                isPadded16Bit = false,
                activeBitsMask = mask16,
                bitGrid = grid16,
                dcOffsetPercent = dcOffset,
                crestFactorDb = crestFactor,
                theoreticalSnrDb = 96.0f,
            )
        }

        val mask = bitOrMask
        val grid = BooleanArray(24) { bit -> ((mask ushr bit) and 1) == 1 }
        var highestBit = 0
        for (b in 23 downTo 0) {
            if (grid[b]) {
                highestBit = max(highestBit, b)
            }
        }

        val bottom8Dead = (mask and 0x0000FF) == 0
        val isPadded = (mask != 0) && bottom8Dead && highestBit >= 16
        val depth = when {
            isPadded -> 16
            !bottom8Dead && mask != 0 -> 24
            else -> 16
        }

        return AudioXRayMetrics(
            hasMeasuredSamples = true,
            hasDynamicsSample = true,
            effectiveBitDepth = depth,
            isPadded16Bit = isPadded,
            activeBitsMask = mask,
            bitGrid = grid,
            dcOffsetPercent = dcOffset,
            crestFactorDb = crestFactor,
            theoreticalSnrDb = depth * 6.02f + 1.76f,
        )
    }

    private fun clearWindowLocked() {
        sampleCounter = 0
        bitOrMask = 0
        sumSamples = 0.0
        sumSquares = 0.0
        peakSample = 0.0f
        windowSaw24BitPrecision = false
    }
}
