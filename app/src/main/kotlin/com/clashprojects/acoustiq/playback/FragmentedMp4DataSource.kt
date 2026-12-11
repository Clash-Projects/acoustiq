package com.clashprojects.acoustiq.playback

import android.content.Context
import android.media.MediaDataSource
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/**
 * Pure-Kotlin ISO-BMFF index builder + zero-disk-modification virtual [MediaDataSource] for
 * unindexed fragmented MP4 (`.m4a` / `.mp4` / CMAF / DASH) files.
 *
 * When a fragmented file has `moov/mvex` + `moof`/`mdat` pairs without an inline `sidx` box,
 * Android's native `MediaExtractor` reports `0:00` duration and cannot seek past fragment 0.
 * [FragmentedMp4Index] builds a standard virtual `sidx` inserted logically right after `moov` and
 * patches zeroed `mvhd`/`mdhd` durations in RAM, making both duration and seeking work seamlessly
 * without touching the user's file on disk.
 */
object FragmentedMp4Index {

    private const val MAX_MOOV_BYTES = 16L * 1024L * 1024L
    private const val MAX_MOOF_BYTES = 4L * 1024L * 1024L

    data class BytePatch(
        val physicalOffset: Long,
        val replacement: ByteArray,
    )

    data class VirtualIndexPlan(
        val physicalSize: Long,
        val insertOffset: Long,
        val insertedSidx: ByteArray,
        val patches: List<BytePatch>,
        val durationMs: Long,
    ) {
        val virtualSize: Long get() = physicalSize + insertedSidx.size
    }

    internal interface PositionalReader {
        fun readAt(offset: Long, length: Int): ByteArray
    }

    internal class ByteArrayReader(private val data: ByteArray) : PositionalReader {
        override fun readAt(offset: Long, length: Int): ByteArray {
            if (offset < 0L || offset >= data.size || length <= 0) return ByteArray(0)
            val start = offset.toInt()
            val end = (start + length).coerceAtMost(data.size)
            return data.copyOfRange(start, end)
        }
    }

