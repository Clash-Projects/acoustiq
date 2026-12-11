package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.playback.FragmentedMp4Index
import com.clashprojects.acoustiq.playback.MediaDurationResolver
import com.clashprojects.acoustiq.playback.VirtualOverlayMapper
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class MediaDurationResolverTest {

    @Test
    fun parsesStandardMvhdDuration() {
        val mvhd = fullBox("mvhd", version = 0, flags = 0) {
            putInt(0) // creation
            putInt(0) // mod
            putInt(1000) // timescale = 1000 Hz
            putInt(214_500) // 214.5 seconds
        }
        val bytes = concat(ftyp(), box("moov", mvhd))
        assertEquals(214_500L, MediaDurationResolver.probeMp4DurationFromBytes(bytes))
    }

    @Test
    fun fallsBackToMdhdWhenMvhdDurationIsZero() {
        val mvhd = fullBox("mvhd", version = 0, flags = 0) {
            putInt(0)
            putInt(0)
            putInt(1000)
            putInt(0)
        }
        val mdhd = fullBox("mdhd", version = 0, flags = 0) {
            putInt(0)
            putInt(0)
            putInt(44_100)
            putInt(44_100 * 185)
        }
        val bytes = concat(ftyp(), box("moov", concat(mvhd, box("trak", box("mdia", mdhd)))))
        assertEquals(185_000L, MediaDurationResolver.probeMp4DurationFromBytes(bytes))
    }

    @Test
    fun parsesMehdWhenMvhdAndMdhdAreZeroMatchingCmafM4a() {
        // Exact structure of CMAF/iso8 .m4a (mvhd=0, mdhd=0, mehd=6927665 @ 44100 Hz -> 157089ms)
        val mvhd = fullBox("mvhd", version = 0, flags = 0) {
            putInt(0); putInt(0); putInt(44_100); putInt(0)
        }
        val mdhd = fullBox("mdhd", version = 0, flags = 0) {
            putInt(0); putInt(0); putInt(44_100); putInt(0)
        }
        val mehd = fullBox("mehd", version = 0, flags = 0) {
            putInt(6_927_665)
        }
        val bytes = concat(
            ftyp(),
            box("moov", concat(mvhd, box("trak", box("mdia", mdhd)), box("mvex", mehd))),
        )
        assertEquals(157_089L, MediaDurationResolver.probeMp4DurationFromBytes(bytes))
        assertEquals(
            157_089L,
            MediaDurationResolver.probeMp4DurationFromStream(ByteArrayInputStream(bytes)),
        )
    }

    @Test
    fun sumsSidxSubsegmentsForFragmentedM4a() {
        val mvhd = fullBox("mvhd", version = 0, flags = 0) {
            putInt(0); putInt(0); putInt(1000); putInt(0)
        }
        val sidx = fullBox("sidx", version = 0, flags = 0) {
            putInt(1)
            putInt(48_000)
            putInt(0)
            putInt(0)
            putShort(0)
            putShort(2)
            putInt(0); putInt(48_000 * 60); putInt(0)
            putInt(0); putInt(48_000 * 45); putInt(0)
        }
        val bytes = concat(ftyp(), box("moov", mvhd), sidx)
        assertEquals(105_000L, MediaDurationResolver.probeMp4DurationFromBytes(bytes))
    }

    @Test
    fun sumsMoofTrunSamplesWhenFragmentedWithoutMvhdOrSidx() {
        val mvhd = fullBox("mvhd", version = 0, flags = 0) {
            putInt(0); putInt(0); putInt(1000); putInt(0)
        }
        val mdhd = fullBox("mdhd", version = 0, flags = 0) {
            putInt(0); putInt(0); putInt(44_100); putInt(0)
        }
        val tfhd = fullBox("tfhd", version = 0, flags = 0x000008) {
            putInt(1)
            putInt(1024)
        }
        val trun = fullBox("trun", version = 0, flags = 0x000000) {
            putInt(4410)
        }
        val moov = box("moov", concat(mvhd, box("trak", box("mdia", mdhd))))
        val moof = box("moof", box("traf", concat(tfhd, trun)))
        val bytes = concat(ftyp(), moov, moof)
        assertEquals(102_400L, MediaDurationResolver.probeMp4DurationFromBytes(bytes))
    }

    @Test
    fun buildsVirtualSidxAndPatchesHeadersAcrossUnindexedFragmentedM4a() {
        val physical = buildUnindexedFragmentedM4a(
            fragments = 4,
            samplesPerFrag = 100,
            ticksPerSample = 1024,
            timescale = 44_100,
        )
        val plan = FragmentedMp4Index.inspectBytes(physical)
        assertNotNull(plan)
        plan!!
        // 4 * 100 * 1024 = 409_600 ticks @ 44100 Hz = 9287 ms
        assertEquals((409_600L * 1000L) / 44_100L, plan.durationMs)
        assertEquals(physical.size.toLong() + plan.insertedSidx.size, plan.virtualSize)

        val mapper = VirtualOverlayMapper(plan) { physPos, dest, dstOff, len ->
            val available = (physical.size - physPos.toInt()).coerceAtMost(len)
            physical.copyInto(dest, dstOff, physPos.toInt(), physPos.toInt() + available)
            available
        }

        // Read in awkward 37-byte chunks crossing moov patches, virtual sidx splice, and moof/mdat.
        val reconstructed = ByteArrayOutputStream()
        val chunk = ByteArray(37)
        var pos = 0L
        while (pos < mapper.virtualSize) {
            val n = mapper.read(pos, chunk, 0, chunk.size)
            if (n <= 0) break
            reconstructed.write(chunk, 0, n)
            pos += n
        }
        val virtualBytes = reconstructed.toByteArray()
        assertEquals(plan.virtualSize.toInt(), virtualBytes.size)
        // Probing the virtual stream reports exact duration and already contains sidx!
        assertEquals(plan.durationMs, MediaDurationResolver.probeMp4DurationFromBytes(virtualBytes))
        assertNull(FragmentedMp4Index.inspectBytes(virtualBytes))

        // Verify audio mdat payload after sidx matches physical tail byte-for-byte.
        val tailStartVirtual = (plan.insertOffset + plan.insertedSidx.size).toInt()
        assertArrayEquals(
            physical.copyOfRange(plan.insertOffset.toInt(), physical.size),
            virtualBytes.copyOfRange(tailStartVirtual, virtualBytes.size),
        )
    }

    private fun buildUnindexedFragmentedM4a(
        fragments: Int,
        samplesPerFrag: Int,
        ticksPerSample: Int,
        timescale: Int,
    ): ByteArray {
        val mvhd = fullBox("mvhd", version = 0, flags = 0) {
            putInt(0); putInt(0); putInt(timescale); putInt(0)
        }
        val tkhd = fullBox("tkhd", version = 0, flags = 7) {
            putInt(0); putInt(0); putInt(1); putInt(0); putInt(0)
        }
        val mdhd = fullBox("mdhd", version = 0, flags = 0) {
            putInt(0); putInt(0); putInt(timescale); putInt(0)
        }
        val hdlr = fullBox("hdlr", version = 0, flags = 0) {
            putInt(0)
            put("soun".toByteArray(Charsets.US_ASCII))
            putInt(0); putInt(0); putInt(0)
        }
        val mdia = box("mdia", concat(mdhd, hdlr))
        val trak = box("trak", concat(tkhd, mdia))
        val trex = fullBox("trex", version = 0, flags = 0) {
            putInt(1); putInt(1); putInt(0); putInt(0); putInt(0)
        }
        val moov = box("moov", concat(mvhd, trak, box("mvex", trex)))

        val parts = mutableListOf(ftyp(), moov)
        repeat(fragments) { idx ->
            val tfhd = fullBox("tfhd", version = 0, flags = 0x020008) {
                putInt(1)
                putInt(ticksPerSample)
            }
            val tfdt = fullBox("tfdt", version = 0, flags = 0) {
                putInt(idx * samplesPerFrag * ticksPerSample)
            }
            val trun = fullBox("trun", version = 0, flags = 0x000201) {
                putInt(samplesPerFrag)
                putInt(0)
                repeat(samplesPerFrag) { putInt(16) }
            }
            val moof = box("moof", box("traf", concat(tfhd, tfdt, trun)))
            val mdat = box("mdat", ByteArray(samplesPerFrag * 16) { ((idx + it) and 0x7F).toByte() })
            parts += moof
            parts += mdat
        }
        return concat(*parts.toTypedArray())
    }

    private fun ftyp(): ByteArray = box("ftyp", "M4A \u0000\u0000\u0000\u0000M4A ".toByteArray(Charsets.US_ASCII))

    private fun box(type: String, payload: ByteArray): ByteArray {
        val buf = ByteBuffer.allocate(8 + payload.size).order(ByteOrder.BIG_ENDIAN)
        buf.putInt(8 + payload.size)
        buf.put(type.toByteArray(Charsets.US_ASCII))
        buf.put(payload)
        return buf.array()
    }

    private fun fullBox(
        type: String,
        version: Int,
        flags: Int,
        writer: ByteBuffer.() -> Unit,
    ): ByteArray {
        val inner = ByteBuffer.allocate(4096).order(ByteOrder.BIG_ENDIAN)
        inner.put(version.toByte())
        inner.put(((flags shr 16) and 0xFF).toByte())
        inner.put(((flags shr 8) and 0xFF).toByte())
        inner.put((flags and 0xFF).toByte())
        inner.writer()
        val payload = inner.array().copyOf(inner.position())
        return box(type, payload)
    }

    private fun concat(vararg chunks: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        chunks.forEach { out.write(it) }
        return out.toByteArray()
    }
}
