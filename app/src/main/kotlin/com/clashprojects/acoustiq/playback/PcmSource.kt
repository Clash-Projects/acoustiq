package com.clashprojects.acoustiq.playback

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.Log
import com.clashprojects.acoustiq.NativeAudioEngine
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/**
 * One block of decoded interleaved PCM. Either [raw] or [floats] is set, and [raw] is only valid
 * until the next [PcmSource.read].
 */
internal class PcmChunk(
    val raw: ByteBuffer?,
    val encoding: Int,
    val byteSize: Int,
    val floats: FloatArray?,
) {
    fun toFloats(): FloatArray =
        floats ?: decodePcmToFloats(raw!!.duplicate().order(ByteOrder.LITTLE_ENDIAN), encoding, byteSize)

    companion object {
        /** The decoder has nothing ready yet; ask again. */
        val PENDING = PcmChunk(null, AudioFormat.ENCODING_PCM_FLOAT, 0, FloatArray(0))
    }
}

/** A decoded track, whichever decoder is behind it. The format can change after the first reads. */
internal interface PcmSource : AutoCloseable {
    val sampleRateHz: Int
    val channels: Int
    val bitDepth: Int
    val durationMs: Long
    val decoderName: String
    val encodingLabel: String

    /** Bits that survive decoding, which can be fewer than the file holds. */
    val decodedBitDepth: Int

    /** Returns the position the decoder really landed on. */
    fun seekTo(positionMs: Long): Long

    /** Next block, [PcmChunk.PENDING] when nothing is ready, or null at the end of the track. */
    fun read(): PcmChunk?
}

internal fun openPcmSource(
    context: Context,
    track: NativeAudioEngine.TrackSource,
    dacSupports176k: Boolean,
): PcmSource =
    ExtraFormatSource.openIfNeeded(track.filePath, dacSupports176k)?.let(::ExtraPcmSource)
        ?: CodecPcmSource.open(context, track)

internal fun bytesPerSample(encoding: Int): Int = when (encoding) {
    AudioFormat.ENCODING_PCM_FLOAT, AudioFormat.ENCODING_PCM_32BIT -> 4
    AudioFormat.ENCODING_PCM_24BIT_PACKED -> 3
    else -> 2
}

internal fun decodePcmToFloats(buf: ByteBuffer, encoding: Int, byteSize: Int): FloatArray =
    when (encoding) {
        AudioFormat.ENCODING_PCM_FLOAT -> FloatArray(byteSize / 4) {
            val f = buf.float
            if (!f.isFinite() || abs(f) > 8.0f) 0f else f
        }
        AudioFormat.ENCODING_PCM_32BIT -> FloatArray(byteSize / 4) { buf.int / 2147483648.0f }
        AudioFormat.ENCODING_PCM_24BIT_PACKED -> FloatArray(byteSize / 3) {
            val b0 = buf.get().toInt() and 0xFF
            val b1 = buf.get().toInt() and 0xFF
            val b2 = buf.get().toInt()
            ((b2 shl 16) or (b1 shl 8) or b0) / 8388608.0f
        }
        else -> FloatArray(byteSize / 2) { buf.short / 32768.0f }
    }

/** DSD, AIFF, and the WAV variants the platform extractor cannot read. */
private class ExtraPcmSource(private val source: ExtraFormatSource) : PcmSource {
    private val info = source.info
    private val block = FloatArray(BLOCK_FRAMES * info.channels)

    override val sampleRateHz get() = info.sampleRateHz
    override val channels get() = info.channels
    override val bitDepth get() = info.bitDepth
    override val durationMs get() = info.durationMs
    override val decoderName get() = source.decoderName
    override val encodingLabel = if (info.isFloat) "32-bit Float PCM" else "${info.bitDepth}-bit PCM"
    override val decodedBitDepth get() = info.bitDepth

    override fun seekTo(positionMs: Long): Long {
        source.seekToMs(positionMs)
        return source.positionMs
    }

