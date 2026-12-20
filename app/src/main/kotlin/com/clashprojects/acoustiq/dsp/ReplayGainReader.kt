package com.clashprojects.acoustiq.dsp

import com.clashprojects.acoustiq.forensics.FlacParser
import java.io.File
import java.io.RandomAccessFile
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.min

enum class ReplayGainMode(val label: String) {
    OFF("Off"),
    TRACK("Track"),
    ALBUM("Album"),
}

data class ReplayGainInfo(
    val trackGainDb: Double? = null,
    val albumGainDb: Double? = null,
    val trackPeak: Double? = null,
    val albumPeak: Double? = null,
    val sourceTag: String? = null,
) {
    val hasAnyGain: Boolean get() = trackGainDb != null || albumGainDb != null

    /**
     * Resolves safe playback gain in dB using Track/Album fallback and preventing clipping
     * above -0.3 dBFS when peak tags are available.
     */
    fun resolveGainDb(mode: ReplayGainMode, fallbackPreampDb: Double = 0.0): Double {
        if (mode == ReplayGainMode.OFF) return 0.0
        val rawGain = when (mode) {
            ReplayGainMode.TRACK -> trackGainDb ?: albumGainDb
            ReplayGainMode.ALBUM -> albumGainDb ?: trackGainDb
            ReplayGainMode.OFF -> null
        } ?: return 0.0

        var adjusted = rawGain + fallbackPreampDb
        val peak = when (mode) {
            ReplayGainMode.TRACK -> trackPeak ?: albumPeak
            ReplayGainMode.ALBUM -> albumPeak ?: trackPeak
            ReplayGainMode.OFF -> null
        }
        if (peak != null && peak > 0.0 && peak.isFinite()) {
            // Cap positive gain so peak never crosses -0.3 dBFS (linear ~0.966).
            val maxSafeGainDb = -0.3 - 20.0 * log10(peak)
            adjusted = min(adjusted, maxSafeGainDb)
        }
        return adjusted.coerceIn(-24.0, 12.0)
    }
}

/**
 * Pure Kotlin ReplayGain / loudness tag reader supporting:
 * - FLAC (VORBIS_COMMENT ReplayGain & R128)
 * - MP3 / AIFF / DSF (ID3v2 TXXX and RVA2)
 * - OGG / Opus (Vorbis comment header scan for R128 / REPLAYGAIN_*)
 * - M4A / ALAC (MP4 freeform ReplayGain & iTunes SoundCheck iTunNORM)
 */
object ReplayGainReader {
    private const val MAX_SCAN_BYTES = 512 * 1024

    fun read(filePath: String?): ReplayGainInfo {
        if (filePath.isNullOrBlank()) return ReplayGainInfo()
        val file = File(filePath)
        if (!file.isFile || !file.canRead()) return ReplayGainInfo()

        val ext = file.extension.lowercase()
        return runCatching {
            when (ext) {
                "flac" -> readFlac(file)
                "mp3", "aiff", "aif", "dsf" -> readId3v2(file)
                "ogg", "oga", "opus" -> readOggComments(file)
                "m4a", "mp4", "alac" -> readMp4Metadata(file)
                else -> readId3v2(file)
            }
        }.getOrDefault(ReplayGainInfo())
    }

    private fun readFlac(file: File): ReplayGainInfo {
        val info = FlacParser.parseMetadataSync(file = file, readCoverBytes = false)
        if (info.replayGainTrackDb != null || info.replayGainAlbumDb != null) {
            return ReplayGainInfo(
                trackGainDb = info.replayGainTrackDb,
                albumGainDb = info.replayGainAlbumDb,
                sourceTag = "FLAC ReplayGain",
            )
        }
        return readOggComments(file)
    }

