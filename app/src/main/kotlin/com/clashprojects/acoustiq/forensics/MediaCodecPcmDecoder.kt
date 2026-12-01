package com.clashprojects.acoustiq.forensics

import android.media.AudioFormat as AndroidAudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.nio.ByteOrder
import kotlin.math.log2

data class PcmDecodeResult(
    val sampleRate: Int,
    val channelCount: Int,
    val samples: FloatArray,
    val isPaddedFake24: Boolean,
)

/**
 * Hardware/MediaCodec audio PCM extractor sampling 3 representative regions (25%, 50%, 75%)
 * and checking decoded 24/32-bit LSB entropy for zero-padded upsamples.
 */
object MediaCodecPcmDecoder {

    private const val TARGET_PER_SECTION = 131_072 // 64 x 2048 FFT windows per section
    private const val DEQUEUE_TIMEOUT_US = 8_000L
    private const val ENCODING_PCM_24BIT_PACKED = 21
    private const val ENCODING_PCM_32BIT = 22

    suspend fun decodeSamples(filePath: String, statedBitDepth: Int): PcmDecodeResult? =
        withContext(Dispatchers.IO) {
            val file = File(filePath)
            if (!file.isFile) return@withContext null

            val extractor = MediaExtractor()
            var codec: MediaCodec? = null
            try {
                FileInputStream(file).use { fis ->
                    extractor.setDataSource(fis.fd)
                }

                var audioTrackIndex = -1
                var format: MediaFormat? = null
                for (i in 0 until extractor.trackCount) {
                    val trackFormat = extractor.getTrackFormat(i)
                    val mime = trackFormat.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("audio/")) {
                        audioTrackIndex = i
                        format = trackFormat
                        break
                    }
                }
                if (audioTrackIndex == -1 || format == null) return@withContext null

                extractor.selectTrack(audioTrackIndex)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: "audio/flac"
                val sampleRate = format.getIntOrDefault(MediaFormat.KEY_SAMPLE_RATE, 44100)
                val channelCount = format.getIntOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 2).coerceAtLeast(1)
                val durationUs = format.getLongOrDefault(MediaFormat.KEY_DURATION, 0L)

                codec = MediaCodec.createDecoderByType(mime).apply {
                    configure(format, null, null, 0)
                    start()
                }

                val sampledFloats = ArrayList<Float>(TARGET_PER_SECTION * 3)
                val lsbCounts = IntArray(256)
                var lsbSamplesObserved = 0
                val sectionPercentages = if (durationUs > 0L) listOf(0.25, 0.50, 0.75) else listOf(0.0)
                val bufferInfo = MediaCodec.BufferInfo()

