package com.clashprojects.acoustiq.forensics

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * Pure Kotlin FLAC bitstream metadata & tag parser with optional deep STFT analysis.
 *
 * Parses `fLaC` magic, `STREAMINFO` (sample rate, channels, bit depth, total samples, MD5),
 * `VORBIS_COMMENT` tags (including embedded lyrics and ReplayGain), `PICTURE` blocks,
 * and adjacent `.lrc` sidecars.
 */
object FlacParser {

    private const val MAX_INLINE_COVER_BYTES = 5 * 1024 * 1024
    private const val MAX_LAZY_COVER_BYTES = 10 * 1024 * 1024

    suspend fun analyzeFile(
        filePath: String,
        deepDsp: Boolean = true,
        readCoverBytes: Boolean = false,
    ): FlacInfo = withContext(Dispatchers.IO) {
        val file = File(filePath)
        val fileName = file.name.ifBlank { filePath.substringAfterLast('/') }
        val stem = fileName.substringBeforeLast('.')

        if (!file.isFile) {
            return@withContext FlacInfo.withError(filePath, fileName, "File not found")
        }

        val parsed = parseMetadataSync(
            file = file,
            filePath = filePath,
            fileName = fileName,
            stem = stem,
            readCoverBytes = readCoverBytes,
        )

        if (parsed.error != null || !deepDsp) {
            return@withContext parsed
        }

        val decoded = runCatching {
            MediaCodecPcmDecoder.decodeSamples(filePath = filePath, statedBitDepth = parsed.bitDepth)
        }.getOrNull()

        val dspResult = if (decoded == null) {
            StftEngine.unverifiedResult()
        } else {
            StftEngine.analyzePcm(
                rawSamples = decoded.samples,
                sampleRate = parsed.sampleRate,
                statedBitDepth = parsed.bitDepth,
                isFake24 = decoded.isPaddedFake24,
            )
        }

        parsed.copy(
            cutoffKhz = dspResult.cutoffKhz,
            maxKhz = dspResult.displayMaxKhz,
            slopeDropDb = dspResult.slopeDropDb,
            score = dspResult.score,
            verdict = dspResult.verdict,
            status = dspResult.status,
            isFake24 = dspResult.isFake24,
            spectrumBands = dspResult.spectrumBands,
            spectrogramMatrix = dspResult.spectrogramMatrix,
        )
    }

