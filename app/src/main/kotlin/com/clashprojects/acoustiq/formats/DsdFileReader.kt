package com.clashprojects.acoustiq.formats

import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile

/**
 * Container parser and planar DSD byte streamer for .dsf (LSB-first block-interleaved)
 * and .dff / DSDIFF (MSB-first byte-interleaved) files.
 */
class DsdFileReader private constructor(
    private val raf: RandomAccessFile,
    val info: PcmStreamInfo,
    val isDsf: Boolean,
) : Closeable {

    private var currentBytePerChannel: Long = 0L
    private val totalBytesPerChannel: Long
        get() = info.dataSizeBytes / info.channels.coerceAtLeast(1)

    fun seekToFrame(targetPcmFrame: Long) {
        val ratioBits = if (info.sampleRateHz > 0) info.dsdBitRateHz / info.sampleRateHz else 32
        val bytePerFrame = (ratioBits / 8).coerceAtLeast(1)
        var targetByte = targetPcmFrame * bytePerFrame
        if (isDsf && info.blockSizePerChannel > 0) {
            val block = info.blockSizePerChannel.toLong()
            targetByte = (targetByte / block) * block
        }
        currentBytePerChannel = targetByte.coerceIn(0L, totalBytesPerChannel)
        val fileOffset = if (isDsf && info.blockSizePerChannel > 0) {
            val blockIndex = currentBytePerChannel / info.blockSizePerChannel
            info.dataOffsetBytes + blockIndex * info.blockSizePerChannel.toLong() * info.channels
        } else {
            info.dataOffsetBytes + currentBytePerChannel * info.channels
        }
        raf.seek(fileOffset)
    }

    /**
     * Reads up to [requestedBytesPerChannel] planar DSD bytes into [leftOut] / [rightOut].
     * De-interleaves .dsf channel blocks or .dff byte pairs automatically.
     */
    fun readPlanarBytes(
        leftOut: ByteArray,
        rightOut: ByteArray?,
        requestedBytesPerChannel: Int,
    ): Int {
        val remaining = (totalBytesPerChannel - currentBytePerChannel).coerceAtLeast(0L)
        if (remaining == 0L || requestedBytesPerChannel <= 0) return 0
        val target = minOf(
            requestedBytesPerChannel.toLong(),
            remaining,
            leftOut.size.toLong(),
            (rightOut?.size ?: leftOut.size).toLong(),
        ).toInt()
        if (target <= 0) return 0

        val written = if (isDsf && info.blockSizePerChannel > 0) {
            readDsfBlocks(leftOut, rightOut, target)
        } else {
            readDffInterleaved(leftOut, rightOut, target)
        }
        currentBytePerChannel += written
        return written
    }

    private fun readDsfBlocks(leftOut: ByteArray, rightOut: ByteArray?, target: Int): Int {
        val block = info.blockSizePerChannel
        val ch = info.channels
        var written = 0
        val scratch = ByteArray(block)

        while (written < target) {
            val leftGot = ByteReaders.readFully(raf, scratch, block)
            if (leftGot <= 0) break
            val copyLen = minOf(leftGot, target - written)
            System.arraycopy(scratch, 0, leftOut, written, copyLen)

            if (ch == 2) {
                val rightGot = ByteReaders.readFully(raf, scratch, block)
                if (rightGot > 0 && rightOut != null) {
                    System.arraycopy(scratch, 0, rightOut, written, minOf(rightGot, copyLen))
                }
            }
            written += copyLen
        }
        return written
    }

    private fun readDffInterleaved(leftOut: ByteArray, rightOut: ByteArray?, target: Int): Int {
        val ch = info.channels
        val raw = ByteArray(target * ch)
        val got = ByteReaders.readFully(raf, raw, raw.size)
        val frames = got / ch
        if (frames <= 0) return 0

        if (ch == 1) {
            System.arraycopy(raw, 0, leftOut, 0, frames)
        } else {
            var idx = 0
            for (i in 0 until frames) {
                leftOut[i] = raw[idx++]
                if (rightOut != null) rightOut[i] = raw[idx]
                idx++
            }
        }
        return frames
    }

    override fun close() {
        raf.close()
    }

    companion object {
        fun parseHeader(bytes: ByteArray, dacSupports176k: Boolean = false): Pair<PcmStreamInfo, Boolean>? {
            parseDsfHeader(bytes, dacSupports176k)?.let { return it to true }
            parseDffHeader(bytes, dacSupports176k)?.let { return it to false }
            return null
        }

        internal fun parseDsfHeader(bytes: ByteArray, dacSupports176k: Boolean): PcmStreamInfo? {
            if (bytes.size < 92) return null
            if (ByteReaders.fourCc(bytes, 0) != "DSD ") return null
            if (ByteReaders.fourCc(bytes, 28) != "fmt ") return null

            val fmtSize = ByteReaders.u64LE(bytes, 32)
            if (fmtSize < 52L) return null
            val channels = ByteReaders.u32LE(bytes, 52).toInt()
            val dsdRate = ByteReaders.u32LE(bytes, 56).toInt()
            val bitsPerSample = ByteReaders.u32LE(bytes, 60).toInt()
            val sampleCountPerCh = ByteReaders.u64LE(bytes, 64)
            val blockSize = ByteReaders.u32LE(bytes, 72).toInt()

            if (channels !in 1..2 || dsdRate <= 0 || blockSize <= 0) return null
            val dataHeaderPos = (28L + fmtSize).toInt()
            if (dataHeaderPos + 12 > bytes.size) return null
            if (ByteReaders.fourCc(bytes, dataHeaderPos) != "data") return null
            val dataChunkSize = ByteReaders.u64LE(bytes, dataHeaderPos + 4)
            val dataOffset = (dataHeaderPos + 12).toLong()
            val dataBytes = (dataChunkSize - 12L).coerceAtLeast(0L)

            val pcmRate = NativeDsdDecimator.chooseTargetPcmRate(dsdRate, dacSupports176k)
            val ratio = (dsdRate / pcmRate).coerceAtLeast(1)
            val pcmFrames = if (sampleCountPerCh > 0L) sampleCountPerCh / ratio else (dataBytes * 8L / channels) / ratio

            return PcmStreamInfo(
                formatLabel = "DSF (DSD${dsdRate / 44100})",
                sampleRateHz = pcmRate,
                channels = channels,
                bitDepth = 32,
                isFloat = true,
                isBigEndian = false,
                totalFrames = pcmFrames,
                dataOffsetBytes = dataOffset,
                dataSizeBytes = dataBytes,
                blockSizePerChannel = blockSize,
                lsbFirst = bitsPerSample != 8, // DSF spec stores 1 = LSB-first
                dsdBitRateHz = dsdRate,
            )
        }

        internal fun parseDffHeader(bytes: ByteArray, dacSupports176k: Boolean): PcmStreamInfo? {
            if (bytes.size < 16) return null
            if (ByteReaders.fourCc(bytes, 0) != "FRM8" || ByteReaders.fourCc(bytes, 12) != "DSD ") {
                return null
            }

            var pos = 16
            var dsdRate = 0
            var channels = 0
            var dataOffset = -1L
            var dataSize = 0L

            while (pos + 12 <= bytes.size) {
                val id = ByteReaders.fourCc(bytes, pos)
                val size = ByteReaders.u64BE(bytes, pos + 4)
                val body = pos + 12
                if (id == "PROP" && body + 4 <= bytes.size && ByteReaders.fourCc(bytes, body) == "SND ") {
                    var sub = body + 4
                    val propEnd = minOf(bytes.size, (body + size).toInt())
                    while (sub + 12 <= propEnd) {
                        val subId = ByteReaders.fourCc(bytes, sub)
                        val subSize = ByteReaders.u64BE(bytes, sub + 4)
                        val subBody = sub + 12
                        if (subId == "FS  " && subSize >= 4L && subBody + 4 <= propEnd) {
                            dsdRate = ByteReaders.u32BE(bytes, subBody).toInt()
                        } else if (subId == "CHNL" && subSize >= 2L && subBody + 2 <= propEnd) {
                            channels = ByteReaders.u16BE(bytes, subBody)
                        } else if (subId == "CMPR" && subSize >= 4L && subBody + 4 <= propEnd) {
                            // Only uncompressed DSD is supported (reject DST).
                            if (ByteReaders.fourCc(bytes, subBody) != "DSD ") return null
                        }
                        val next = (subBody + subSize + (subSize and 1L)).toInt()
                        if (next <= sub) break
                        sub = next
                    }
                } else if (id == "DSD ") {
                    dataOffset = body.toLong()
                    dataSize = size
                    break
                }
                val next = (body + size + (size and 1L)).toInt()
                if (next <= pos) break
                pos = next
            }

            if (channels !in 1..2 || dsdRate <= 0 || dataOffset < 0) return null
            val pcmRate = NativeDsdDecimator.chooseTargetPcmRate(dsdRate, dacSupports176k)
            val ratio = (dsdRate / pcmRate).coerceAtLeast(1)
            val pcmFrames = (dataSize * 8L / channels) / ratio

            return PcmStreamInfo(
                formatLabel = "DFF (DSD${dsdRate / 44100})",
                sampleRateHz = pcmRate,
                channels = channels,
                bitDepth = 32,
                isFloat = true,
                isBigEndian = true,
                totalFrames = pcmFrames,
                dataOffsetBytes = dataOffset,
                dataSizeBytes = dataSize,
                blockSizePerChannel = 0,
                lsbFirst = false, // DSDIFF (.dff) is MSB-first
                dsdBitRateHz = dsdRate,
            )
        }

        fun open(file: File, dacSupports176k: Boolean = false): DsdFileReader? {
            if (!file.isFile || file.length() < 92L) return null
            val raf = runCatching { RandomAccessFile(file, "r") }.getOrNull() ?: return null
            return try {
                val headLen = minOf(file.length(), 65536L).toInt()
                val header = ByteArray(headLen)
                ByteReaders.readFully(raf, header, headLen)
                val parsed = parseHeader(header, dacSupports176k) ?: run {
                    raf.close()
                    return null
                }
                raf.seek(parsed.first.dataOffsetBytes)
                DsdFileReader(raf, parsed.first, parsed.second)
            } catch (_: Throwable) {
                runCatching { raf.close() }
                null
            }
        }
    }
}
