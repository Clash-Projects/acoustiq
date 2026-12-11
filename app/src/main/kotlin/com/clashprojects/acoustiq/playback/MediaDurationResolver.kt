package com.clashprojects.acoustiq.playback

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.EOFException
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Multi-tier duration resolver for audio containers (`.m4a`, `.mp4`, `.flac`, `.aac`, etc.)
 * where Android MediaStore or `MediaFormat.KEY_DURATION` returns `0` (such as fragmented CMAF/DASH
 * MP4s with `mvhd/mdhd = 0` and `mvex/mehd` or `moof/trun` durations):
 * 1. Direct ISO-BMFF container box probing (`mvhd`, `mdhd`, `mehd`, `sidx`, `moof`/`trun`) — fast
 *    positional reads skipping `mdat` audio payloads, immune to Android `MPEG4Extractor` quirks.
 * 2. [MediaMetadataRetriever] metadata duration (for MP3/OGG/Opus/FLAC/WAV/DSF/other).
 * 3. [MediaExtractor] `MediaFormat.KEY_DURATION` metadata read only (no fake packet stepping).
 */
object MediaDurationResolver {

    fun resolveDurationMs(
        context: Context,
        filePath: String,
        contentUri: String?,
    ): Long {
        val containerMs = probeViaIsoBmffContainer(context, filePath, contentUri)
        if (containerMs > 0L) return containerMs

        val retrieverMs = probeViaMetadataRetriever(context, filePath, contentUri)
        if (retrieverMs > 0L) return retrieverMs

        return probeViaExtractorMetadataOnly(context, filePath, contentUri)
    }