    /**
     * Synchronous shallow header/tag parse returning `UNTESTED` status without invoking `MediaCodec`.
     */
    fun parseMetadataSync(
        file: File,
        filePath: String = file.absolutePath,
        fileName: String = file.name,
        stem: String = fileName.substringBeforeLast('.'),
        readCoverBytes: Boolean = false,
    ): FlacInfo {
        if (!file.isFile) {
            return FlacInfo.withError(filePath, fileName, "File not found")
        }

        val fileSize = file.length()
        val fileSizeMb = (((fileSize / (1024.0 * 1024.0)) * 100.0).roundToInt() / 100.0).toFloat()

        return try {
            RandomAccessFile(file, "r").use { raf ->
                val magic = ByteArray(4)
                if (raf.read(magic) < 4 || !isFlacMagic(magic)) {
                    return FlacInfo.withError(
                        filePath,
                        fileName,
                        "Not a valid FLAC file (missing magic header)",
                    )
                }

                var sampleRate = 44100
                var channels = 2
                var bitDepth = 16
                var totalSamples = 0L
                var hasStreamInfo = false
                var audioMd5: String? = null

                val tags = HashMap<String, String>()
                var hasCover = false
                var coverBytes: ByteArray? = null

                val header = ByteArray(4)
                while (raf.read(header) == 4) {
                    val b0 = header[0].toInt() and 0xFF
                    val isLast = (b0 and 0x80) != 0
                    val blockType = b0 and 0x7F
                    val blockLen = ((header[1].toInt() and 0xFF) shl 16) or
                        ((header[2].toInt() and 0xFF) shl 8) or
                        (header[3].toInt() and 0xFF)

                    if (blockLen < 0) break

                    when (blockType) {
                        0 -> {
                            val data = readExactOrAvailable(raf, blockLen)
                            val info = parseStreamInfoBlock(data)
                            if (info != null) {
                                sampleRate = info.sampleRate
                                channels = info.channels
                                bitDepth = info.bitDepth
                                totalSamples = info.totalSamples
                                audioMd5 = info.audioMd5
                                hasStreamInfo = true
                            }
                        }

                        4 -> {
                            val data = readExactOrAvailable(raf, blockLen)
                            parseVorbisCommentBlock(data, tags)
                        }

                        6 -> {
                            hasCover = true
                            if (readCoverBytes && coverBytes == null && blockLen in 32 until MAX_INLINE_COVER_BYTES) {
                                val data = readExactOrAvailable(raf, blockLen)
                                coverBytes = parsePictureBlock(data)
                            } else {
                                skipFully(raf, blockLen.toLong())
                            }
                        }

                        else -> {
                            skipFully(raf, blockLen.toLong())
                        }
                    }

                    if (isLast) break
                }

                if (!hasStreamInfo) {
                    return FlacInfo.withError(filePath, fileName, "Invalid FLAC: Missing STREAMINFO block")
                }

                val durationSec = if (sampleRate > 0 && totalSamples > 0L) {
                    totalSamples.toDouble() / sampleRate.toDouble()
                } else {
                    0.0
                }
                val mins = (durationSec / 60.0).toInt()
                val secs = (durationSec % 60.0).toInt()
                val durationStr = "${mins}m ${secs.padLeftZero(2)}s"

                val bitrateKbps = if (durationSec > 0.0) {
                    ((fileSize * 8.0) / durationSec / 1000.0).roundToInt()
                } else {
                    0
                }

                val title = tags["title"]?.ifBlank { null } ?: stem
                val artist = tags["artist"]?.ifBlank { null } ?: "Unknown Artist"
                val albumArtist = (tags["albumartist"] ?: tags["album artist"])?.ifBlank { null } ?: ""
                val album = tags["album"]?.ifBlank { null } ?: "Unknown Album"

                var lyrics = tags["syncedlyrics"]
                    ?: tags["lyrics_synced"]
                    ?: tags["lyrics"]
                    ?: tags["unsyncedlyrics"]
                    ?: tags["unsynced lyrics"]

                if (lyrics.isNullOrBlank()) {
                    lyrics = readSidecarLrc(filePath)
                }
                val hasLyrics = !lyrics.isNullOrBlank()

                val rgTrackDb = parseReplayGainDb(tags["replaygain_track_gain"])
                val rgAlbumDb = parseReplayGainDb(tags["replaygain_album_gain"])

                val nyquistKhz = sampleRate / 2000.0
                FlacInfo(
                    filePath = filePath,
                    fileName = fileName,
                    fileSizeMb = fileSizeMb,
                    title = title,
                    artist = artist,
                    album = album,
                    albumArtist = albumArtist,
                    sampleRate = sampleRate,
                    bitDepth = bitDepth,
                    channels = channels,
                    durationSec = durationSec,
                    durationStr = durationStr,
                    bitrateKbps = bitrateKbps,
                    hasCover = hasCover,
                    coverBytes = coverBytes,
                    cutoffKhz = nyquistKhz,
                    maxKhz = nyquistKhz,
                    slopeDropDb = 0.0,
                    score = 0,
                    verdict = "Pending Forensic Audit · Tap to analyze",
                    status = ForensicStatus.UNTESTED,
                    isFake24 = false,
                    hasLyrics = hasLyrics,
                    lyricsText = lyrics,
                    audioMd5 = audioMd5,
                    replayGainTrackDb = rgTrackDb,
                    replayGainAlbumDb = rgAlbumDb,
                )
            }
        } catch (t: Throwable) {
            FlacInfo.withError(filePath, fileName, "Read error: ${t.message ?: t.javaClass.simpleName}")
        }
    }

