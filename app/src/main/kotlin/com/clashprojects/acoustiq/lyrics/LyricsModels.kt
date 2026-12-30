package com.clashprojects.acoustiq.lyrics

enum class LyricsSource(val label: String) {
    CUSTOM_LOCAL("Custom file"),
    ONLINE_SELECTED("Online"),
    SIDECAR_LRC("LRC Sidecar"),
    SIDECAR_SRT("SRT Subtitles"),
    SIDECAR_TTML("TTML Timed Text"),
    EMBEDDED_FLAC("Embedded FLAC"),
    EMBEDDED_ID3("Embedded ID3"),
    EMBEDDED_MP4("Embedded M4A"),
    EMBEDDED_OGG("Embedded Ogg"),
    EMBEDDED_MKV("Embedded Matroska"),
    ONLINE_FETCHED("Online (auto-fetched)"),
    NONE("No Lyrics"),
}

enum class LyricsFormatHint {
    AUTO,
    LRC,
    SRT,
    TTML,
}

enum class LyricSpeakerRole {
    PRIMARY,
    SECONDARY,
    GROUP,
    BACKGROUND,
}

data class LyricWord(
    val text: String,
    val startMs: Long,
    val endMs: Long,
)

data class LyricLine(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val words: List<LyricWord> = emptyList(),
    val speaker: LyricSpeakerRole = LyricSpeakerRole.PRIMARY,
    val translation: String? = null,
    val hasKnownEnd: Boolean = false,
)

data class LyricsInterlude(
    val afterLineIndex: Int,
    val startMs: Long,
    val endMs: Long,
)

sealed interface LyricsDocument {
    val source: LyricsSource
    val sourceLabel: String

    data class Synced(
        val lines: List<LyricLine>,
        override val source: LyricsSource,
        override val sourceLabel: String = source.label,
    ) : LyricsDocument {
        val interludes: List<LyricsInterlude> by lazy {
            buildList {
                val first = lines.firstOrNull() ?: return@buildList
                if (first.startMs >= 3_200L) {
                    add(LyricsInterlude(afterLineIndex = -1, startMs = 0L, endMs = first.startMs))
                }
                var maxEndSoFar = 0L
                for (i in 0 until lines.lastIndex) {
                    val line = lines[i]
                    val thisEnd = line.endMs.coerceAtLeast(line.startMs)
                    if (thisEnd > maxEndSoFar) maxEndSoFar = thisEnd
                    // Only insert mid-track interlude dots when the line knows when singing stopped
                    // (word timing, TTML/SRT end, or explicit blank LRC marker). Line-synced LRC slots
                    // must hold the active line rather than guessing mid-phrase instrumental breaks.
                    if (!line.hasKnownEnd) continue
                    val gapStart = maxEndSoFar
                    val gapEnd = lines[i + 1].startMs
                    if (gapEnd - gapStart >= 4_000L) {
                        add(LyricsInterlude(afterLineIndex = i, startMs = gapStart, endMs = gapEnd))
                    }
                }
            }
        }

        fun interludeAt(positionMs: Long): LyricsInterlude? =
            interludes.firstOrNull { positionMs >= it.startMs && positionMs < it.endMs }

        /**
         * Returns the active line index for [positionMs] using binary search,
         * or `-1` before the first timestamped line begins.
         */
        fun activeLineIndexAt(positionMs: Long): Int {
            if (lines.isEmpty()) return -1
            if (positionMs < lines.first().startMs) return -1
            var lo = 0
            var hi = lines.lastIndex
            var best = 0
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                if (lines[mid].startMs <= positionMs) {
                    best = mid
                    lo = mid + 1
                } else {
                    hi = mid - 1
                }
            }
            return best
        }

        /**
         * Returns true when [lineIndex] is actively being sung at [positionMs],
         * supporting overlapping duet / backing-vocal spans without prematurely dimming.
         */
        fun isLineActivelySungAt(lineIndex: Int, positionMs: Long): Boolean {
            val line = lines.getOrNull(lineIndex) ?: return false
            if (positionMs < line.startMs) return false
            return positionMs < line.endMs
        }
    }

    data class Unsynced(
        val lines: List<String>,
        override val source: LyricsSource,
        override val sourceLabel: String = source.label,
    ) : LyricsDocument

    data object Empty : LyricsDocument {
        override val source: LyricsSource = LyricsSource.NONE
        override val sourceLabel: String = LyricsSource.NONE.label
    }
}