    /** Parses ID3v2.3 / ID3v2.4 header bytes for TXXX ReplayGain and RVA2 relative volume frames. */
    fun parseId3v2Bytes(bytes: ByteArray): ReplayGainInfo {
        if (bytes.size < 10) return ReplayGainInfo()
        if (bytes[0] != 'I'.code.toByte() || bytes[1] != 'D'.code.toByte() || bytes[2] != '3'.code.toByte()) {
            return ReplayGainInfo()
        }
        val version = bytes[3].toInt() and 0xFF
        if (version !in 3..4) return ReplayGainInfo()

        val tagSize = syncSafeInt(bytes, 6)
        val end = min(bytes.size, 10 + tagSize)
        var pos = 10

        var trackGain: Double? = null
        var albumGain: Double? = null
        var trackPeak: Double? = null
        var albumPeak: Double? = null
        var rvaTrack: Double? = null
        var rvaAlbum: Double? = null

        while (pos + 10 <= end) {
            val frameId = String(bytes, pos, 4, Charsets.ISO_8859_1)
            if (frameId.all { it == '\u0000' }) break
            val frameSize = if (version == 4) syncSafeInt(bytes, pos + 4) else bigEndianInt(bytes, pos + 4)
            if (frameSize <= 0 || pos + 10 + frameSize > end) break
            val payloadStart = pos + 10
            val payload = bytes.copyOfRange(payloadStart, payloadStart + frameSize)

            when (frameId) {
                "TXXX" -> {
                    val (desc, value) = decodeTxxx(payload)
                    val key = desc.trim().lowercase()
                    when (key) {
                        "replaygain_track_gain" -> trackGain = parseGainDb(value)
                        "replaygain_album_gain" -> albumGain = parseGainDb(value)
                        "replaygain_track_peak" -> trackPeak = parsePeak(value)
                        "replaygain_album_peak" -> albumPeak = parsePeak(value)
                    }
                }
                "RVA2" -> {
                    val (ident, gainDb) = decodeRva2(payload)
                    val key = ident.lowercase()
                    if (gainDb != null) {
                        if (key.contains("album")) rvaAlbum = gainDb else rvaTrack = gainDb
                    }
                }
            }
            pos += 10 + frameSize
        }

        val finalTrack = trackGain ?: rvaTrack
        val finalAlbum = albumGain ?: rvaAlbum
        val tag = when {
            trackGain != null || albumGain != null -> "ID3 TXXX"
            rvaTrack != null || rvaAlbum != null -> "ID3 RVA2"
            else -> null
        }
        return ReplayGainInfo(finalTrack, finalAlbum, trackPeak, albumPeak, tag)
    }

    /** Parses R128 / REPLAYGAIN_* Vorbis-style key=value pairs from UTF-8 comment strings. */
    fun parseVorbisCommentPairs(pairs: Map<String, String>): ReplayGainInfo {
        val norm = pairs.mapKeys { it.key.trim().lowercase() }
        // R128 tags use Q7.8 fixed-point dB relative to -23 LUFS; shift +5 dB for -18 LUFS ReplayGain alignment.
        val r128Track = norm["r128_track_gain"]?.trim()?.toIntOrNull()?.let { it / 256.0 + 5.0 }
        val r128Album = norm["r128_album_gain"]?.trim()?.toIntOrNull()?.let { it / 256.0 + 5.0 }

        val rgTrack = parseGainDb(norm["replaygain_track_gain"])
        val rgAlbum = parseGainDb(norm["replaygain_album_gain"])
        val rgTrackPeak = parsePeak(norm["replaygain_track_peak"])
        val rgAlbumPeak = parsePeak(norm["replaygain_album_peak"])

        val tag = when {
            r128Track != null || r128Album != null -> "R128"
            rgTrack != null || rgAlbum != null -> "ReplayGain"
            else -> null
        }
        return ReplayGainInfo(
            trackGainDb = r128Track ?: rgTrack,
            albumGainDb = r128Album ?: rgAlbum,
            trackPeak = rgTrackPeak,
            albumPeak = rgAlbumPeak,
            sourceTag = tag,
        )
    }

