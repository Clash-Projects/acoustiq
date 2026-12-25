package com.clashprojects.acoustiq

import kotlin.math.round

/**
 * Software gain shared by all PCM formats entering the exclusive USB queue.
 */
internal object ExclusivePcmGain {
    const val RAW_PCM16 = 2
    const val RAW_PCM24 = 0x15
    const val RAW_PCM32 = 0x16
    private const val RAMP_BLOCK_FRAMES = 32

    fun monoToStereo(bytes: ByteArray, bytesPerSample: Int): ByteArray =
        ByteArray(bytes.size * 2) { i ->
            val sample = i / (bytesPerSample * 2)
            bytes[sample * bytesPerSample + i % bytesPerSample]
        }

    fun apply(samples: FloatArray, gain: Float) {
        if (!gain.isFinite()) return
        val normalized = gain.coerceIn(0f, 1f)
        if (normalized >= 1f - 1e-6f) return
        for (index in samples.indices) {
            samples[index] = (samples[index] * normalized).coerceIn(-1f, 1f)
        }
    }

    /**
     * Like [apply], but glides from [from] to [to] over the first [rampFrames]
     * frames instead of jumping, preventing zipper noise while volume changes.
     */
    fun applyRamped(samples: FloatArray, from: Float, to: Float, channels: Int, rampFrames: Int) {
        if (!from.isFinite() || !to.isFinite()) return
        val a = from.coerceIn(0f, 1f)
        val b = to.coerceIn(0f, 1f)
        if (a == b || rampFrames <= 0 || channels <= 0) {
            apply(samples, b)
            return
        }
        val frames = samples.size / channels
        for (frame in 0 until frames) {
            val g = if (frame >= rampFrames) b else a + (b - a) * (frame.toFloat() / rampFrames)
            if (g >= 1f - 1e-6f) continue
            val base = frame * channels
            for (c in 0 until channels) {
                samples[base + c] = (samples[base + c] * g).coerceIn(-1f, 1f)
            }
        }
    }

    /**
     * 16-bit LE PCM × gain -> packed 24-bit LE PCM, rounded at 24-bit precision.
     * Avoids 16-bit quantization noise when driving a 24/32-bit DAC alt.
     */
    fun scalePcm16To24(
        src: ByteArray,
        fromGain: Float,
        toGain: Float,
        channels: Int,
        rampFrames: Int,
    ): ByteArray {
        val samples = src.size / 2
        val out = ByteArray(samples * 3)
        val a = fromGain.coerceIn(0f, 1f).toDouble() * 256.0
        val b = toGain.coerceIn(0f, 1f).toDouble() * 256.0
        val ch = channels.coerceAtLeast(1)
        var i = 0
        var o = 0
        var sampleIndex = 0
        while (i + 1 < src.size) {
            val frame = sampleIndex / ch
            val g = if (a == b || frame >= rampFrames || rampFrames <= 0) b else a + (b - a) * frame / rampFrames
            sampleIndex++
            val sample = ((src[i].toInt() and 0xFF) or (src[i + 1].toInt() shl 8)).toShort().toInt()
            val scaled = round(sample * g).toInt().coerceIn(-0x800000, 0x7FFFFF)
            out[o] = (scaled and 0xFF).toByte()
            out[o + 1] = ((scaled shr 8) and 0xFF).toByte()
            out[o + 2] = ((scaled shr 16) and 0xFF).toByte()
            i += 2
            o += 3
        }
        return out
    }

    fun scalePcmRamped(
        bytes: ByteArray,
        rawEncoding: Int,
        fromGain: Float,
        toGain: Float,
        channels: Int,
        rampFrames: Int,
    ) {
        val bytesPerSample = when (rawEncoding) {
            RAW_PCM16 -> 2
            RAW_PCM24 -> 3
            RAW_PCM32 -> 4
            else -> return
        }
        val frameBytes = bytesPerSample * channels.coerceAtLeast(1)
        val totalFrames = bytes.size / frameBytes
        if (fromGain == toGain || totalFrames == 0 || rampFrames <= 0) {
            if (toGain < 1f - 1e-6f) scalePcmBytes(bytes, rawEncoding, toGain)
            return
        }
        val rampEnd = minOf(totalFrames, rampFrames)
        var frame = 0
        while (frame < totalFrames) {
            val inRamp = frame < rampEnd
            val n = if (inRamp) minOf(RAMP_BLOCK_FRAMES, rampEnd - frame) else totalFrames - frame
            val g = if (inRamp) {
                fromGain + (toGain - fromGain) * ((frame + n / 2f) / rampFrames)
            } else {
                toGain
            }
            if (g < 1f - 1e-6f) {
                val start = frame * frameBytes
                val end = (frame + n) * frameBytes
                val segment = bytes.copyOfRange(start, end)
                scalePcmBytes(segment, rawEncoding, g)
                segment.copyInto(bytes, start)
            }
            frame += n
        }
    }

    fun scalePcmBytes(bytes: ByteArray, rawEncoding: Int, gain: Float) {
        if (gain <= 0f) {
            bytes.fill(0)
            return
        }
        when (rawEncoding) {
            RAW_PCM16 -> {
                var i = 0
                while (i + 1 < bytes.size) {
                    val sample = ((bytes[i].toInt() and 0xFF) or (bytes[i + 1].toInt() shl 8))
                        .toShort().toInt()
                    val scaled = (sample * gain + if (sample >= 0) 0.5f else -0.5f).toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    bytes[i] = (scaled and 0xFF).toByte()
                    bytes[i + 1] = ((scaled shr 8) and 0xFF).toByte()
                    i += 2
                }
            }
            RAW_PCM24 -> {
                var i = 0
                while (i + 2 < bytes.size) {
                    val b0 = bytes[i].toInt() and 0xFF
                    val b1 = bytes[i + 1].toInt() and 0xFF
                    val b2 = bytes[i + 2].toInt() and 0xFF
                    var sample = (b2 shl 16) or (b1 shl 8) or b0
                    if ((sample and 0x800000) != 0) {
                        sample = (sample shl 8) shr 8
                    }
                    val scaled = (sample * gain.toDouble() + if (sample >= 0) 0.5 else -0.5).toInt()
                        .coerceIn(-0x800000, 0x7FFFFF)
                    bytes[i] = (scaled and 0xFF).toByte()
                    bytes[i + 1] = ((scaled shr 8) and 0xFF).toByte()
                    bytes[i + 2] = ((scaled shr 16) and 0xFF).toByte()
                    i += 3
                }
            }
            RAW_PCM32 -> {
                var i = 0
                while (i + 3 < bytes.size) {
                    val b0 = bytes[i].toInt() and 0xFF
                    val b1 = bytes[i + 1].toInt() and 0xFF
                    val b2 = bytes[i + 2].toInt() and 0xFF
                    val b3 = bytes[i + 3].toInt() and 0xFF
                    val sample = (b3 shl 24) or (b2 shl 16) or (b1 shl 8) or b0
                    val scaled = (sample.toDouble() * gain.toDouble()).toLong()
                        .coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()
                    bytes[i] = (scaled and 0xFF).toByte()
                    bytes[i + 1] = ((scaled shr 8) and 0xFF).toByte()
                    bytes[i + 2] = ((scaled shr 16) and 0xFF).toByte()
                    bytes[i + 3] = ((scaled shr 24) and 0xFF).toByte()
                    i += 4
                }
            }
        }
    }
}

