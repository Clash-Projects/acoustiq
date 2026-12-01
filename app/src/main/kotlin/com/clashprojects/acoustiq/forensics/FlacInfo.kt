package com.clashprojects.acoustiq.forensics

enum class ForensicStatus {
    GENUINE,
    SUSPICIOUS,
    FAKE,
    UNTESTED,
    UNVERIFIED,
}

/**
 * Forensic metadata and spectral analysis record for a local FLAC file.
 */
data class FlacInfo(
    val filePath: String,
    val fileName: String,
    val fileSizeMb: Float,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String = "",
    val sampleRate: Int,
    val bitDepth: Int,
    val channels: Int,
    val durationSec: Double,
    val durationStr: String,
    val bitrateKbps: Int,
    val hasCover: Boolean,
    val coverBytes: ByteArray? = null,
    val cutoffKhz: Double,
    val maxKhz: Double,
    val slopeDropDb: Double = 0.0,
    val score: Int,
    val verdict: String,
    val status: ForensicStatus,
    val isFake24: Boolean,
    val spectrumBands: List<Float> = emptyList(),
    val spectrogramMatrix: List<List<Float>> = emptyList(),
    val hasLyrics: Boolean = false,
    val lyricsText: String? = null,
    val audioMd5: String? = null,
    val replayGainTrackDb: Double? = null,
    val replayGainAlbumDb: Double? = null,
    val error: String? = null,
) {
    val shortBadge: String
        get() = when {
            status == ForensicStatus.UNTESTED -> "UNTESTED"
            status == ForensicStatus.UNVERIFIED -> "UNVERIFIED"
            score >= 90 -> "GENUINE LOSSLESS"
            score >= 80 -> "STUDIO MASTER"
            score >= 50 -> "SUSPICIOUS UPSCALE"
            else -> "FAKE LOSSLESS"
        }

    companion object {
        fun withError(filePath: String, fileName: String, error: String): FlacInfo = FlacInfo(
            filePath = filePath,
            fileName = fileName,
            fileSizeMb = 0f,
            title = fileName,
            artist = "Unknown Artist",
            album = "Unknown Album",
            sampleRate = 0,
            bitDepth = 0,
            channels = 0,
            durationSec = 0.0,
            durationStr = "0m 00s",
            bitrateKbps = 0,
            hasCover = false,
            cutoffKhz = 0.0,
            maxKhz = 24.0,
            slopeDropDb = 0.0,
            score = 0,
            verdict = error,
            status = ForensicStatus.UNVERIFIED,
            isFake24 = false,
            error = error,
        )
    }
}
