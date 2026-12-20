package com.clashprojects.acoustiq.formats

import java.io.RandomAccessFile
import kotlin.math.pow

/**
 * Shared stream header description for standalone PCM/DSD file readers.
 */
data class PcmStreamInfo(
    val formatLabel: String,
    val sampleRateHz: Int,
    val channels: Int,
    val bitDepth: Int,
    val isFloat: Boolean,
    val isBigEndian: Boolean,
    val totalFrames: Long,
    val dataOffsetBytes: Long,
    val dataSizeBytes: Long,
    val blockSizePerChannel: Int = 0, // Used by .dsf planar blocks
    val lsbFirst: Boolean = true,     // Used by DSD (.dsf=true, .dff=false)
    val dsdBitRateHz: Int = 0,        // Non-zero for DSD files
) {
    val bytesPerSample: Int get() = (bitDepth / 8).coerceAtLeast(1)
    val frameSizeBytes: Int get() = bytesPerSample * channels.coerceAtLeast(1)
    val durationMs: Long
        get() = if (sampleRateHz > 0) (totalFrames * 1000L) / sampleRateHz else 0L
}

internal object ByteReaders {
    fun u16LE(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8)

    fun u32LE(b: ByteArray, off: Int): Long =
        (b[off].toLong() and 0xFFL) or
            ((b[off + 1].toLong() and 0xFFL) shl 8) or
            ((b[off + 2].toLong() and 0xFFL) shl 16) or
            ((b[off + 3].toLong() and 0xFFL) shl 24)

    fun u64LE(b: ByteArray, off: Int): Long =
        u32LE(b, off) or (u32LE(b, off + 4) shl 32)

    fun u16BE(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 8) or (b[off + 1].toInt() and 0xFF)

    fun u32BE(b: ByteArray, off: Int): Long =
        ((b[off].toLong() and 0xFFL) shl 24) or
            ((b[off + 1].toLong() and 0xFFL) shl 16) or
            ((b[off + 2].toLong() and 0xFFL) shl 8) or
            (b[off + 3].toLong() and 0xFFL)

    fun u64BE(b: ByteArray, off: Int): Long =
        (u32BE(b, off) shl 32) or u32BE(b, off + 4)

    fun fourCc(b: ByteArray, off: Int): String =
        String(b, off, 4, Charsets.ISO_8859_1)

    /**
     * Converts an 80-bit big-endian IEEE-754 extended float (used in AIFF COMM chunks)
     * into a Double sample rate.
     */
    fun ieeeExtended80ToDouble(b: ByteArray, off: Int): Double {
        val expRaw = ((b[off].toInt() and 0x7F) shl 8) or (b[off + 1].toInt() and 0xFF)
        val sign = if ((b[off].toInt() and 0x80) != 0) -1.0 else 1.0
        var mantissa = 0L
        for (i in 0 until 8) {
            mantissa = (mantissa shl 8) or (b[off + 2 + i].toLong() and 0xFFL)
        }
        if (expRaw == 0 && mantissa == 0L) return 0.0
        if (expRaw == 0x7FFF) return 0.0
        val exponent = expRaw - 16383
        // Convert unsigned 64-bit mantissa safely to Double without sign issues.
        val hi = ((mantissa ushr 32) and 0xFFFFFFFFL).toDouble()
        val lo = (mantissa and 0xFFFFFFFFL).toDouble()
        val mant = hi * 4294967296.0 + lo
        return sign * mant * 2.0.pow(exponent - 63)
    }

    fun readFully(raf: RandomAccessFile, buf: ByteArray, len: Int = buf.size): Int {
        var total = 0
        while (total < len) {
            val r = raf.read(buf, total, len - total)
            if (r < 0) break
            total += r
        }
        return total
    }

    fun int24LE(b: ByteArray, off: Int): Int {
        val u = (b[off].toInt() and 0xFF) or
            ((b[off + 1].toInt() and 0xFF) shl 8) or
            ((b[off + 2].toInt() and 0xFF) shl 16)
        return if ((u and 0x800000) != 0) u or 0xFF000000.toInt() else u
    }

    fun int24BE(b: ByteArray, off: Int): Int {
        val u = ((b[off].toInt() and 0xFF) shl 16) or
            ((b[off + 1].toInt() and 0xFF) shl 8) or
            (b[off + 2].toInt() and 0xFF)
        return if ((u and 0x800000) != 0) u or 0xFF000000.toInt() else u
    }

    fun int32LE(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or
            ((b[off + 1].toInt() and 0xFF) shl 8) or
            ((b[off + 2].toInt() and 0xFF) shl 16) or
            ((b[off + 3].toInt() and 0xFF) shl 24)

    fun int32BE(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 24) or
            ((b[off + 1].toInt() and 0xFF) shl 16) or
            ((b[off + 2].toInt() and 0xFF) shl 8) or
            (b[off + 3].toInt() and 0xFF)

    fun float32LE(b: ByteArray, off: Int): Float =
        java.lang.Float.intBitsToFloat(int32LE(b, off))

    fun float32BE(b: ByteArray, off: Int): Float =
        java.lang.Float.intBitsToFloat(int32BE(b, off))
}