    private class FileChannelReader(
        private val channel: FileChannel,
        private val size: Long,
    ) : PositionalReader {
        override fun readAt(offset: Long, length: Int): ByteArray {
            if (offset < 0L || offset >= size || length <= 0) return ByteArray(0)
            val toRead = length.coerceAtMost((size - offset).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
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

    /** Inspects an in-memory MP4/M4A byte array (pure JVM testable). */
    fun inspectBytes(bytes: ByteArray): VirtualIndexPlan? =
        buildPlan(ByteArrayReader(bytes), bytes.size.toLong())

    /** Inspects a seekable [FileChannel] covering only `moov` + `moof` headers (`mdat` skipped). */
    fun inspectChannel(channel: FileChannel, size: Long): VirtualIndexPlan? =
        buildPlan(FileChannelReader(channel, size), size)

    private data class FragmentEntry(
        val offset: Long,
        var end: Long,
        val ticks: Long,
        val decodeTime: Long?,
    )

    private data class ChildBox(
        val type: String,
        val start: Int,
        val payload: Int,
        val end: Int,
    )

    private fun buildPlan(reader: PositionalReader, totalSize: Long): VirtualIndexPlan? {
        if (totalSize < 32L) return null
        val head = reader.readAt(0L, 12)
        if (head.size < 12) return null
        val firstType = asciiType(head, 4)
        if (firstType != "ftyp" && firstType != "moov" && firstType != "styp" && firstType != "free" && firstType != "wide") {
            return null
        }

        var pos = 0L
        var moovPayloadStart = -1L
        var moovEnd = -1L
        val moofRanges = mutableListOf<Pair<Long, Long>>() // (boxStart, boxEnd)

        while (pos + 8L <= totalSize) {
            val h = reader.readAt(pos, 16)
            if (h.size < 8) break
            val rawSize = readUInt32(h, 0)
            val type = asciiType(h, 4)
            var hdr = 8L
            val boxSize = when {
                rawSize == 0L -> totalSize - pos
                rawSize == 1L && h.size >= 16 -> {
                    hdr = 16L
                    readUInt64(h, 8)
                }
                else -> rawSize
            }
            if (boxSize < hdr || pos + boxSize > totalSize) break

            when (type) {
                // Already indexed: let native extractor read natively.
                "sidx" -> return null
                "moov" -> {
                    if (moovPayloadStart < 0L) {
                        val payloadLen = boxSize - hdr
                        if (payloadLen > MAX_MOOV_BYTES) return null
                        moovPayloadStart = pos + hdr
                        moovEnd = pos + boxSize
                    }
                }
                "moof" -> {
                    if (moovPayloadStart >= 0L && boxSize - hdr <= MAX_MOOF_BYTES) {
                        moofRanges += pos to (pos + boxSize)
                    }
                }
            }
            pos += boxSize
        }

        if (moovPayloadStart < 0L || moofRanges.isEmpty() || moofRanges.first().first < moovEnd) {
            return null
        }

        val moovLen = (moovEnd - moovPayloadStart).toInt()
        val moovBytes = reader.readAt(moovPayloadStart, moovLen)
        if (moovBytes.size < moovLen) return null

        val moovChildren = listChildren(moovBytes, 0, moovBytes.size)
        val mvexBox = moovChildren.firstOrNull { it.type == "mvex" } ?: return null

        // Locate mvhd for timescale and zero-duration patching.
        val mvhdBox = moovChildren.firstOrNull { it.type == "mvhd" }
        var mvhdTimescale = 0L
        var mvhdDuration = 0L
        var mvhdDurOffset = -1L
        var mvhdDurIs64 = false
        if (mvhdBox != null && mvhdBox.end - mvhdBox.payload >= 20) {
            val ver = moovBytes[mvhdBox.payload].toInt() and 0xFF
            if (ver == 0) {
                mvhdTimescale = readUInt32(moovBytes, mvhdBox.payload + 12)
                mvhdDuration = readUInt32(moovBytes, mvhdBox.payload + 16)
                mvhdDurOffset = moovPayloadStart + mvhdBox.payload + 16
                mvhdDurIs64 = false
            } else if (ver == 1 && mvhdBox.end - mvhdBox.payload >= 32) {
                mvhdTimescale = readUInt32(moovBytes, mvhdBox.payload + 20)
                mvhdDuration = readUInt64(moovBytes, mvhdBox.payload + 24)
                mvhdDurOffset = moovPayloadStart + mvhdBox.payload + 24
                mvhdDurIs64 = true
            }
        }

        // Find the sound track (`hdlr == soun`).
        var soundTrackId = -1L
        var mdhdTimescale = 0L
        var mdhdDuration = 0L
        var mdhdDurOffset = -1L
        var mdhdDurIs64 = false

        for (trak in moovChildren.filter { it.type == "trak" }) {
            val trakChildren = listChildren(moovBytes, trak.payload, trak.end)
            val mdia = trakChildren.firstOrNull { it.type == "mdia" } ?: continue
            val mdiaChildren = listChildren(moovBytes, mdia.payload, mdia.end)
            val hdlr = mdiaChildren.firstOrNull { it.type == "hdlr" } ?: continue
            if (hdlr.end - hdlr.payload < 12) continue
            if (asciiType(moovBytes, hdlr.payload + 8) != "soun") continue

            val tkhd = trakChildren.firstOrNull { it.type == "tkhd" } ?: continue
            val tkhdVer = moovBytes[tkhd.payload].toInt() and 0xFF
            val tkhdTrackId = if (tkhdVer == 1 && tkhd.end - tkhd.payload >= 24) {
                readUInt32(moovBytes, tkhd.payload + 20)
            } else if (tkhdVer == 0 && tkhd.end - tkhd.payload >= 16) {
                readUInt32(moovBytes, tkhd.payload + 12)
            } else {
                continue
            }

            val mdhd = mdiaChildren.firstOrNull { it.type == "mdhd" } ?: continue
            val mdhdVer = moovBytes[mdhd.payload].toInt() and 0xFF
            if (mdhdVer == 0 && mdhd.end - mdhd.payload >= 20) {
                mdhdTimescale = readUInt32(moovBytes, mdhd.payload + 12)
                mdhdDuration = readUInt32(moovBytes, mdhd.payload + 16)
                mdhdDurOffset = moovPayloadStart + mdhd.payload + 16
                mdhdDurIs64 = false
            } else if (mdhdVer == 1 && mdhd.end - mdhd.payload >= 32) {
                mdhdTimescale = readUInt32(moovBytes, mdhd.payload + 20)
                mdhdDuration = readUInt64(moovBytes, mdhd.payload + 24)
                mdhdDurOffset = moovPayloadStart + mdhd.payload + 24
                mdhdDurIs64 = true
            }
            soundTrackId = tkhdTrackId
            break
        }

        if (soundTrackId < 0L || mdhdTimescale <= 0L) return null

        // Extract trex default sample duration for the sound track.
        var trexDefaultDuration = 0L
        for (trex in listChildren(moovBytes, mvexBox.payload, mvexBox.end).filter { it.type == "trex" }) {
            if (trex.end - trex.payload >= 16 && readUInt32(moovBytes, trex.payload + 4) == soundTrackId) {
                trexDefaultDuration = readUInt32(moovBytes, trex.payload + 12)
                break
            }
        }

        val fragments = ArrayList<FragmentEntry>(moofRanges.size)
        for (i in moofRanges.indices) {
            val (mStart, mEnd) = moofRanges[i]
            val moofHdr = reader.readAt(mStart, 16)
            val hdrSize = if (moofHdr.size >= 8 && readUInt32(moofHdr, 0) == 1L) 16L else 8L
            val payloadStart = mStart + hdrSize
            val payloadSize = (mEnd - payloadStart).toInt()
            if (payloadSize <= 0) return null
            val moofBytes = reader.readAt(payloadStart, payloadSize)
            if (moofBytes.size < payloadSize) return null

            var fragTicks = 0L
            var fragDecodeTime: Long? = null
            var foundMatchingTraf = false

            for (traf in listChildren(moofBytes, 0, moofBytes.size).filter { it.type == "traf" }) {
                val trafChildren = listChildren(moofBytes, traf.payload, traf.end)
                val tfhd = trafChildren.firstOrNull { it.type == "tfhd" } ?: continue
                if (tfhd.end - tfhd.payload < 8) continue
                if (readUInt32(moofBytes, tfhd.payload + 4) != soundTrackId) continue

                foundMatchingTraf = true
                val tfFlags = readUInt24(moofBytes, tfhd.payload + 1)
                var at = tfhd.payload + 8
                if ((tfFlags and 0x000001) != 0) at += 8
                if ((tfFlags and 0x000002) != 0) at += 4
                val defaultDur = if ((tfFlags and 0x000008) != 0 && at + 4 <= tfhd.end) {
                    readUInt32(moofBytes, at)
                } else {
                    trexDefaultDuration
                }

                fragDecodeTime = trafChildren.firstOrNull { it.type == "tfdt" }?.let { tfdt ->
                    val len = tfdt.end - tfdt.payload
                    val ver = moofBytes[tfdt.payload].toInt() and 0xFF
                    when {
                        ver == 1 && len >= 12 -> readUInt64(moofBytes, tfdt.payload + 4)
                        ver == 0 && len >= 8 -> readUInt32(moofBytes, tfdt.payload + 4)
                        else -> null
                    }
                }

                for (trun in trafChildren.filter { it.type == "trun" }) {
                    fragTicks += sumTrunTicks(moofBytes, trun.payload, trun.end, defaultDur)
                }
                break
            }

            if (!foundMatchingTraf || fragTicks <= 0L) return null
            val nextStart = moofRanges.getOrNull(i + 1)?.first ?: totalSize
            if (nextStart - mStart <= 0L) return null
            fragments += FragmentEntry(
                offset = mStart,
                end = nextStart,
                ticks = fragTicks,
                decodeTime = fragDecodeTime,
            )
        }

        val totalTicks = fragments.sumOf { it.ticks }
        if (totalTicks <= 0L) return null

        val sidxSize = 40 + 12 * fragments.size
        val firstOffset = (fragments.first().offset - moovEnd).coerceAtLeast(0L)
        val sidx = ByteArray(sidxSize)
        writeU32(sidx, 0, sidxSize.toLong())
        "sidx".toByteArray(Charsets.US_ASCII).copyInto(sidx, 4)
        sidx[8] = 1 // version 1: 64-bit earliest_presentation_time & first_offset
        writeU32(sidx, 12, soundTrackId)
        writeU32(sidx, 16, mdhdTimescale)
        writeU64(sidx, 20, fragments.first().decodeTime ?: 0L)
        writeU64(sidx, 28, firstOffset)
        sidx[38] = ((fragments.size shr 8) and 0xFF).toByte()
        sidx[39] = (fragments.size and 0xFF).toByte()
        for (i in fragments.indices) {
            val f = fragments[i]
            val at = 40 + 12 * i
            writeU32(sidx, at, f.end - f.offset)
            writeU32(sidx, at + 4, f.ticks)
            writeU32(sidx, at + 8, 0x9000_0000L) // starts_with_SAP = 1, SAP_type = 1
        }

        val patches = mutableListOf<BytePatch>()
        if (mdhdDurOffset >= 0L && (mdhdDuration == 0L || mdhdDuration == 0xFFFF_FFFFL)) {
            patches += durationPatch(mdhdDurOffset, mdhdDurIs64, totalTicks)
        }
        if (mvhdDurOffset >= 0L && mvhdTimescale > 0L && (mvhdDuration == 0L || mvhdDuration == 0xFFFF_FFFFL)) {
            val mvhdTicks = (totalTicks * mvhdTimescale) / mdhdTimescale
            if (mvhdTicks > 0L) {
                patches += durationPatch(mvhdDurOffset, mvhdDurIs64, mvhdTicks)
            }
        }

        return VirtualIndexPlan(
            physicalSize = totalSize,
            insertOffset = moovEnd,
            insertedSidx = sidx,
            patches = patches,
            durationMs = (totalTicks * 1000L) / mdhdTimescale,
        )
    }

    private fun durationPatch(offset: Long, is64: Boolean, value: Long): BytePatch {
        val bytes = ByteArray(if (is64) 8 else 4)
        if (is64) writeU64(bytes, 0, value) else writeU32(bytes, 0, value)
        return BytePatch(offset, bytes)
    }

    private fun sumTrunTicks(b: ByteArray, payload: Int, end: Int, defaultDur: Long): Long {
        if (end - payload < 8) return 0L
        val flags = readUInt24(b, payload + 1)
        val count = readUInt32(b, payload + 4)
        if ((flags and 0x000100) == 0) return count * defaultDur
        var cursor = payload + 8
        if ((flags and 0x000001) != 0) cursor += 4
        if ((flags and 0x000004) != 0) cursor += 4
        val stride = 4 +
            (if ((flags and 0x000200) != 0) 4 else 0) +
            (if ((flags and 0x000400) != 0) 4 else 0) +
            (if ((flags and 0x000800) != 0) 4 else 0)
        var total = 0L
        var i = 0L
        while (i < count && cursor + 4 <= end) {
            total += readUInt32(b, cursor)
            cursor += stride
            i++
        }
        return total
    }

    private fun listChildren(b: ByteArray, start: Int, end: Int): List<ChildBox> {
        val out = mutableListOf<ChildBox>()
        var pos = start
        while (pos + 8 <= end) {
            val rawSize = readUInt32(b, pos)
            val type = asciiType(b, pos + 4)
            var hdr = 8
            val boxSize = when {
                rawSize == 0L -> (end - pos).toLong()
                rawSize == 1L && pos + 16 <= end -> {
                    hdr = 16
                    readUInt64(b, pos + 8)
                }
                else -> rawSize
            }
            if (boxSize < hdr || pos + boxSize > end) break
            val boxEnd = (pos + boxSize).toInt()
            out += ChildBox(type = type, start = pos, payload = pos + hdr, end = boxEnd)
            pos = boxEnd
        }
        return out
    }

    private fun asciiType(buf: ByteArray, offset: Int): String =
        String(buf, offset, 4, Charsets.US_ASCII)

    private fun readUInt24(buf: ByteArray, offset: Int): Int =
        ((buf[offset].toInt() and 0xFF) shl 16) or
            ((buf[offset + 1].toInt() and 0xFF) shl 8) or
            (buf[offset + 2].toInt() and 0xFF)

    private fun readUInt32(buf: ByteArray, offset: Int): Long =
        ByteBuffer.wrap(buf, offset, 4).order(ByteOrder.BIG_ENDIAN).int.toLong() and 0xFFFF_FFFFL

    private fun readUInt64(buf: ByteArray, offset: Int): Long =
        ByteBuffer.wrap(buf, offset, 8).order(ByteOrder.BIG_ENDIAN).long.coerceAtLeast(0L)

    private fun writeU32(buf: ByteArray, offset: Int, value: Long) {
        buf[offset] = ((value ushr 24) and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 16) and 0xFF).toByte()
        buf[offset + 2] = ((value ushr 8) and 0xFF).toByte()
        buf[offset + 3] = (value and 0xFF).toByte()
    }

    private fun writeU64(buf: ByteArray, offset: Int, value: Long) {
        writeU32(buf, offset, value ushr 32)
        writeU32(buf, offset + 4, value and 0xFFFF_FFFFL)
    }
}

/**
 * Pure-JVM stream mapper applying [FragmentedMp4Index.VirtualIndexPlan] over any backing reader:
 * splices `insertedSidx` at `insertOffset` and overlays `patches` inside `moov` without allocating
 * or mutating the physical audio file.
 */
internal class VirtualOverlayMapper(
    private val plan: FragmentedMp4Index.VirtualIndexPlan,
    private val physicalReadAt: (physicalOffset: Long, dest: ByteArray, destOffset: Int, len: Int) -> Int,
) {
    val virtualSize: Long get() = plan.virtualSize

    fun read(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (size <= 0) return 0
        if (position < 0L || position >= virtualSize) return -1

        val clampedTotal = size.toLong().coerceAtMost(virtualSize - position).toInt()
        val sidxStart = plan.insertOffset
        val sidxEnd = sidxStart + plan.insertedSidx.size

        var written = 0
        while (written < clampedTotal) {
            val vPos = position + written
            val rem = clampedTotal - written

            when {
                vPos < sidxStart -> {
                    val chunkLen = rem.toLong().coerceAtMost(sidxStart - vPos).toInt()
                    val n = physicalReadAt(vPos, buffer, offset + written, chunkLen)
                    if (n <= 0) break
                    applyPatches(vPos, buffer, offset + written, n)
                    written += n
                }
                vPos < sidxEnd -> {
                    val sidxOffset = (vPos - sidxStart).toInt()
                    val chunkLen = minOf(rem, plan.insertedSidx.size - sidxOffset)
                    plan.insertedSidx.copyInto(buffer, offset + written, sidxOffset, sidxOffset + chunkLen)
                    written += chunkLen
                }
                else -> {
                    val physPos = vPos - plan.insertedSidx.size
                    val n = physicalReadAt(physPos, buffer, offset + written, rem)
                    if (n <= 0) break
                    written += n
                }
            }
        }
        return if (written == 0 && clampedTotal > 0) -1 else written
    }

    private fun applyPatches(physStart: Long, buffer: ByteArray, bufOffset: Int, len: Int) {
        val physEnd = physStart + len
        for (patch in plan.patches) {
            val pStart = patch.physicalOffset
            val pEnd = pStart + patch.replacement.size
            val overlapStart = maxOf(physStart, pStart)
            val overlapEnd = minOf(physEnd, pEnd)
            if (overlapStart < overlapEnd) {
                val srcIdx = (overlapStart - pStart).toInt()
                val dstIdx = bufOffset + (overlapStart - physStart).toInt()
                val count = (overlapEnd - overlapStart).toInt()
                patch.replacement.copyInto(buffer, dstIdx, srcIdx, srcIdx + count)
            }
        }
    }
}

/**
 * Android [MediaDataSource] exposing a virtual `sidx`-indexed MP4 stream to `MediaExtractor`
 * while keeping the underlying file untouched on disk.
 */
class FragmentedMp4MediaDataSource(
    private val channel: FileChannel,
    private val backingCloseable: Closeable,
    private val plan: FragmentedMp4Index.VirtualIndexPlan,
) : MediaDataSource() {

    val durationMs: Long get() = plan.durationMs

    private val mapper = VirtualOverlayMapper(plan) { physOffset, dest, destOffset, len ->
        val bb = ByteBuffer.wrap(dest, destOffset, len)
        var pos = physOffset
        var total = 0
        while (bb.hasRemaining()) {
            val n = channel.read(bb, pos)
            if (n < 0) break
            if (n == 0) break
            pos += n
            total += n
        }
        total
    }

    override fun getSize(): Long = mapper.virtualSize

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int =
        mapper.read(position, buffer, offset, size)

    override fun close() {
        runCatching { channel.close() }
        runCatching { backingCloseable.close() }
    }
}

object FragmentedMp4DataSourceFactory {

    /**
     * Returns an open [FragmentedMp4MediaDataSource] ONLY when the target audio track is an
     * unindexed fragmented MP4 (`moov/mvex` + `moof` pairs with no `sidx`). Callers MUST close
     * the returned data source after `MediaExtractor.release()`.
     */
    fun openIfFragmented(
        context: Context,
        filePath: String,
        contentUri: String?,
    ): FragmentedMp4MediaDataSource? {
        val ext = filePath.substringAfterLast('.', "").lowercase()
        val maybeMp4 = ext in MP4_EXTENSIONS || !contentUri.isNullOrBlank()
        if (!maybeMp4) return null

        val opened = openSeekableChannel(context, filePath, contentUri) ?: return null
        val (channel, closer, size) = opened
        val plan = runCatching { FragmentedMp4Index.inspectChannel(channel, size) }.getOrNull()
        if (plan == null) {
            runCatching { channel.close() }
            runCatching { closer.close() }
            return null
        }
        return FragmentedMp4MediaDataSource(channel, closer, plan)
    }

    private fun openSeekableChannel(
        context: Context,
        filePath: String,
        contentUri: String?,
    ): Triple<FileChannel, Closeable, Long>? {
        val file = File(filePath)
        if (filePath.isNotBlank() && file.isFile && file.canRead()) {
            val raf = runCatching { RandomAccessFile(file, "r") }.getOrNull()
            if (raf != null) {
                val ch = raf.channel
                val sz = runCatching { raf.length() }.getOrDefault(0L)
                if (sz > 0L) return Triple(ch, raf, sz)
                runCatching { raf.close() }
            }
        }
        if (!contentUri.isNullOrBlank()) {
            val pfd: ParcelFileDescriptor = runCatching {
                context.contentResolver.openFileDescriptor(Uri.parse(contentUri), "r")
            }.getOrNull() ?: return null
            val fis = FileInputStream(pfd.fileDescriptor)
            val ch = fis.channel
            val sz = runCatching { ch.size() }.getOrDefault(0L)
            if (sz > 0L) {
                val combinedCloser = Closeable {
                    runCatching { fis.close() }
                    runCatching { pfd.close() }
                }
                return Triple(ch, combinedCloser, sz)
            }
            runCatching { fis.close() }
            runCatching { pfd.close() }
        }
        return null
    }

    private val MP4_EXTENSIONS = setOf("m4a", "mp4", "m4b", "alac", "aac")
}