    /**
     * Lazy-extracts embedded FLAC artwork bytes without holding artwork in batch scan memory.
     */
    suspend fun extractCoverBytes(filePath: String): ByteArray? = withContext(Dispatchers.IO) {
        val file = File(filePath)
        if (!file.isFile) return@withContext null

        runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val magic = ByteArray(4)
                if (raf.read(magic) < 4 || !isFlacMagic(magic)) return@withContext null

                val header = ByteArray(4)
                while (raf.read(header) == 4) {
                    val b0 = header[0].toInt() and 0xFF
                    val isLast = (b0 and 0x80) != 0
                    val blockType = b0 and 0x7F
                    val blockLen = ((header[1].toInt() and 0xFF) shl 16) or
                        ((header[2].toInt() and 0xFF) shl 8) or
                        (header[3].toInt() and 0xFF)
                    if (blockLen < 0) break

                    if (blockType == 6) {
                        if (blockLen in 32 until MAX_LAZY_COVER_BYTES) {
                            val data = readExactOrAvailable(raf, blockLen)
                            return@withContext parsePictureBlock(data)
                        }
                        return@withContext null
                    } else {
                        skipFully(raf, blockLen.toLong())
                    }

                    if (isLast) break
                }
                null
            }
        }.getOrNull()
    }

    internal data class StreamInfoData(
        val sampleRate: Int,
        val channels: Int,
        val bitDepth: Int,
        val totalSamples: Long,
        val audioMd5: String?,
    )

    internal fun isFlacMagic(bytes: ByteArray): Boolean =
        bytes.size >= 4 &&
            bytes[0] == 0x66.toByte() &&
            bytes[1] == 0x4C.toByte() &&
            bytes[2] == 0x61.toByte() &&
            bytes[3] == 0x43.toByte()

    internal fun parseStreamInfoBlock(data: ByteArray): StreamInfoData? {
        if (data.size < 18) return null
        val d10 = data[10].toInt() and 0xFF
        val d11 = data[11].toInt() and 0xFF
        val d12 = data[12].toInt() and 0xFF
        val d13 = data[13].toInt() and 0xFF

        val sampleRate = (d10 shl 12) or (d11 shl 4) or (d12 ushr 4)
        val channels = ((d12 ushr 1) and 0x07) + 1
        val bitDepth = (((d12 and 0x01) shl 4) or (d13 ushr 4)) + 1
        val totalSamples = ((d13.toLong() and 0x0FL) shl 32) or
            ((data[14].toLong() and 0xFFL) shl 24) or
            ((data[15].toLong() and 0xFFL) shl 16) or
            ((data[16].toLong() and 0xFFL) shl 8) or
            (data[17].toLong() and 0xFFL)

        var audioMd5: String? = null
        if (data.size >= 34) {
            val md5Hex = buildString(32) {
                for (i in 18 until 34) {
                    val b = data[i].toInt() and 0xFF
                    append(((b ushr 4) and 0xF).toString(16))
                    append((b and 0xF).toString(16))
                }
            }.lowercase()
            if (md5Hex.any { it != '0' }) {
                audioMd5 = md5Hex
            }
        }

        return StreamInfoData(
            sampleRate = sampleRate,
            channels = channels,
            bitDepth = bitDepth,
            totalSamples = totalSamples,
            audioMd5 = audioMd5,
        )
    }

    internal fun parseVorbisCommentBlock(data: ByteArray, outTags: MutableMap<String, String>) {
        if (data.size < 8) return
        val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        val vendorLen = buf.getInt(0).toLong() and 0xFFFFFFFFL
        var posLong = 4L + vendorLen
        if (posLong + 4L > data.size) return

        var pos = posLong.toInt()
        val count = buf.getInt(pos).toLong() and 0xFFFFFFFFL
        pos += 4

        val maxEntries = minOf(count, 4096L).toInt()
        for (i in 0 until maxEntries) {
            if (pos + 4 > data.size) break
            val commentLenLong = buf.getInt(pos).toLong() and 0xFFFFFFFFL
            pos += 4
            if (commentLenLong > data.size - pos) break
            val commentLen = commentLenLong.toInt()

            val comment = String(data, pos, commentLen, Charsets.UTF_8)
            pos += commentLen

            val eqIdx = comment.indexOf('=')
            if (eqIdx > 0) {
                val key = comment.substring(0, eqIdx).trim().lowercase()
                val value = comment.substring(eqIdx + 1).trim()
                outTags[key] = value
            }
        }
    }

    internal fun parsePictureBlock(data: ByteArray): ByteArray? {
        if (data.size < 32) return null
        val buf = ByteBuffer.wrap(data).order(ByteOrder.BIG_ENDIAN)
        var pos = 4 // skip picture type
        val mimeLen = buf.getInt(pos)
        if (mimeLen < 0 || pos + 4 + mimeLen + 4 > data.size) return null
        pos += 4 + mimeLen

        val descLen = buf.getInt(pos)
        if (descLen < 0 || pos + 4 + descLen + 20 > data.size) return null
        pos += 4 + descLen + 16 // width, height, depth, indexed colors

        val dataLen = buf.getInt(pos)
        pos += 4
        if (dataLen <= 0 || pos + dataLen > data.size) return null
        return data.copyOfRange(pos, pos + dataLen)
    }

    internal fun parseReplayGainDb(raw: String?): Double? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.lowercase().replace("db", "").trim()
        return cleaned.toDoubleOrNull()
    }

    private fun readSidecarLrc(filePath: String): String? {
        val dot = filePath.lastIndexOf('.')
        if (dot <= filePath.lastIndexOf('/')) return null
        val lrcFile = File("${filePath.substring(0, dot)}.lrc")
        if (!lrcFile.isFile) return null
        return runCatching { lrcFile.readText(Charsets.UTF_8).trim().ifEmpty { null } }.getOrNull()
    }

    private fun readExactOrAvailable(raf: RandomAccessFile, len: Int): ByteArray {
        val buffer = ByteArray(len)
        var offset = 0
        while (offset < len) {
            val read = raf.read(buffer, offset, len - offset)
            if (read <= 0) break
            offset += read
        }
        return if (offset == len) buffer else buffer.copyOf(offset)
    }

    private fun skipFully(raf: RandomAccessFile, bytesToSkip: Long) {
        if (bytesToSkip <= 0L) return
        val target = (raf.filePointer + bytesToSkip).coerceAtMost(raf.length())
        raf.seek(target)
    }

    private fun Int.padLeftZero(width: Int): String = toString().padStart(width, '0')
}
