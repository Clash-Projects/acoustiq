package com.clashprojects.acoustiq.forensics

import android.content.Context
import android.media.AudioFormat as AndroidAudioFormat
import android.media.MediaCodec
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.SystemClock
import com.clashprojects.acoustiq.NativeAudioEngine
import com.clashprojects.acoustiq.library.AudioFormat
import com.clashprojects.acoustiq.library.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.nio.ByteOrder
import java.security.MessageDigest
import kotlin.math.roundToInt

data class IntegrityCheckResult(
    val isReadable: Boolean,
    val decodedFrames: Long,
    val decodeErrors: Int,
    val storedAudioMd5: String?,
    val fileSha256: String?,
    val summary: String,
    val computedAudioMd5: String? = null,
    val md5Verified: Boolean? = null,
)

/**
 * Streams an entire local audio track through Android [MediaExtractor] + [MediaCodec]
 * into [WholeTrackAnalyzer], reporting live spectrogram previews while decoding.
 */
object WholeTrackDecoder {

    private const val DEQUEUE_TIMEOUT_US = 8_000L
    private const val PREVIEW_INTERVAL_MS = 180L
    private const val ENCODING_PCM_24BIT_PACKED = 21
    private const val ENCODING_PCM_32BIT = 22

    suspend fun analyzeTrack(
        context: Context,
        track: AudioTrack,
        onProgress: (decodedMs: Long, totalMs: Long, preview: ByteArray?) -> Unit,
    ): WholeTrackReport? = withContext(Dispatchers.IO) {
        val startedMs = SystemClock.elapsedRealtime()
        val fileMeta = if (track.filePath.isNotBlank() && File(track.filePath).isFile && track.format == AudioFormat.FLAC) {
            FlacParser.parseMetadataSync(File(track.filePath), readCoverBytes = false)
        } else {
            null
        }

        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            if (!setExtractorSource(context, extractor, track.filePath, track.uri)) {
                return@withContext null
            }

            val (trackIdx, format) = findAudioTrack(extractor) ?: return@withContext null
            extractor.selectTrack(trackIdx)

            val mime = format.getString(MediaFormat.KEY_MIME) ?: "audio/flac"
            val sampleRate = format.getIntOrDefault(MediaFormat.KEY_SAMPLE_RATE, track.sampleRate.coerceAtLeast(44_100))
            val channelCount = format.getIntOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 2).coerceIn(1, 8)
            val durationUs = format.getLongOrDefault(MediaFormat.KEY_DURATION, track.durationMs * 1_000L)
            val expectedDurationMs = (durationUs / 1_000L).coerceAtLeast(track.durationMs).coerceAtLeast(1_000L)
            val statedBits = (fileMeta?.bitDepth ?: track.bitDepth).let { if (it > 0) it else 16 }

            codec = createReliableDecoder(mime, format)
            val analyzer = WholeTrackAnalyzer(
                sampleRate = sampleRate,
                channels = channelCount,
                expectedDurationMs = expectedDurationMs,
                isLossless = track.format.isLossless,
                statedBitDepth = statedBits,
            )

            var floatWork = FloatArray(16_384)
            val lsbCounts = IntArray(256)
            var lsbSamplesObserved = 0
            val bufferInfo = MediaCodec.BufferInfo()
            var sawInputEos = false
            var sawOutputEos = false
            var lastPreviewMs = 0L

