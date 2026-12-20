package com.clashprojects.acoustiq.formats

import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile

/**
 * Pure Kotlin reader for uncompressed AIFF and AIFC files (NONE, sowt, fl32).
 * Supports 16/24/32-bit signed integer PCM and 32-bit IEEE float with frame seeking.
 */
class AiffReader private constructor(
    private val raf: RandomAccessFile,
    val info: PcmStreamInfo,
) : Closeable {

    private var frameCursor: Long = 0L

    fun seekToFrame(frame: Long) {
        val clamped = frame.coerceIn(0L, info.totalFrames)
        raf.seek(info.dataOffsetBytes + clamped * info.frameSizeBytes)
        frameCursor = clamped
    }

    /**
     * Reads up to [maxFrames] interleaved float32 samples into [out].
     * Returns the number of frames decoded, or 0 at end of stream.
     */
    fun readFloatFrames(out: FloatArray, maxFrames: Int): Int {
        val remaining = (info.totalFrames - frameCursor).coerceAtLeast(0L)
        if (remaining == 0L || maxFrames <= 0) return 0

        val ch = info.channels
        val capacityFrames = out.size / ch
        val toRead = minOf(maxFrames.toLong(), remaining, capacityFrames.toLong()).toInt()
        if (toRead <= 0) return 0

        val byteCount = toRead * info.frameSizeBytes
        val raw = ByteArray(byteCount)
        val got = ByteReaders.readFully(raf, raw, byteCount)
        val framesRead = got / info.frameSizeBytes
        if (framesRead <= 0) return 0

        val bps = info.bytesPerSample
        val sampleCount = framesRead * ch
        for (i in 0 until sampleCount) {
            val off = i * bps
            val v = if (info.isBigEndian) {
                when {
                    info.isFloat && info.bitDepth == 32 -> ByteReaders.float32BE(raw, off)
                    info.bitDepth == 16 -> ByteReaders.u16BE(raw, off).toShort().toInt() / 32768f
                    info.bitDepth == 24 -> ByteReaders.int24BE(raw, off) / 8388608f
                    info.bitDepth == 32 -> (ByteReaders.int32BE(raw, off).toDouble() / 2147483648.0).toFloat()
                    else -> 0f
                }
            } else {
                when {
                    info.isFloat && info.bitDepth == 32 -> ByteReaders.float32LE(raw, off)
                    info.bitDepth == 16 -> ByteReaders.u16LE(raw, off).toShort().toInt() / 32768f
                    info.bitDepth == 24 -> ByteReaders.int24LE(raw, off) / 8388608f
                    info.bitDepth == 32 -> (ByteReaders.int32LE(raw, off).toDouble() / 2147483648.0).toFloat()
                    else -> 0f
                }
            }
            out[i] = if (v.isFinite()) v.coerceIn(-1f, 1f) else 0f
        }

        frameCursor += framesRead
        return framesRead
    }

    override fun close() {
        raf.close()
    }

    companion object {
        fun parseHeader(bytes: ByteArray): PcmStreamInfo? {
            if (bytes.size < 12) return null
            if (ByteReaders.fourCc(bytes, 0) != "FORM") return null
            val formType = ByteReaders.fourCc(bytes, 8)
            val isAifc = formType == "AIFC"
            if (formType != "AIFF" && !isAifc) return null

            var pos = 12
            var channels = 0
            var numFrames = 0L
            var bitDepth = 0
            var sampleRate = 0
            var isBigEndian = true
            var isFloat = false
            var dataOffset = -1L
            var dataSize = 0L

            while (pos + 8 <= bytes.size) {
                val id = ByteReaders.fourCc(bytes, pos)
                val size = ByteReaders.u32BE(bytes, pos + 4)
                val body = pos + 8

                if (id == "COMM" && size >= 18 && body + 18 <= bytes.size) {
                    channels = ByteReaders.u16BE(bytes, body)
                    numFrames = ByteReaders.u32BE(bytes, body + 2)
                    bitDepth = ByteReaders.u16BE(bytes, body + 6)
                    val rate = ByteReaders.ieeeExtended80ToDouble(bytes, body + 8)
                    sampleRate = if (rate.isFinite() && rate > 0.0) Math.round(rate).toInt() else 0
                    if (isAifc && size >= 22 && body + 22 <= bytes.size) {
                        when (ByteReaders.fourCc(bytes, body + 18)) {
                            "NONE" -> {
                                isBigEndian = true
                                isFloat = false
                            }
                            "sowt" -> {
                                isBigEndian = false
                                isFloat = false
                            }
                            "fl32", "FL32" -> {
                                isBigEndian = true
                                isFloat = true
                            }
                            else -> return null // Compressed AIFC not supported here
                        }
                    }
                } else if (id == "SSND" && body + 8 <= bytes.size) {
                    val soundOffset = ByteReaders.u32BE(bytes, body)
                    dataOffset = body.toLong() + 8L + soundOffset
                    dataSize = (size - 8L - soundOffset).coerceAtLeast(0L)
                    break
                }

                val padded = size + (size and 1L)
                pos = (body.toLong() + padded).toInt()
                if (pos <= body) break
            }

            if (channels !in 1..2 || sampleRate <= 0 || dataOffset < 0) return null
            if (bitDepth !in setOf(16, 24, 32)) return null
            if (isFloat && bitDepth != 32) return null

            val frameSize = (bitDepth / 8) * channels
            val computedFrames = if (numFrames > 0L) numFrames else dataSize / frameSize
            return PcmStreamInfo(
                formatLabel = if (isAifc) "AIFC" else "AIFF",
                sampleRateHz = sampleRate,
                channels = channels,
                bitDepth = bitDepth,
                isFloat = isFloat,
                isBigEndian = isBigEndian,
                totalFrames = computedFrames,
                dataOffsetBytes = dataOffset,
                dataSizeBytes = dataSize,
            )
        }

        fun open(file: File): AiffReader? {
            if (!file.isFile || file.length() < 46L) return null
            val raf = runCatching { RandomAccessFile(file, "r") }.getOrNull() ?: return null
            return try {
                val headLen = minOf(file.length(), 65536L).toInt()
                val header = ByteArray(headLen)
                ByteReaders.readFully(raf, header, headLen)
                val info = parseHeader(header) ?: run {
                    raf.close()
                    return null
                }
                raf.seek(info.dataOffsetBytes)
                AiffReader(raf, info)
            } catch (_: Throwable) {
                runCatching { raf.close() }
                null
            }
        }
    }
}