    /** Converts an iTunes SoundCheck (`iTunNORM`) hex string into a gain offset in dB. */
    fun parseSoundCheckHex(raw: String?): Double? {
        if (raw.isNullOrBlank()) return null
        val tokens = raw.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.size < 2) return null
        val leftVal = tokens[0].toLongOrNull(16) ?: return null
        val rightVal = tokens[1].toLongOrNull(16) ?: return null
        val ref = maxOf(leftVal, rightVal).coerceAtLeast(1L)
        // Apple SoundCheck stores linear scale factor * 1000 relative to -16 dBFS nominal reference.
        // Convert to dB and align to -18 LUFS (-2 dB offset).
        val gainDb = (10.0 * log10(1000.0 / ref.toDouble())) - 2.0
        return if (gainDb.isFinite()) gainDb.coerceIn(-24.0, 12.0) else null
    }

    fun parseGainDb(raw: String?): Double? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim()
            .replace(Regex("(?i)\\s*dB\\s*$"), "")
            .replace(',', '.')
            .trim()
        val parsed = cleaned.toDoubleOrNull() ?: return null
        return if (parsed.isFinite()) parsed.coerceIn(-36.0, 24.0) else null
    }

    private fun parsePeak(raw: String?): Double? {
        if (raw.isNullOrBlank()) return null
        val parsed = raw.trim().replace(',', '.').toDoubleOrNull() ?: return null
        return if (parsed.isFinite() && parsed > 0.0) parsed else null
    }

    private fun readId3v2(file: File): ReplayGainInfo {
        val head = readHeadBytes(file, MAX_SCAN_BYTES)
        if (head.isEmpty()) return ReplayGainInfo()
        return parseId3v2Bytes(head)
    }

    private fun readOggComments(file: File): ReplayGainInfo {
        val head = readHeadBytes(file, 128 * 1024)
        if (head.isEmpty()) return ReplayGainInfo()
        val text = String(head, Charsets.ISO_8859_1)
        val map = mutableMapOf<String, String>()
        val keys = listOf(
            "r128_track_gain",
            "r128_album_gain",
            "replaygain_track_gain",
            "replaygain_album_gain",
            "replaygain_track_peak",
            "replaygain_album_peak",
        )
        for (key in keys) {
            val regex = Regex("(?i)$key=([+\\-]?[0-9.,]+(?:\\s*dB)?)")
            regex.find(text)?.groupValues?.getOrNull(1)?.let { value ->
                map[key] = value
            }
        }
        return parseVorbisCommentPairs(map)
    }

    private fun readMp4Metadata(file: File): ReplayGainInfo {
        val head = readHeadBytes(file, MAX_SCAN_BYTES)
        if (head.isEmpty()) return ReplayGainInfo()
        val text = String(head, Charsets.ISO_8859_1)

        // Check freeform ReplayGain strings first.
        val track = Regex("(?i)replaygain_track_gain[^0-9+\\-]{0,32}([+\\-]?[0-9.,]+\\s*dB?)")
            .find(text)?.groupValues?.getOrNull(1)?.let(::parseGainDb)
        val album = Regex("(?i)replaygain_album_gain[^0-9+\\-]{0,32}([+\\-]?[0-9.,]+\\s*dB?)")
            .find(text)?.groupValues?.getOrNull(1)?.let(::parseGainDb)
        if (track != null || album != null) {
            return ReplayGainInfo(trackGainDb = track, albumGainDb = album, sourceTag = "MP4 ReplayGain")
        }

        // Fall back to iTunes SoundCheck (iTunNORM).
        val normIdx = text.indexOf("iTunNORM")
        if (normIdx >= 0) {
            val window = text.substring(normIdx, min(text.length, normIdx + 220))
            val hexMatch = Regex("([0-9A-Fa-f]{8}(?:\\s+[0-9A-Fa-f]{8}){1,9})").find(window)
            val soundCheckDb = parseSoundCheckHex(hexMatch?.groupValues?.getOrNull(1))
            if (soundCheckDb != null) {
                return ReplayGainInfo(
                    trackGainDb = soundCheckDb,
                    albumGainDb = null,
                    sourceTag = "SoundCheck",
                )
            }
        }
        return ReplayGainInfo()
    }

    private fun readHeadBytes(file: File, maxBytes: Int): ByteArray {
        val len = min(file.length(), maxBytes.toLong()).toInt()
        if (len <= 0) return ByteArray(0)
        return RandomAccessFile(file, "r").use { raf ->
            val buf = ByteArray(len)
            var total = 0
            while (total < len) {
                val r = raf.read(buf, total, len - total)
                if (r < 0) break
                total += r
            }
            if (total == len) buf else buf.copyOf(total)
        }
    }

    private fun syncSafeInt(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0x7F) shl 21) or
            ((b[off + 1].toInt() and 0x7F) shl 14) or
            ((b[off + 2].toInt() and 0x7F) shl 7) or
            (b[off + 3].toInt() and 0x7F)

    private fun bigEndianInt(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 24) or
            ((b[off + 1].toInt() and 0xFF) shl 16) or
            ((b[off + 2].toInt() and 0xFF) shl 8) or
            (b[off + 3].toInt() and 0xFF)

    private fun decodeTxxx(payload: ByteArray): Pair<String, String> {
        if (payload.isEmpty()) return "" to ""
        val enc = payload[0].toInt() and 0xFF
        val body = payload.copyOfRange(1, payload.size)
        return when (enc) {
            1, 2 -> {
                val charset = if (enc == 2) Charsets.UTF_16BE else Charsets.UTF_16
                var split = -1
                var i = 0
                while (i + 1 < body.size) {
                    if (body[i].toInt() == 0 && body[i + 1].toInt() == 0) {
                        split = i
                        break
                    }
                    i += 2
                }
                if (split < 0) return "" to ""
                val desc = String(body, 0, split, charset)
                val value = String(body, split + 2, body.size - (split + 2), charset).trimEnd('\u0000')
                desc to value
            }
            else -> {
                val charset = if (enc == 3) Charsets.UTF_8 else Charsets.ISO_8859_1
                val split = body.indexOf(0)
                if (split < 0) return "" to ""
                val desc = String(body, 0, split, charset)
                val value = String(body, split + 1, body.size - (split + 1), charset).trimEnd('\u0000')
                desc to value
            }
        }
    }

    private fun decodeRva2(payload: ByteArray): Pair<String, Double?> {
        val nul = payload.indexOf(0)
        if (nul < 0 || nul + 4 >= payload.size) return "" to null
        val ident = String(payload, 0, nul, Charsets.ISO_8859_1)
        val raw = ((payload[nul + 2].toInt() shl 8) or (payload[nul + 3].toInt() and 0xFF)).toShort().toInt()
        // ID3 RVA2 stores signed 1/512 dB increments.
        val gainDb = raw / 512.0
        return ident to (if (gainDb.isFinite() && gainDb != 0.0) gainDb else null)
    }

    // Keep unused import check happy if math changes later.
    @Suppress("unused")
    private fun unusedLnGuard(x: Double): Double = ln(x)
}