    override fun read(): PcmChunk? {
        val frames = source.readFloatFrames(block, BLOCK_FRAMES)
        if (frames <= 0) return null
        // Copied because the output queue keeps the samples after the next read.
        val samples = block.copyOf(frames * info.channels)
        return PcmChunk(null, AudioFormat.ENCODING_PCM_FLOAT, samples.size * 4, samples)
    }

    override fun close() = source.close()

    private companion object {
        const val BLOCK_FRAMES = 1024
    }
}

/** Everything the platform decoders handle. */
private class CodecPcmSource(
    private val extractor: MediaExtractor,
    private val virtualSource: FragmentedMp4MediaDataSource?,
    private val codec: MediaCodec,
    override val decoderName: String,
    override val bitDepth: Int,
    override val durationMs: Long,
    override var sampleRateHz: Int,
    override var channels: Int,
    private var encoding: Int,
) : PcmSource {
    private val info = MediaCodec.BufferInfo()
    private var heldBuffer = -1
    private var inputEnded = false
    private var outputEnded = false

    override val encodingLabel
        get() = when (encoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> "32-bit Float PCM"
            AudioFormat.ENCODING_PCM_32BIT -> "32-bit Int PCM"
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> "24-bit Packed PCM"
            else -> "16-bit Int PCM"
        }

    override val decodedBitDepth
        get() = when (encoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> bitDepth.coerceIn(24, 32)
            AudioFormat.ENCODING_PCM_32BIT -> 32
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> 24
            else -> 16
        }

    override fun seekTo(positionMs: Long): Long {
        heldBuffer = -1
        codec.flush()
        extractor.seekTo(positionMs * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
        inputEnded = false
        outputEnded = false
        // Some FLAC extractors report 0 after a seek, so only believe a time close to the request.
        val landedMs = extractor.sampleTime / 1000L
        return if (abs(landedMs - positionMs) <= SEEK_TOLERANCE_MS) landedMs else positionMs
    }

    override fun read(): PcmChunk? {
        if (heldBuffer >= 0) {
            codec.releaseOutputBuffer(heldBuffer, false)
            heldBuffer = -1
        }
        if (outputEnded) return null
        feedInput()

        val index = codec.dequeueOutputBuffer(info, CODEC_TIMEOUT_US)
        if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
            // HE-AAC and similar report the real rate and channel count only here.
            val format = codec.outputFormat
            encoding = format.intOr(MediaFormat.KEY_PCM_ENCODING, encoding)
            sampleRateHz = format.intOr(MediaFormat.KEY_SAMPLE_RATE, sampleRateHz)
            channels = format.intOr(MediaFormat.KEY_CHANNEL_COUNT, channels)
        }
        if (index < 0) return PcmChunk.PENDING

        heldBuffer = index
        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputEnded = true
        val buffer = codec.getOutputBuffer(index)
        if (buffer == null || info.size <= 0) return if (outputEnded) null else PcmChunk.PENDING
        buffer.limit(info.offset + info.size)
        buffer.position(info.offset)
        buffer.order(ByteOrder.LITTLE_ENDIAN)
        return PcmChunk(buffer, encoding, info.size, null)
    }

    private fun feedInput() {
        if (inputEnded) return
        val index = codec.dequeueInputBuffer(CODEC_TIMEOUT_US)
        if (index < 0) return
        val buffer = codec.getInputBuffer(index) ?: return
        val size = extractor.readSampleData(buffer, 0)
        if (size < 0) {
            codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            inputEnded = true
        } else {
            codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
            extractor.advance()
        }
    }

    override fun close() {
        runCatching { codec.stop() }
        runCatching { codec.release() }
        runCatching { extractor.release() }
        runCatching { virtualSource?.close() }
    }

    companion object {
        private const val TAG = "CodecPcmSource"
        private const val CODEC_TIMEOUT_US = 10_000L
        private const val SEEK_TOLERANCE_MS = 5_000L

        fun open(context: Context, track: NativeAudioEngine.TrackSource): CodecPcmSource {
            var virtual = FragmentedMp4DataSourceFactory.openIfFragmented(
                context = context,
                filePath = track.filePath,
                contentUri = track.uri,
            )
            var extractor = MediaExtractor()
            var codec: MediaCodec? = null
            try {
                val overlay = virtual
                if (overlay == null) {
                    extractor.setTrackSource(context, track)
                } else {
                    try {
                        extractor.setDataSource(overlay)
                    } catch (e: Exception) {
                        Log.w(TAG, "Virtual index rejected, using the plain file: ${e.message}")
                        extractor.release()
                        overlay.close()
                        virtual = null
                        extractor = MediaExtractor()
                        extractor.setTrackSource(context, track)
                    }
                }

                val index = (0 until extractor.trackCount).firstOrNull {
                    extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")
                } ?: error("No audio track in this file")
                val format = extractor.getTrackFormat(index)
                extractor.selectTrack(index)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()

                val (decoder, name) = createPreferredDecoder(mime)
                codec = decoder
                decoder.configure(format, null, null, 0)
                val outputFormat = runCatching { decoder.outputFormat }.getOrNull()
                val sourceEncoding = if (mime == MediaFormat.MIMETYPE_AUDIO_RAW) {
                    format.intOr(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                } else {
                    AudioFormat.ENCODING_PCM_16BIT
                }
                decoder.start()

                val durationUs =
                    if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
                return CodecPcmSource(
                    extractor = extractor,
                    virtualSource = virtual,
                    codec = decoder,
                    decoderName = name,
                    bitDepth = sourceBitDepth(format),
                    durationMs = virtual?.durationMs?.takeIf { it > 0L }
                        ?: (durationUs / 1000L).takeIf { it > 0L }
                        ?: MediaDurationResolver.resolveDurationMs(context, track.filePath, track.uri),
                    sampleRateHz = format.intOr(MediaFormat.KEY_SAMPLE_RATE, 44_100),
                    channels = format.intOr(MediaFormat.KEY_CHANNEL_COUNT, 2),
                    encoding = outputFormat?.intOr(MediaFormat.KEY_PCM_ENCODING, sourceEncoding) ?: sourceEncoding,
                )
            } catch (e: Exception) {
                runCatching { codec?.release() }
                runCatching { extractor.release() }
                runCatching { virtual?.close() }
                throw e
            }
        }

        private fun MediaExtractor.setTrackSource(context: Context, track: NativeAudioEngine.TrackSource) {
            if (!track.uri.isNullOrBlank() && track.uri.startsWith("content://")) {
                setDataSource(context, Uri.parse(track.uri), null)
            } else {
                setDataSource(track.filePath)
            }
        }

        private fun MediaFormat.intOr(key: String, fallback: Int): Int =
            if (containsKey(key)) getInteger(key) else fallback

        private fun sourceBitDepth(format: MediaFormat): Int {
            if (format.containsKey("bits-per-sample")) {
                return format.getInteger("bits-per-sample").coerceIn(8, 32)
            }
            return when (format.intOr(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)) {
                AudioFormat.ENCODING_PCM_24BIT_PACKED -> 24
                AudioFormat.ENCODING_PCM_32BIT, AudioFormat.ENCODING_PCM_FLOAT -> 32
                else -> 16
            }
        }

        /**
         * Prefers the reference software decoders over vendor ones, which shift the pitch of or add
         * noise to 24-bit FLAC on some phones.
         */
        private fun createPreferredDecoder(mime: String): Pair<MediaCodec, String> {
            val candidates = runCatching {
                MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
                    .filter { info -> !info.isEncoder && info.supportedTypes.any { it.equals(mime, ignoreCase = true) } }
                    .map { it.name }
            }.getOrDefault(emptyList())
            for (name in NativeAudioEngine.sortDecodersByReliability(candidates)) {
                val created = runCatching { MediaCodec.createByCodecName(name) }.getOrNull() ?: continue
                Log.i(TAG, "Selected decoder for $mime: $name")
                return created to name
            }
            return MediaCodec.createDecoderByType(mime) to "MediaCodec ($mime)"
        }
    }
}