    private fun probeViaMetadataRetriever(
        context: Context,
        filePath: String,
        contentUri: String?,
    ): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            val file = File(filePath)
            when {
                filePath.isNotBlank() && file.exists() -> retriever.setDataSource(file.absolutePath)
                !contentUri.isNullOrBlank() -> retriever.setDataSource(context, Uri.parse(contentUri))
                else -> return 0L
            }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.takeIf { it > 0L }
                ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun probeViaExtractorMetadataOnly(
        context: Context,
        filePath: String,
        contentUri: String?,
    ): Long {
        val extractor = MediaExtractor()
        return try {
            val file = File(filePath)
            when {
                filePath.isNotBlank() && file.exists() -> extractor.setDataSource(file.absolutePath)
                !contentUri.isNullOrBlank() && contentUri.startsWith("content://") ->
                    extractor.setDataSource(context, Uri.parse(contentUri), null)
                else -> return 0L
            }
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (!mime.startsWith("audio/")) continue
                if (fmt.containsKey(MediaFormat.KEY_DURATION)) {
                    val ms = fmt.getLong(MediaFormat.KEY_DURATION) / 1000L
                    if (ms > 0L) return ms
                }
            }
            0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun probeViaIsoBmffContainer(
        context: Context,
        filePath: String,
        contentUri: String?,
    ): Long {
        val file = File(filePath)
        if (filePath.isNotBlank() && file.exists()) {
            val rafMs = runCatching {
                RandomAccessFile(file, "r").use { raf ->
                    parseMp4Duration(SeekableFileSource(raf), raf.length())
                }
            }.getOrDefault(0L)
            if (rafMs > 0L) return rafMs
        }
        if (!contentUri.isNullOrBlank()) {
            return runCatching {
                context.contentResolver.openFileDescriptor(Uri.parse(contentUri), "r")?.use { pfd ->
                    java.io.FileInputStream(pfd.fileDescriptor).channel.use { ch ->
                        parseMp4Duration(SeekableChannelSource(ch), ch.size())
                    }
                } ?: context.contentResolver.openInputStream(Uri.parse(contentUri))?.use { stream ->
                    probeMp4DurationFromStream(stream)
                } ?: 0L
            }.getOrDefault(0L)
        }
        return 0L
    }

    /** Pure-JVM entry point for ISO-BMFF container duration probing (tests & byte arrays). */
    internal fun probeMp4DurationFromBytes(bytes: ByteArray): Long =
        parseMp4Duration(ByteArraySource(bytes), bytes.size.toLong())

    /** Streaming ISO-BMFF container duration probe skipping `mdat` without buffering whole file. */
    internal fun probeMp4DurationFromStream(stream: InputStream): Long {
        val head = readFullyUpTo(stream, 12)
        if (head.size < 12) return 0L
        val firstType = asciiType(head, 4)
        if (!isIsoContainerBox(firstType)) return 0L

        val headerList = mutableListOf<Byte>()
        for (b in head) headerList.add(b)
        // Parse top-level stream boxes without loading `mdat` payloads into RAM.
        val state = Mp4ScanState()
        val firstSize = readUInt32(head, 0)
        val firstHdr = if (firstSize == 1L) 16 else 8
        val firstTotal = if (firstSize == 1L) {
            val ext = readFullyUpTo(stream, 8)
            if (ext.size < 8) return 0L
            readUInt64(ext, 0)
        } else {
            firstSize
        }
        if (firstTotal < firstHdr) return 0L
        skipFully(stream, firstTotal - head.size)

        val buf = ByteArray(16)
        while (true) {
            val readHdr = readExactOrEof(stream, buf, 8)
            if (readHdr < 8) break
            val rawSize = readUInt32(buf, 0)
            val type = asciiType(buf, 4)
            var hdrSize = 8L
            val boxSize = when {
                rawSize == 1L -> {
                    if (readExactOrEof(stream, buf, 8) < 8) break
                    hdrSize = 16L
                    readUInt64(buf, 0)
                }
                rawSize == 0L -> Long.MAX_VALUE
                else -> rawSize
            }
            if (boxSize < hdrSize) break
            val payloadSize = if (boxSize == Long.MAX_VALUE) Long.MAX_VALUE else boxSize - hdrSize
            when (type) {
                "moov", "sidx", "moof" -> {
                    if (payloadSize > 16L * 1024L * 1024L) {
                        if (payloadSize == Long.MAX_VALUE) break
                        skipFully(stream, payloadSize)
                    } else {
                        val payload = readFullyUpTo(stream, payloadSize.toInt())
                        if (payload.size < payloadSize.toInt()) break
                        val fullBox = ByteArray(8 + payload.size)
                        val wrappedLen = 8 + payload.size
                        ByteBuffer.wrap(fullBox).order(ByteOrder.BIG_ENDIAN).putInt(wrappedLen)
                        type.toByteArray(Charsets.US_ASCII).copyInto(fullBox, 4)
                        payload.copyInto(fullBox, 8)
                        val mem = ByteArraySource(fullBox)
                        walkBoxes(mem, 0L, fullBox.size.toLong(), state, defaultSampleDuration = 0L, depth = 0)
                    }
                }
                else -> {
                    if (payloadSize == Long.MAX_VALUE) break
                    skipFully(stream, payloadSize)
                }
            }
        }
        return resolveDurationFromState(state)
    }

    internal interface BoxSource {
        fun readAt(offset: Long, length: Int): ByteArray
    }

    private class ByteArraySource(private val data: ByteArray) : BoxSource {
        override fun readAt(offset: Long, length: Int): ByteArray {
            if (offset < 0L || offset >= data.size || length <= 0) return ByteArray(0)
            val start = offset.toInt()
            val end = (start + length).coerceAtMost(data.size)
            return data.copyOfRange(start, end)
        }
    }

    private class SeekableFileSource(private val raf: RandomAccessFile) : BoxSource {
        override fun readAt(offset: Long, length: Int): ByteArray {
            if (offset < 0L || length <= 0) return ByteArray(0)
            val total = raf.length()
            if (offset >= total) return ByteArray(0)
            val toRead = length.coerceAtMost((total - offset).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            val buf = ByteArray(toRead)
            raf.seek(offset)
            var read = 0
            while (read < toRead) {
                val n = raf.read(buf, read, toRead - read)
                if (n < 0) break
                read += n
            }
            return if (read == toRead) buf else buf.copyOf(read)
        }
    }

    private class SeekableChannelSource(private val channel: java.nio.channels.FileChannel) : BoxSource {
        override fun readAt(offset: Long, length: Int): ByteArray {
            if (offset < 0L || length <= 0) return ByteArray(0)
            val total = channel.size()
            if (offset >= total) return ByteArray(0)
            val toRead = length.coerceAtMost((total - offset).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            val bb = ByteBuffer.allocate(toRead)
            var pos = offset
            while (bb.hasRemaining()) {
                val n = channel.read(bb, pos)
                if (n <= 0) break
                pos += n
            }
            return bb.array().copyOf(bb.position())
        }
    }

    private data class Mp4ScanState(
        var mvhdTimescale: Long = 0L,
        var mvhdDuration: Long = 0L,
        var mdhdTimescale: Long = 0L,
        var mdhdDuration: Long = 0L,
        var mehdDuration: Long = 0L,
        var sidxDurationMs: Long = 0L,
        var moofTicksTotal: Long = 0L,
    )

    private fun isIsoContainerBox(type: String): Boolean =
        type == "ftyp" || type == "moov" || type == "styp" || type == "free" || type == "wide"

    private fun parseMp4Duration(source: BoxSource, totalSize: Long): Long {
        if (totalSize < 12L) return 0L
        val firstHead = source.readAt(0L, 12)
        if (firstHead.size < 12) return 0L
        val firstType = asciiType(firstHead, 4)
        if (!isIsoContainerBox(firstType)) return 0L

        val state = Mp4ScanState()
        walkBoxes(source, startOffset = 0L, endOffset = totalSize, state = state, defaultSampleDuration = 0L, depth = 0)
        return resolveDurationFromState(state)
    }

    private fun resolveDurationFromState(state: Mp4ScanState): Long {
        if (state.mvhdTimescale > 0L && state.mvhdDuration > 0L && state.mvhdDuration != 0xFFFF_FFFFL) {
            return (state.mvhdDuration * 1000L) / state.mvhdTimescale
        }
        if (state.mdhdTimescale > 0L && state.mdhdDuration > 0L && state.mdhdDuration != 0xFFFF_FFFFL) {
            return (state.mdhdDuration * 1000L) / state.mdhdTimescale
        }
        if (state.mvhdTimescale > 0L && state.mehdDuration > 0L) {
            return (state.mehdDuration * 1000L) / state.mvhdTimescale
        }
        if (state.sidxDurationMs > 0L) {
            return state.sidxDurationMs
        }
        val ts = state.mdhdTimescale.takeIf { it > 0L } ?: state.mvhdTimescale
        if (ts > 0L && state.moofTicksTotal > 0L) {
            return (state.moofTicksTotal * 1000L) / ts
        }
        return 0L
    }

    private fun walkBoxes(
        source: BoxSource,
        startOffset: Long,
        endOffset: Long,
        state: Mp4ScanState,
        defaultSampleDuration: Long,
        depth: Int,
    ): Long {
        if (depth > 8) return defaultSampleDuration
        var pos = startOffset
        var currentDefaultDur = defaultSampleDuration

        while (pos + 8L <= endOffset) {
            val header = source.readAt(pos, 16)
            if (header.size < 8) break
            val rawSize = readUInt32(header, 0)
            val type = asciiType(header, 4)
            var headerSize = 8L
            val boxSize = when {
                rawSize == 0L -> endOffset - pos
                rawSize == 1L && header.size >= 16 -> {
                    headerSize = 16L
                    readUInt64(header, 8)
                }
                else -> rawSize
            }
            if (boxSize < headerSize || pos + boxSize > endOffset) break

            val payloadOffset = pos + headerSize
            val payloadLen = (boxSize - headerSize).coerceAtMost(4L * 1024L * 1024L).toInt()

            when (type) {
                "moov", "trak", "mdia", "mvex", "moof", "traf" -> {
                    currentDefaultDur = walkBoxes(
                        source = source,
                        startOffset = payloadOffset,
                        endOffset = pos + boxSize,
                        state = state,
                        defaultSampleDuration = if (type == "traf") 0L else currentDefaultDur,
                        depth = depth + 1,
                    )
                }
                "mvhd" -> if (payloadLen >= 20) {
                    val buf = source.readAt(payloadOffset, payloadLen.coerceAtMost(40))
                    val version = buf.getOrNull(0)?.toInt()?.and(0xFF) ?: -1
                    if (version == 0 && buf.size >= 20) {
                        state.mvhdTimescale = readUInt32(buf, 12)
                        state.mvhdDuration = readUInt32(buf, 16)
                    } else if (version == 1 && buf.size >= 32) {
                        state.mvhdTimescale = readUInt32(buf, 20)
                        state.mvhdDuration = readUInt64(buf, 24)
                    }
                }
                "mdhd" -> if (payloadLen >= 20) {
                    val buf = source.readAt(payloadOffset, payloadLen.coerceAtMost(40))
                    val version = buf.getOrNull(0)?.toInt()?.and(0xFF) ?: -1
                    if (version == 0 && buf.size >= 20) {
                        val ts = readUInt32(buf, 12)
                        val dur = readUInt32(buf, 16)
                        if (ts > 0L) {
                            state.mdhdTimescale = ts
                            if (dur > state.mdhdDuration) state.mdhdDuration = dur
                        }
                    } else if (version == 1 && buf.size >= 32) {
                        val ts = readUInt32(buf, 20)
                        val dur = readUInt64(buf, 24)
                        if (ts > 0L) {
                            state.mdhdTimescale = ts
                            if (dur > state.mdhdDuration) state.mdhdDuration = dur
                        }
                    }
                }
                "mehd" -> if (payloadLen >= 8) {
                    val buf = source.readAt(payloadOffset, payloadLen.coerceAtMost(16))
                    val version = buf.getOrNull(0)?.toInt()?.and(0xFF) ?: -1
                    if (version == 0 && buf.size >= 8) {
                        state.mehdDuration = readUInt32(buf, 4)
                    } else if (version == 1 && buf.size >= 12) {
                        state.mehdDuration = readUInt64(buf, 4)
                    }
                }
                "sidx" -> if (payloadLen >= 24) {
                    val buf = source.readAt(payloadOffset, payloadLen)
                    val version = buf[0].toInt() and 0xFF
                    val timescale = readUInt32(buf, 8)
                    val offsetAfterTimes = if (version == 0) 20 else 28
                    if (timescale > 0L && buf.size >= offsetAfterTimes + 4) {
                        val refCount = ((buf[offsetAfterTimes + 2].toInt() and 0xFF) shl 8) or
                            (buf[offsetAfterTimes + 3].toInt() and 0xFF)
                        var ticks = 0L
                        var refPos = offsetAfterTimes + 4
                        var i = 0
                        while (i < refCount && refPos + 12 <= buf.size) {
                            ticks += readUInt32(buf, refPos + 4)
                            refPos += 12
                            i++
                        }
                        if (ticks > 0L) {
                            state.sidxDurationMs += (ticks * 1000L) / timescale
                        }
                    }
                }
                "tfhd" -> if (payloadLen >= 8) {
                    val buf = source.readAt(payloadOffset, payloadLen.coerceAtMost(32))
                    val flags = readUInt24(buf, 1)
                    var cursor = 8
                    if ((flags and 0x000001) != 0) cursor += 8
                    if ((flags and 0x000002) != 0) cursor += 4
                    if ((flags and 0x000008) != 0 && cursor + 4 <= buf.size) {
                        currentDefaultDur = readUInt32(buf, cursor)
                    }
                }
                "trun" -> if (payloadLen >= 8) {
                    val buf = source.readAt(payloadOffset, payloadLen)
                    val flags = readUInt24(buf, 1)
                    val sampleCount = readUInt32(buf, 4)
                    var cursor = 8
                    if ((flags and 0x000001) != 0) cursor += 4
                    if ((flags and 0x000004) != 0) cursor += 4
                    val hasSampleDur = (flags and 0x000100) != 0
                    val hasSampleSize = (flags and 0x000200) != 0
                    val hasSampleFlags = (flags and 0x000400) != 0
                    val hasSampleCts = (flags and 0x000800) != 0

                    if (!hasSampleDur && currentDefaultDur > 0L) {
                        state.moofTicksTotal += sampleCount * currentDefaultDur
                    } else if (hasSampleDur) {
                        val rowStride = 4 +
                            (if (hasSampleSize) 4 else 0) +
                            (if (hasSampleFlags) 4 else 0) +
                            (if (hasSampleCts) 4 else 0)
                        var idx = 0L
                        while (idx < sampleCount && cursor + rowStride <= buf.size) {
                            state.moofTicksTotal += readUInt32(buf, cursor)
                            cursor += rowStride
                            idx++
                        }
                    }
                }
            }
            pos += boxSize
        }
        return currentDefaultDur
    }

    private fun readExactOrEof(stream: InputStream, buf: ByteArray, count: Int): Int {
        var total = 0
        while (total < count) {
            val n = stream.read(buf, total, count - total)
            if (n < 0) break
            total += n
        }
        return total
    }

    private fun readFullyUpTo(stream: InputStream, count: Int): ByteArray {
        val buf = ByteArray(count.coerceAtLeast(0))
        val n = readExactOrEof(stream, buf, count)
        return if (n == count) buf else buf.copyOf(n)
    }

    private fun skipFully(stream: InputStream, bytes: Long) {
        var rem = bytes
        val scratch = ByteArray(8192)
        while (rem > 0L) {
            val skipped = stream.skip(rem)
            if (skipped > 0L) {
                rem -= skipped
            } else {
                val n = stream.read(scratch, 0, minOf(rem, scratch.size.toLong()).toInt())
                if (n < 0) break
                rem -= n
            }
        }
    }

    private fun asciiType(buf: ByteArray, offset: Int): String =
        String(buf, offset, 4, Charsets.US_ASCII)

    private fun readUInt24(buf: ByteArray, offset: Int): Int =
        ((buf[offset].toInt() and 0xFF) shl 16) or
            ((buf[offset + 1].toInt() and 0xFF) shl 8) or
            (buf[offset + 2].toInt() and 0xFF)

    private fun readUInt32(buf: ByteArray, offset: Int): Long =
        ByteBuffer.wrap(buf, offset, 4).order(ByteOrder.BIG_ENDIAN).int.toLong() and 0xFFFF_FFFFL

    private fun readUInt64(buf: ByteArray, offset: Int): Long {
        if (offset + 8 > buf.size) throw EOFException()
        return ByteBuffer.wrap(buf, offset, 8).order(ByteOrder.BIG_ENDIAN).long.coerceAtLeast(0L)
    }
}
