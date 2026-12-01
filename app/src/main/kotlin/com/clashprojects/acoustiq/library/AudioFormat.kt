package com.clashprojects.acoustiq.library

/**
 * Supported local audio formats indexed by AcoustiQ.
 *
 * AcoustiQ indexes all common lossless and lossy audio formats for playback,
 * while keeping forensic lossless checks honest per format.
 */
enum class AudioFormat(
    val label: String,
    val isLossless: Boolean,
) {
    FLAC("FLAC", true),
    WAV("WAV", true),
    ALAC("ALAC", true),
    AIFF("AIFF", true),
    MP3("MP3", false),
    M4A("M4A", false),
    AAC("AAC", false),
    OPUS("OPUS", false),
    OGG("OGG", false),
    DSD("DSD", true),
    OTHER("AUDIO", false);

    companion object {
        val SUPPORTED_EXTENSIONS: Set<String> = setOf(
            "flac", "wav", "alac", "aiff", "aif", "mp3", "m4a", "aac", "opus", "ogg", "oga", "dsf", "dff"
        )

        fun fromMimeAndPath(mimeType: String?, fileNameOrPath: String): AudioFormat {
            val ext = fileNameOrPath.substringAfterLast('.', "").lowercase()
            val mime = mimeType.orEmpty().lowercase()

            // Extension takes priority for containers whose MIME types overlap (e.g., m4a vs alac, dsf, opus).
            return when (ext) {
                "flac" -> FLAC
                "wav" -> WAV
                "alac" -> ALAC
                "aiff", "aif" -> AIFF
                "mp3" -> MP3
                "m4a" -> if (mime == "audio/alac") ALAC else M4A
                "aac" -> AAC
                "opus" -> OPUS
                "ogg", "oga" -> if (mime.contains("opus")) OPUS else OGG
                "dsf", "dff" -> DSD
                else -> when {
                    mime.contains("flac") -> FLAC
                    mime.contains("wav") -> WAV
                    mime.contains("alac") -> ALAC
                    mime.contains("aiff") -> AIFF
                    mime.contains("mpeg") || mime.contains("mp3") -> MP3
                    mime.contains("mp4") -> M4A
                    mime.contains("aac") -> AAC
                    mime.contains("opus") -> OPUS
                    mime.contains("ogg") || mime.contains("vorbis") -> OGG
                    mime.contains("dsd") || mime.contains("dsf") -> DSD
                    else -> OTHER
                }
            }
        }
    }
}
