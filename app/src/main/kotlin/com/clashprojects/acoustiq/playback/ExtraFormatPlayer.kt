package com.clashprojects.acoustiq.playback

import com.clashprojects.acoustiq.formats.AiffReader
import com.clashprojects.acoustiq.formats.DsdFileReader
import com.clashprojects.acoustiq.formats.NativeDsdDecimator
import com.clashprojects.acoustiq.formats.PcmStreamInfo
import com.clashprojects.acoustiq.formats.WavExtensibleReader
import java.io.Closeable
import java.io.File

/**
 * Unified float32 frame reader for extra formats that Android's built-in extractor
 * handles poorly or rejects:
 * - `.dsf` / `.dff` (DSD64/128/256/512 -> PCM via [NativeDsdDecimator])
 * - `.aiff` / `.aif` / `.aifc` (uncompressed big/little-endian PCM and float32)
 * - `.wav` with `WAVE_FORMAT_EXTENSIBLE` (0xFFFE) or 32-bit IEEE float (0x0003)
 */
class ExtraFormatSource private constructor(
    val info: PcmStreamInfo,
    val decoderName: String,
    private val wavReader: WavExtensibleReader? = null,
    private val aiffReader: AiffReader? = null,
    private val dsdReader: DsdFileReader? = null,
    private val dsdDecimator: NativeDsdDecimator? = null,
) : Closeable {

    private var currentFrame: Long = 0L
    private var dsdLeftScratch = ByteArray(0)
    private var dsdRightScratch = ByteArray(0)

    val positionMs: Long
        get() = if (info.sampleRateHz > 0) (currentFrame * 1000L) / info.sampleRateHz else 0L

    fun seekToMs(targetMs: Long) {
        if (info.sampleRateHz <= 0) return
        val frame = ((targetMs.coerceAtLeast(0L) * info.sampleRateHz) / 1000L).coerceIn(0L, info.totalFrames)
        when {
            wavReader != null -> wavReader.seekToFrame(frame)
            aiffReader != null -> aiffReader.seekToFrame(frame)
            dsdReader != null -> {
                dsdReader.seekToFrame(frame)
                dsdDecimator?.reset()
            }
        }
        currentFrame = frame
    }

    /**
     * Reads up to [maxFrames] interleaved float32 PCM frames into [out].
     * Returns frames written, or 0 at end of file.
     */
    fun readFloatFrames(out: FloatArray, maxFrames: Int): Int {
        val frames = when {
            wavReader != null -> wavReader.readFloatFrames(out, maxFrames)
            aiffReader != null -> aiffReader.readFloatFrames(out, maxFrames)
            dsdReader != null && dsdDecimator != null -> readDsdFrames(out, maxFrames)
            else -> 0
        }
        if (frames > 0) currentFrame += frames
        return frames
    }

    private fun readDsdFrames(out: FloatArray, maxFrames: Int): Int {
        val reader = dsdReader ?: return 0
        val decimator = dsdDecimator ?: return 0
        val ratio = (info.dsdBitRateHz / info.sampleRateHz.coerceAtLeast(1)).coerceAtLeast(8)
        val bytesPerFrame = (ratio / 8).coerceAtLeast(1)
        val maxCapFrames = minOf(maxFrames, out.size / info.channels.coerceAtLeast(1))
        if (maxCapFrames <= 0) return 0

        val reqBytes = maxCapFrames * bytesPerFrame
        if (dsdLeftScratch.size < reqBytes) dsdLeftScratch = ByteArray(reqBytes)
        if (info.channels == 2 && dsdRightScratch.size < reqBytes) dsdRightScratch = ByteArray(reqBytes)

        val gotBytes = reader.readPlanarBytes(
            leftOut = dsdLeftScratch,
            rightOut = if (info.channels == 2) dsdRightScratch else null,
            requestedBytesPerChannel = reqBytes,
        )
        if (gotBytes <= 0) return 0
        return decimator.processPlanar(
            leftBytes = dsdLeftScratch,
            rightBytes = if (info.channels == 2) dsdRightScratch else null,
            inputBytesPerChannel = gotBytes,
            outFloat = out,
            maxOutFrames = maxCapFrames,
        )
    }

    override fun close() {
        runCatching { wavReader?.close() }
        runCatching { aiffReader?.close() }
        runCatching { dsdReader?.close() }
        runCatching { dsdDecimator?.close() }
    }

    companion object {
        fun openIfNeeded(filePath: String?, dacSupports176k: Boolean): ExtraFormatSource? {
            if (filePath.isNullOrBlank()) return null
            val file = File(filePath)
            if (!file.isFile) return null
            val ext = file.extension.lowercase()

            return when (ext) {
                "dsf", "dff" -> {
                    val reader = DsdFileReader.open(file, dacSupports176k) ?: return null
                    val decimator = NativeDsdDecimator()
                    val ok = decimator.configure(
                        dsdRateHz = reader.info.dsdBitRateHz,
                        targetPcmRateHz = reader.info.sampleRateHz,
                        channels = reader.info.channels,
                        lsbFirst = reader.info.lsbFirst,
                        gainDb = -6.0f,
                    )
                    if (!ok) {
                        decimator.close()
                        reader.close()
                        return null
                    }
                    ExtraFormatSource(
                        info = reader.info,
                        decoderName = "AcoustiQ DSD Decimator",
                        dsdReader = reader,
                        dsdDecimator = decimator,
                    )
                }
                "aiff", "aif", "aifc" -> {
                    val reader = AiffReader.open(file) ?: return null
                    ExtraFormatSource(
                        info = reader.info,
                        decoderName = "AcoustiQ AIFF Reader",
                        aiffReader = reader,
                    )
                }
                "wav" -> {
                    // Only intercept WAV files that use 0xFFFE extensible or 32-bit IEEE float.
                    val reader = WavExtensibleReader.open(file) ?: return null
                    val isSpecialWav = reader.info.isFloat || reader.info.formatLabel.contains("Ext")
                    if (!isSpecialWav) {
                        reader.close()
                        return null
                    }
                    ExtraFormatSource(
                        info = reader.info,
                        decoderName = "AcoustiQ WAV Float Reader",
                        wavReader = reader,
                    )
                }
                else -> null
            }
        }
    }
}