            while (!sawOutputEos && currentCoroutineContext().isActive) {
                if (!sawInputEos) {
                    val inIndex = codec.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
                    if (inIndex >= 0) {
                        val inputBuf = codec.getInputBuffer(inIndex)
                        if (inputBuf != null) {
                            inputBuf.clear()
                            val sampleSize = extractor.readSampleData(inputBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sawInputEos = true
                            } else {
                                codec.queueInputBuffer(inIndex, 0, sampleSize, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                var outIndex = codec.dequeueOutputBuffer(bufferInfo, DEQUEUE_TIMEOUT_US)
                while (outIndex >= 0 && currentCoroutineContext().isActive) {
                    val outBuf = codec.getOutputBuffer(outIndex)
                    val outFormat = codec.outputFormat
                    val pcmEncoding = outFormat.getIntOrDefault(
                        MediaFormat.KEY_PCM_ENCODING,
                        AndroidAudioFormat.ENCODING_PCM_16BIT,
                    )

                    if (outBuf != null && bufferInfo.size > 0) {
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        outBuf.order(ByteOrder.LITTLE_ENDIAN)

                        val frames = extractInterleavedFloats(
                            buf = outBuf,
                            pcmEncoding = pcmEncoding,
                            channels = channelCount,
                            statedBitDepth = statedBits,
                            lsbCounts = lsbCounts,
                            onLsbObserved = { count -> lsbSamplesObserved += count },
                            scratch = floatWork,
                        ) { grown -> floatWork = grown }

                        if (frames > 0) {
                            analyzer.add(floatWork, frames)
                        }
                    }

                    codec.releaseOutputBuffer(outIndex, false)
                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        sawOutputEos = true
                        break
                    }

                    val nowMs = SystemClock.elapsedRealtime()
                    if (nowMs - lastPreviewMs >= PREVIEW_INTERVAL_MS) {
                        lastPreviewMs = nowMs
                        onProgress(analyzer.decodedMs, expectedDurationMs, analyzer.spectrogramPreview())
                    }

                    outIndex = codec.dequeueOutputBuffer(bufferInfo, 0L)
                }
            }

            if (!currentCoroutineContext().isActive) return@withContext null

            val elapsedMs = (SystemClock.elapsedRealtime() - startedMs).coerceAtLeast(1L)
            val sizeBytes = track.fileSizeBytes.takeIf { it > 0L }
                ?: track.filePath.takeIf { it.isNotBlank() }?.let { File(it).length() }
                ?: 0L
            val bitrate = if (track.bitrateKbps > 0) {
                track.bitrateKbps
            } else if (analyzer.decodedMs > 0 && sizeBytes > 0) {
                ((sizeBytes * 8.0) / (analyzer.decodedMs / 1000.0) / 1000.0).roundToInt()
            } else {
                0
            }

            val isPaddedFake24 = MediaCodecPcmDecoder.isLowByteEntropyPadded(
                statedBitDepth = statedBits,
                lsbCounts = lsbCounts,
                totalObserved = lsbSamplesObserved,
            )

            analyzer.finish(
                title = track.title.ifBlank { fileMeta?.title.orEmpty() }.ifBlank { "Unknown Track" },
                artist = track.artist.ifBlank { fileMeta?.artist.orEmpty() }.ifBlank { "Unknown Artist" },
                album = track.album.ifBlank { fileMeta?.album.orEmpty() }.ifBlank { "Unknown Album" },
                filePath = track.filePath,
                uri = track.uri,
                formatLabel = track.format.label,
                bitrateKbps = bitrate,
                fileSizeBytes = sizeBytes,
                audioMd5 = fileMeta?.audioMd5 ?: track.audioMd5,
                hasCover = track.hasCover || (fileMeta?.hasCover == true),
                hasLyrics = track.hasLrcSidecar || (fileMeta?.hasLyrics == true),
                scanDurationMs = elapsedMs,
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

    /**
     * Fast 5-slice audit sampler (15%, 32%, 50%, 68%, 85%, ~2s per slice) feeding the exact same
     * [WholeTrackAnalyzer] Blackman-Harris STFT and 24-bit integer LSB check as full-track inspect.
     */
    suspend fun analyzeTrackQuick(
        context: Context,
        track: AudioTrack,
    ): WholeTrackReport? = withContext(Dispatchers.IO) {
        val startedMs = SystemClock.elapsedRealtime()
        val fileMeta = if (track.filePath.isNotBlank() && File(track.filePath).isFile && track.format == AudioFormat.FLAC) {
            FlacParser.parseMetadataSync(File(track.filePath), readCoverBytes = false)
        } else {
            null
        }

        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            if (!setExtractorSource(context, extractor, track.filePath, track.uri)) {
                return@withContext null
            }
            val (trackIdx, format) = findAudioTrack(extractor) ?: return@withContext null
            extractor.selectTrack(trackIdx)

            val mime = format.getString(MediaFormat.KEY_MIME) ?: "audio/flac"
            val sampleRate = format.getIntOrDefault(MediaFormat.KEY_SAMPLE_RATE, track.sampleRate.coerceAtLeast(44_100))
            val channelCount = format.getIntOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 2).coerceIn(1, 8)
            val durationUs = format.getLongOrDefault(MediaFormat.KEY_DURATION, track.durationMs * 1_000L)
            val statedBits = (fileMeta?.bitDepth ?: track.bitDepth).let { if (it > 0) it else 16 }

            codec = createReliableDecoder(mime, format)
            val framesPerSlice = sampleRate * 2L
            val slices = if (durationUs >= 12_000_000L) {
                listOf(0.15, 0.32, 0.50, 0.68, 0.85)
            } else {
                listOf(0.0)
            }
            val expectedQuickMs = (slices.size * 2_000L).coerceAtLeast(2_000L)

            val analyzer = WholeTrackAnalyzer(
                sampleRate = sampleRate,
                channels = channelCount,
                expectedDurationMs = expectedQuickMs,
                isLossless = track.format.isLossless,
                statedBitDepth = statedBits,
            )

            var floatWork = FloatArray(16_384)
            val lsbCounts = IntArray(256)
            var lsbSamplesObserved = 0
            val bufferInfo = MediaCodec.BufferInfo()

            for (pct in slices) {
                if (!currentCoroutineContext().isActive) return@withContext null
                if (pct > 0.0 && durationUs > 0L) {
                    runCatching {
                        extractor.seekTo((durationUs * pct).toLong(), MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                        codec.flush()
                    }
                }
                var framesRead = 0L
                var sawInputEos = false
                var sawOutputEos = false
                var iterations = 0

                while (framesRead < framesPerSlice && !sawOutputEos && iterations < 400 && currentCoroutineContext().isActive) {
                    iterations++
                    if (!sawInputEos) {
                        val inIndex = codec.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
                        if (inIndex >= 0) {
                            val inputBuf = codec.getInputBuffer(inIndex)
                            if (inputBuf != null) {
                                inputBuf.clear()
                                val sampleSize = extractor.readSampleData(inputBuf, 0)
                                if (sampleSize < 0) {
                                    codec.queueInputBuffer(inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    sawInputEos = true
                                } else {
                                    codec.queueInputBuffer(inIndex, 0, sampleSize, extractor.sampleTime, 0)
                                    extractor.advance()
                                }
                            }
                        }
                    }

                    var outIndex = codec.dequeueOutputBuffer(bufferInfo, DEQUEUE_TIMEOUT_US)
                    while (outIndex >= 0) {
                        val outputBuf = codec.getOutputBuffer(outIndex)
                        val outFormat = codec.outputFormat
                        val pcmEncoding = outFormat.getIntOrDefault(
                            MediaFormat.KEY_PCM_ENCODING,
                            AndroidAudioFormat.ENCODING_PCM_16BIT,
                        )
                        if (outputBuf != null && bufferInfo.size > 0) {
                            outputBuf.position(bufferInfo.offset)
                            outputBuf.limit(bufferInfo.offset + bufferInfo.size)
                            outputBuf.order(ByteOrder.LITTLE_ENDIAN)
                            val frames = extractInterleavedFloats(
                                buf = outputBuf,
                                pcmEncoding = pcmEncoding,
                                channels = channelCount,
                                statedBitDepth = statedBits,
                                lsbCounts = lsbCounts,
                                onLsbObserved = { lsbSamplesObserved += it },
                                scratch = floatWork,
                                onGrow = { floatWork = it },
                            )
                            if (frames > 0) {
                                analyzer.add(floatWork, frames)
                                framesRead += frames
                            }
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            sawOutputEos = true
                            break
                        }
                        if (framesRead >= framesPerSlice) break
                        outIndex = codec.dequeueOutputBuffer(bufferInfo, 0L)
                    }
                }
            }

            if (!currentCoroutineContext().isActive) return@withContext null

            val elapsedMs = (SystemClock.elapsedRealtime() - startedMs).coerceAtLeast(1L)
            val sizeBytes = track.fileSizeBytes.takeIf { it > 0L }
                ?: track.filePath.takeIf { it.isNotBlank() }?.let { File(it).length() }
                ?: 0L
            val bitrate = track.bitrateKbps
            val isPaddedFake24 = MediaCodecPcmDecoder.isLowByteEntropyPadded(
                statedBitDepth = statedBits,
                lsbCounts = lsbCounts,
                totalObserved = lsbSamplesObserved,
            )

            analyzer.finish(
                title = track.title.ifBlank { fileMeta?.title.orEmpty() }.ifBlank { "Unknown Track" },
                artist = track.artist.ifBlank { fileMeta?.artist.orEmpty() }.ifBlank { "Unknown Artist" },
                album = track.album.ifBlank { fileMeta?.album.orEmpty() }.ifBlank { "Unknown Album" },
                filePath = track.filePath,
                uri = track.uri,
                formatLabel = track.format.label,
                bitrateKbps = bitrate,
                fileSizeBytes = sizeBytes,
                audioMd5 = fileMeta?.audioMd5 ?: track.audioMd5,
                hasCover = track.hasCover || (fileMeta?.hasCover == true),
                hasLyrics = track.hasLrcSidecar || (fileMeta?.hasLyrics == true),
                scanDurationMs = elapsedMs,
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

    suspend fun verifyIntegrity(
        context: Context,
        track: AudioTrack,
        storedMd5: String?,
    ): IntegrityCheckResult = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var decodedFrames = 0L
        var decodeErrors = 0
        val normalizedStoredMd5 = normalizeFlacMd5(storedMd5)
        val shouldHashPcm = track.format == AudioFormat.FLAC && normalizedStoredMd5 != null
        val pcmMd5 = if (shouldHashPcm) MessageDigest.getInstance("MD5") else null
        var md5Scratch = ByteArray(0)
        var targetBitDepth = track.bitDepth.takeIf { it in setOf(8, 16, 24, 32) } ?: 16

        try {
            if (!setExtractorSource(context, extractor, track.filePath, track.uri)) {
                return@withContext IntegrityCheckResult(
                    isReadable = false,
                    decodedFrames = 0L,
                    decodeErrors = 1,
                    storedAudioMd5 = normalizedStoredMd5,
                    fileSha256 = null,
                    summary = "Could not open audio file for verification.",
                )
            }

            val (trackIdx, format) = findAudioTrack(extractor) ?: return@withContext IntegrityCheckResult(
                isReadable = false,
                decodedFrames = 0L,
                decodeErrors = 1,
                storedAudioMd5 = normalizedStoredMd5,
                fileSha256 = null,
                summary = "No playable audio stream found inside this file.",
            )
            if (format.containsKey("bits-per-sample")) {
                val bps = format.getInteger("bits-per-sample")
                if (bps in setOf(8, 16, 24, 32)) targetBitDepth = bps
            }
            extractor.selectTrack(trackIdx)

            val mime = format.getString(MediaFormat.KEY_MIME) ?: "audio/flac"
            val channels = format.getIntOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 2).coerceIn(1, 8)
            codec = createReliableDecoder(mime, format)
            val bufferInfo = MediaCodec.BufferInfo()
            var sawInputEos = false
            var sawOutputEos = false

            while (!sawOutputEos && currentCoroutineContext().isActive) {
                if (!sawInputEos) {
                    val inIndex = codec.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
                    if (inIndex >= 0) {
                        val buf = codec.getInputBuffer(inIndex)
                        if (buf != null) {
                            buf.clear()
                            val size = extractor.readSampleData(buf, 0)
                            if (size < 0) {
                                codec.queueInputBuffer(inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sawInputEos = true
                            } else {
                                codec.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                var outIndex = codec.dequeueOutputBuffer(bufferInfo, DEQUEUE_TIMEOUT_US)
                while (outIndex >= 0) {
                    val outFormat = codec.outputFormat
                    val enc = outFormat.getIntOrDefault(MediaFormat.KEY_PCM_ENCODING, AndroidAudioFormat.ENCODING_PCM_16BIT)
                    val bytesPerSample = when (enc) {
                        AndroidAudioFormat.ENCODING_PCM_FLOAT, ENCODING_PCM_32BIT -> 4
                        ENCODING_PCM_24BIT_PACKED -> 3
                        else -> 2
                    }
                    if (bufferInfo.size > 0) {
                        decodedFrames += bufferInfo.size / (bytesPerSample * channels)
                        if (pcmMd5 != null) {
                            val outBuf = codec.getOutputBuffer(outIndex)
                            if (outBuf != null) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                outBuf.order(ByteOrder.LITTLE_ENDIAN)
                                val needed = bufferInfo.size
                                if (md5Scratch.size < needed) md5Scratch = ByteArray(needed)
                                outBuf.get(md5Scratch, 0, needed)
                                val packed = packPcmForFlacMd5(
                                    rawBytes = md5Scratch,
                                    byteCount = needed,
                                    decoderEncoding = enc,
                                    targetBitDepth = targetBitDepth,
                                )
                                if (packed.isNotEmpty()) {
                                    pcmMd5.update(packed)
                                }
                            }
                        }
                    }
                    codec.releaseOutputBuffer(outIndex, false)
                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        sawOutputEos = true
                        break
                    }
                    outIndex = codec.dequeueOutputBuffer(bufferInfo, 0L)
                }
            }
        } catch (_: Throwable) {
            decodeErrors++
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }

        val sha256 = computeFileSha256(context, track.filePath, track.uri)
        val decodedOk = decodedFrames > 0L && decodeErrors == 0
        val computedMd5 = if (decodedOk && pcmMd5 != null) {
            pcmMd5.digest().joinToString("") { "%02x".format(it) }
        } else {
            null
        }
        val md5Verified = if (computedMd5 != null && normalizedStoredMd5 != null) {
            computedMd5.equals(normalizedStoredMd5, ignoreCase = true)
        } else {
            null
        }
        val isReadable = decodedOk && (md5Verified != false)
        val summary = when {
            !decodedOk -> "Decode check failed ($decodeErrors error). The file may be cut off or damaged."
            md5Verified == true -> "Decoded PCM MD5 matches the stored FLAC STREAMINFO checksum."
            md5Verified == false -> "Decoded PCM MD5 mismatch. Audio data differs from the stored FLAC checksum."
            track.format == AudioFormat.FLAC ->
                "No FLAC checksum stored. Every frame decoded cleanly with zero errors."
            else ->
                "Every frame decoded cleanly with zero corruption."
        }

        IntegrityCheckResult(
            isReadable = isReadable,
            decodedFrames = decodedFrames,
            decodeErrors = decodeErrors,
            storedAudioMd5 = normalizedStoredMd5,
            fileSha256 = sha256,
            summary = summary,
            computedAudioMd5 = computedMd5,
            md5Verified = md5Verified,
        )
    }

    internal fun normalizeFlacMd5(raw: String?): String? {
        val hex = raw?.trim()?.lowercase()?.takeIf { it.length == 32 && it.all { ch -> ch in '0'..'9' || ch in 'a'..'f' } }
            ?: return null
        return if (hex.all { it == '0' }) null else hex
    }

    /**
     * Converts decoded little-endian PCM bytes into FLAC's canonical signed little-endian
     * byte order at [targetBitDepth] so MD5 matches STREAMINFO across decoder output formats.
     */
    internal fun packPcmForFlacMd5(
        rawBytes: ByteArray,
        byteCount: Int,
        decoderEncoding: Int,
        targetBitDepth: Int,
    ): ByteArray {
        val inBytesPerSample = when (decoderEncoding) {
            AndroidAudioFormat.ENCODING_PCM_FLOAT, ENCODING_PCM_32BIT -> 4
            ENCODING_PCM_24BIT_PACKED -> 3
            else -> 2
        }
        val outBytesPerSample = when (targetBitDepth) {
            8 -> 1
            24 -> 3
            32 -> 4
            else -> 2
        }
        val sampleCount = byteCount / inBytesPerSample
        if (sampleCount <= 0) return ByteArray(0)
        if (inBytesPerSample == outBytesPerSample && decoderEncoding != AndroidAudioFormat.ENCODING_PCM_FLOAT) {
            return rawBytes.copyOf(sampleCount * inBytesPerSample)
        }

        val out = ByteArray(sampleCount * outBytesPerSample)
        var inPos = 0
        var outPos = 0
        val scale = (1L shl (targetBitDepth - 1)).toDouble()
        val minVal = -(1L shl (targetBitDepth - 1))
        val maxVal = (1L shl (targetBitDepth - 1)) - 1L

        for (i in 0 until sampleCount) {
            val sample: Long = when (decoderEncoding) {
                AndroidAudioFormat.ENCODING_PCM_FLOAT -> {
                    val bits = (rawBytes[inPos].toInt() and 0xFF) or
                        ((rawBytes[inPos + 1].toInt() and 0xFF) shl 8) or
                        ((rawBytes[inPos + 2].toInt() and 0xFF) shl 16) or
                        ((rawBytes[inPos + 3].toInt() and 0xFF) shl 24)
                    val f = java.lang.Float.intBitsToFloat(bits).toDouble()
                    Math.round(f * scale).coerceIn(minVal, maxVal)
                }
                ENCODING_PCM_32BIT -> {
                    val v = (rawBytes[inPos].toInt() and 0xFF) or
                        ((rawBytes[inPos + 1].toInt() and 0xFF) shl 8) or
                        ((rawBytes[inPos + 2].toInt() and 0xFF) shl 16) or
                        (rawBytes[inPos + 3].toInt() shl 24)
                    (v shr (32 - targetBitDepth)).toLong()
                }
                ENCODING_PCM_24BIT_PACKED -> {
                    val v = (rawBytes[inPos].toInt() and 0xFF) or
                        ((rawBytes[inPos + 1].toInt() and 0xFF) shl 8) or
                        (rawBytes[inPos + 2].toInt() shl 16)
                    if (targetBitDepth >= 24) v.toLong() shl (targetBitDepth - 24) else (v shr (24 - targetBitDepth)).toLong()
                }
                else -> {
                    val v = ((rawBytes[inPos].toInt() and 0xFF) or (rawBytes[inPos + 1].toInt() shl 8)).toShort().toInt()
                    if (targetBitDepth >= 16) v.toLong() shl (targetBitDepth - 16) else (v shr (16 - targetBitDepth)).toLong()
                }
            }
            inPos += inBytesPerSample
            for (b in 0 until outBytesPerSample) {
                out[outPos++] = ((sample shr (8 * b)) and 0xFFL).toByte()
            }
        }
        return out
    }

    private fun computeFileSha256(context: Context, filePath: String, uri: String): String? {
        return runCatching {
            val md = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(16_384)
            val stream = when {
                filePath.isNotBlank() && File(filePath).isFile -> FileInputStream(File(filePath))
                uri.startsWith("content://") -> context.contentResolver.openInputStream(Uri.parse(uri))
                else -> null
            } ?: return@runCatching null

            stream.use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    md.update(buffer, 0, read)
                }
            }
            md.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }

    private fun setExtractorSource(
        context: Context,
        extractor: MediaExtractor,
        filePath: String,
        uri: String,
    ): Boolean {
        if (filePath.isNotBlank()) {
            val f = File(filePath)
            if (f.isFile) {
                val ok = runCatching {
                    FileInputStream(f).use { fis -> extractor.setDataSource(fis.fd) }
                    true
                }.getOrDefault(false)
                if (ok) return true
            }
        }
        if (uri.isNotBlank()) {
            val ok = runCatching {
                extractor.setDataSource(context, Uri.parse(uri), null)
                true
            }.getOrDefault(false)
            if (ok) return true
        }
        return false
    }

    private fun findAudioTrack(extractor: MediaExtractor): Pair<Int, MediaFormat>? {
        for (i in 0 until extractor.trackCount) {
            val fmt = extractor.getTrackFormat(i)
            val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith("audio/")) {
                return i to fmt
            }
        }
        return null
    }

    private fun createReliableDecoder(mime: String, format: MediaFormat): MediaCodec {
        val candidates = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
            .filter { !it.isEncoder && it.supportedTypes.any { t -> t.equals(mime, ignoreCase = true) } }
            .map { it.name }
        val ordered = NativeAudioEngine.sortDecodersByReliability(candidates)
        for (name in ordered) {
            val created = runCatching {
                MediaCodec.createByCodecName(name).apply {
                    configure(format, null, null, 0)
                    start()
                }
            }.getOrNull()
            if (created != null) return created
        }
        return MediaCodec.createDecoderByType(mime).apply {
            configure(format, null, null, 0)
            start()
        }
    }

    private fun extractInterleavedFloats(
        buf: java.nio.ByteBuffer,
        pcmEncoding: Int,
        channels: Int,
        statedBitDepth: Int,
        lsbCounts: IntArray,
        onLsbObserved: (Int) -> Unit,
        scratch: FloatArray,
        onGrow: (FloatArray) -> Unit,
    ): Int {
        var out = scratch
        var count = 0
        var lsbAdded = 0
        fun ensureCap(needed: Int) {
            if (needed > out.size) {
                out = out.copyOf(maxOf(needed, out.size * 2))
                onGrow(out)
            }
        }

        when (pcmEncoding) {
            AndroidAudioFormat.ENCODING_PCM_FLOAT -> {
                val fb = buf.asFloatBuffer()
                val n = fb.remaining()
                ensureCap(n)
                fb.get(out, 0, n)
                for (i in 0 until n) out[i] = out[i].coerceIn(-1f, 1f)
                count = n / channels
            }

            ENCODING_PCM_24BIT_PACKED -> {
                val totalSamples = buf.remaining() / 3
                ensureCap(totalSamples)
                for (i in 0 until totalSamples) {
                    val b0 = buf.get().toInt() and 0xFF
                    val b1 = buf.get().toInt() and 0xFF
                    val b2 = buf.get().toInt()
                    if (statedBitDepth >= 24 && (i and 7) == 0) {
                        lsbCounts[b0]++
                        lsbAdded++
                    }
                    val s24 = (b2 shl 16) or (b1 shl 8) or b0
                    out[i] = (s24 / 8_388_608f).coerceIn(-1f, 1f)
                }
                count = totalSamples / channels
            }

            ENCODING_PCM_32BIT -> {
                val ib = buf.asIntBuffer()
                val n = ib.remaining()
                ensureCap(n)
                for (i in 0 until n) {
                    val s = ib.get()
                    if (statedBitDepth >= 24 && (i and 7) == 0) {
                        lsbCounts[(s ushr 8) and 0xFF]++
                        lsbAdded++
                    }
                    out[i] = (s / 2_147_483_648f).coerceIn(-1f, 1f)
                }
                count = n / channels
            }

            else -> {
                val sb = buf.asShortBuffer()
                val n = sb.remaining()
                ensureCap(n)
                for (i in 0 until n) {
                    out[i] = sb.get() / 32_768f
                }
                count = n / channels
            }
        }
        if (lsbAdded > 0) onLsbObserved(lsbAdded)
        return count
    }
}

private fun MediaFormat.getIntOrDefault(key: String, default: Int): Int =
    if (containsKey(key)) getInteger(key) else default

private fun MediaFormat.getLongOrDefault(key: String, default: Long): Long =
    if (containsKey(key)) getLong(key) else default
