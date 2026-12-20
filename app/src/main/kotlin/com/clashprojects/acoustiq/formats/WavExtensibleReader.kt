package com.clashprojects.acoustiq.formats

import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile

/**
 * Reader for RIFF/WAVE files including WAVE_FORMAT_EXTENSIBLE (0xFFFE)
 * and IEEE 32-bit float (0x0003), which Android's built-in extractor can reject
 * or silently down-convert.
 */
class WavExtensibleReader private constructor(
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
            val v = when {
                info.isFloat && info.bitDepth == 32 -> ByteReaders.float32LE(raw, off)
                info.bitDepth == 16 -> {
                    val s = ByteReaders.u16LE(raw, off).toShort().toInt()
                    s / 32768f
                }
                info.bitDepth == 24 -> ByteReaders.int24LE(raw, off) / 8388608f
                info.bitDepth == 32 -> (ByteReaders.int32LE(raw, off).toDouble() / 2147483648.0).toFloat()
                else -> 0f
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
        private const val FORMAT_PCM = 0x0001
        private const val FORMAT_IEEE_FLOAT = 0x0003
        private const val FORMAT_EXTENSIBLE = 0xFFFE

        // Standard KSDATAFORMAT_SUBTYPE_PCM and KSDATAFORMAT_SUBTYPE_IEEE_FLOAT first 4 bytes (LE).
        private const val SUBTYPE_PCM_TAG = 0x0001
        private const val SUBTYPE_IEEE_FLOAT_TAG = 0x0003

        fun parseHeader(bytes: ByteArray): PcmStreamInfo? {
            if (bytes.size < 12) return null
            if (ByteReaders.fourCc(bytes, 0) != "RIFF" || ByteReaders.fourCc(bytes, 8) != "WAVE") {
                return null
            }

            var pos = 12
            var formatTag = -1
            var channels = 0
            var sampleRate = 0
            var bitsPerSample = 0
            var validBits = 0
            var isFloat = false
            var dataOffset = -1L
            var dataSize = 0L

            while (pos + 8 <= bytes.size) {
                val id = ByteReaders.fourCc(bytes, pos)
                val size = ByteReaders.u32LE(bytes, pos + 4)
                val body = pos + 8
                if (id == "fmt " && size >= 16 && body + 16 <= bytes.size) {
                    formatTag = ByteReaders.u16LE(bytes, body)
                    channels = ByteReaders.u16LE(bytes, body + 2)
                    sampleRate = ByteReaders.u32LE(bytes, body + 4).toInt()
                    bitsPerSample = ByteReaders.u16LE(bytes, body + 14)
                    validBits = bitsPerSample
                    if (formatTag == FORMAT_IEEE_FLOAT) {
                        isFloat = true
                    } else if (formatTag == FORMAT_EXTENSIBLE && size >= 40 && body + 40 <= bytes.size) {
                        val vBits = ByteReaders.u16LE(bytes, body + 18)
                        if (vBits in 8..32) validBits = vBits
                        val subTag = ByteReaders.u16LE(bytes, body + 24)
                        isFloat = (subTag == SUBTYPE_IEEE_FLOAT_TAG)
                        if (subTag != SUBTYPE_PCM_TAG && subTag != SUBTYPE_IEEE_FLOAT_TAG) {
                            return null
                        }
                    } else if (formatTag != FORMAT_PCM) {
                        return null
                    }
                } else if (id == "data") {
                    dataOffset = body.toLong()
                    dataSize = size
                    break
                }
                val padded = size + (size and 1L)
                pos = (body.toLong() + padded).toInt()
                if (pos <= body) break
            }

            if (channels !in 1..2 || sampleRate <= 0 || dataOffset < 0) return null
            if (bitsPerSample !in setOf(16, 24, 32)) return null
            if (isFloat && bitsPerSample != 32) return null

            val frameSize = (bitsPerSample / 8) * channels
            val totalFrames = dataSize / frameSize
            val label = when {
                formatTag == FORMAT_EXTENSIBLE && isFloat -> "WAV (Ext Float)"
                isFloat -> "WAV (Float)"
                formatTag == FORMAT_EXTENSIBLE -> "WAV (Ext)"
                else -> "WAV"
            }

            return PcmStreamInfo(
                formatLabel = label,
                sampleRateHz = sampleRate,
                channels = channels,
                bitDepth = bitsPerSample,
                isFloat = isFloat,
                isBigEndian = false,
                totalFrames = totalFrames,
                dataOffsetBytes = dataOffset,
                dataSizeBytes = dataSize,
            )
        }

        fun open(file: File): WavExtensibleReader? {
            if (!file.isFile || file.length() < 44L) return null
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
                WavExtensibleReader(raf, info)
            } catch (_: Throwable) {
                runCatching { raf.close() }
                null
            }
        }
    }
}
