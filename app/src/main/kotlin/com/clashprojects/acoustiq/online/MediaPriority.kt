package com.clashprojects.acoustiq.online

enum class CoverOrigin {
    CUSTOM,
    EMBEDDED,
    FOLDER,
    ONLINE_FETCHED,
    NONE,
}

enum class LyricsOrigin {
    CUSTOM,
    SIDECAR,
    EMBEDDED,
    ONLINE_FETCHED,
    NONE,
}

/**
 * Pure priority rules shared by cover/lyrics loaders and JVM unit tests.
 * Covers: User-picked > Embedded > Folder > Auto-fetched.
 * Lyrics: User-picked > Sidecar > Embedded > Auto-fetched.
 */
object MediaPriority {
    fun resolveCoverOrigin(
        hasCustom: Boolean,
        hasEmbedded: Boolean,
        hasFolder: Boolean,
        hasOnlineFetched: Boolean,
    ): CoverOrigin = when {
        hasCustom -> CoverOrigin.CUSTOM
        hasEmbedded -> CoverOrigin.EMBEDDED
        hasFolder -> CoverOrigin.FOLDER
        hasOnlineFetched -> CoverOrigin.ONLINE_FETCHED
        else -> CoverOrigin.NONE
    }

    fun resolveLyricsOrigin(
        hasCustom: Boolean,
        hasSidecar: Boolean,
        hasEmbedded: Boolean,
        hasOnlineFetched: Boolean,
    ): LyricsOrigin = when {
        hasCustom -> LyricsOrigin.CUSTOM
        hasSidecar -> LyricsOrigin.SIDECAR
        hasEmbedded -> LyricsOrigin.EMBEDDED
        hasOnlineFetched -> LyricsOrigin.ONLINE_FETCHED
        else -> LyricsOrigin.NONE
    }

    fun isLowResCover(widthPx: Int, heightPx: Int, thresholdPx: Int = 500): Boolean =
        widthPx in 1 until thresholdPx || heightPx in 1 until thresholdPx
}