                for (pct in sectionPercentages) {
                    if (durationUs > 0L) {
                        runCatching {
                            val targetUs = (durationUs * pct).toLong()
                            extractor.seekTo(targetUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                            codec.flush()
                        }
                    }

                    val sectionTarget = sampledFloats.size + TARGET_PER_SECTION
                    var isSectionEos = false
                    var loopCount = 0

                    while (sampledFloats.size < sectionTarget && !isSectionEos && loopCount < 500) {
                        loopCount++
                        val inIndex = codec.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
                        if (inIndex >= 0) {
                            val inputBuffer = codec.getInputBuffer(inIndex)
                            if (inputBuffer != null) {
                                inputBuffer.clear()
                                val sampleSize = extractor.readSampleData(inputBuffer, 0)
                                if (sampleSize < 0) {
                                    codec.queueInputBuffer(
                                        inIndex,
                                        0,
                                        0,
                                        0L,
                                        MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                    )
                                    isSectionEos = true
                                } else {
                                    codec.queueInputBuffer(inIndex, 0, sampleSize, extractor.sampleTime, 0)
                                    extractor.advance()
                                }
                            }
                        }

                        var outIndex = codec.dequeueOutputBuffer(bufferInfo, DEQUEUE_TIMEOUT_US)
                        while (outIndex >= 0) {
                            val outputBuffer = codec.getOutputBuffer(outIndex)
                            val outFormat = codec.outputFormat
                            val pcmEncoding = outFormat.getIntOrDefault(
                                MediaFormat.KEY_PCM_ENCODING,
                                AndroidAudioFormat.ENCODING_PCM_16BIT,
                            )

                            if (outputBuffer != null && bufferInfo.size > 0) {
                                outputBuffer.position(bufferInfo.offset)
                                outputBuffer.limit(bufferInfo.offset + bufferInfo.size)
                                outputBuffer.order(ByteOrder.LITTLE_ENDIAN)

                                when (pcmEncoding) {
                                    AndroidAudioFormat.ENCODING_PCM_FLOAT -> {
                                        val floatBuf = outputBuffer.asFloatBuffer()
                                        while (floatBuf.hasRemaining() && sampledFloats.size < sectionTarget) {
                                            val sample = floatBuf.get()
                                            for (ch in 1 until channelCount) {
                                                if (floatBuf.hasRemaining()) floatBuf.get()
                                            }
                                            sampledFloats.add(sample.coerceIn(-1.0f, 1.0f))
                                        }
                                    }

                                    ENCODING_PCM_24BIT_PACKED -> {
                                        val bytesPerFrame = 3 * channelCount
                                        while (outputBuffer.remaining() >= bytesPerFrame && sampledFloats.size < sectionTarget) {
                                            val b0 = outputBuffer.get().toInt() and 0xFF
                                            val b1 = outputBuffer.get().toInt() and 0xFF
                                            val b2 = outputBuffer.get().toInt()
                                            if (statedBitDepth >= 24) {
                                                lsbCounts[b0]++
                                                lsbSamplesObserved++
                                            }
                                            val s24 = (b2 shl 16) or (b1 shl 8) or b0
                                            sampledFloats.add((s24.toFloat() / 8388608.0f).coerceIn(-1.0f, 1.0f))
                                            if (channelCount > 1) {
                                                outputBuffer.position(outputBuffer.position() + 3 * (channelCount - 1))
                                            }
                                        }
                                    }

                                    ENCODING_PCM_32BIT -> {
                                        val intBuf = outputBuffer.asIntBuffer()
                                        while (intBuf.hasRemaining() && sampledFloats.size < sectionTarget) {
                                            val s = intBuf.get()
                                            if (statedBitDepth >= 24) {
                                                val low24Byte = (s ushr 8) and 0xFF
                                                lsbCounts[low24Byte]++
                                                lsbSamplesObserved++
                                            }
                                            for (ch in 1 until channelCount) {
                                                if (intBuf.hasRemaining()) intBuf.get()
                                            }
                                            sampledFloats.add((s.toFloat() / 2147483648.0f).coerceIn(-1.0f, 1.0f))
                                        }
                                    }

                                    else -> {
                                        val shortBuf = outputBuffer.asShortBuffer()
                                        while (shortBuf.hasRemaining() && sampledFloats.size < sectionTarget) {
                                            val s = shortBuf.get()
                                            for (ch in 1 until channelCount) {
                                                if (shortBuf.hasRemaining()) shortBuf.get()
                                            }
                                            sampledFloats.add(s.toFloat() / 32768.0f)
                                        }
                                    }
                                }
                            }

                            codec.releaseOutputBuffer(outIndex, false)
                            if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                isSectionEos = true
                                break
                            }
                            outIndex = codec.dequeueOutputBuffer(bufferInfo, 0L)
                        }
                    }
                }

                if (sampledFloats.size < StftEngine.FFT_SIZE) return@withContext null

                val isPaddedFake24 = isLowByteEntropyPadded(
                    statedBitDepth = statedBitDepth,
                    lsbCounts = lsbCounts,
                    totalObserved = lsbSamplesObserved,
                )

                PcmDecodeResult(
                    sampleRate = sampleRate,
                    channelCount = channelCount,
                    samples = sampledFloats.toFloatArray(),
                    isPaddedFake24 = isPaddedFake24,
                )
            } catch (_: Throwable) {
                null
            } finally {
                runCatching { codec?.stop() }
                runCatching { codec?.release() }
                runCatching { extractor.release() }
            }
        }

    internal fun isLowByteEntropyPadded(
        statedBitDepth: Int,
        lsbCounts: IntArray,
        totalObserved: Int,
    ): Boolean {
        if (statedBitDepth < 24 || totalObserved <= 200) return false
        var entropy = 0.0
        for (count in lsbCounts) {
            if (count > 0) {
                val p = count.toDouble() / totalObserved.toDouble()
                entropy -= p * log2(p)
            }
        }
        val zeroRatio = lsbCounts[0].toDouble() / totalObserved.toDouble()
        return zeroRatio > 0.95 || entropy < 1.0
    }
}

private fun MediaFormat.getIntOrDefault(key: String, default: Int): Int =
    if (containsKey(key)) getInteger(key) else default

private fun MediaFormat.getLongOrDefault(key: String, default: Long): Long =
    if (containsKey(key)) getLong(key) else default
