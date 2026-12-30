package com.clashprojects.acoustiq.online

enum class CoverOrigin {
    CUSTOM,
    ONLINE_SELECTED,
    EMBEDDED,
    FOLDER,
    ONLINE_FETCHED,
    NONE,
}

enum class LyricsOrigin {
    CUSTOM,
    ONLINE_SELECTED,
    SIDECAR,
    EMBEDDED,
    ONLINE_FETCHED,
    NONE,
}

/**
 * Pure priority rules shared by cover/lyrics loaders and JVM unit tests.
 * Covers: User override (Custom / Online selected) > Embedded > Folder > Auto-fetched.
 * Lyrics: User override (Custom / Online selected) > Sidecar > Embedded > Auto-fetched.
 */
object MediaPriority {
    fun resolveCoverOrigin(
        hasCustom: Boolean,
        hasOnlineSelected: Boolean = false,
        hasEmbedded: Boolean,
        hasFolder: Boolean,
        hasOnlineFetched: Boolean,
    ): CoverOrigin = when {
        hasCustom -> CoverOrigin.CUSTOM
        hasOnlineSelected -> CoverOrigin.ONLINE_SELECTED
        hasEmbedded -> CoverOrigin.EMBEDDED
        hasFolder -> CoverOrigin.FOLDER
        hasOnlineFetched -> CoverOrigin.ONLINE_FETCHED
        else -> CoverOrigin.NONE
    }

    fun resolveLyricsOrigin(
        hasCustom: Boolean,
        hasOnlineSelected: Boolean = false,
        hasSidecar: Boolean,
        hasEmbedded: Boolean,
        hasOnlineFetched: Boolean,
        preferOnlineOverFile: Boolean = false,
    ): LyricsOrigin = when {
        hasCustom -> LyricsOrigin.CUSTOM
        hasOnlineSelected -> LyricsOrigin.ONLINE_SELECTED
        preferOnlineOverFile && hasOnlineFetched -> LyricsOrigin.ONLINE_FETCHED
        hasSidecar -> LyricsOrigin.SIDECAR
        hasEmbedded -> LyricsOrigin.EMBEDDED
        hasOnlineFetched -> LyricsOrigin.ONLINE_FETCHED
        else -> LyricsOrigin.NONE
    }

    fun isLowResCover(widthPx: Int, heightPx: Int, thresholdPx: Int = 500): Boolean =
        widthPx in 1 until thresholdPx || heightPx in 1 until thresholdPx
}
