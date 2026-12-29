package com.clashprojects.acoustiq.online

/**
 * Pure helper that strips format, audit, and video noise from outgoing search queries only.
 * Never alters the track title or artist shown inside the user's library.
 */
object OnlineQueryCleaner {

    data class SearchQuery(
        val title: String,
        val artist: String,
    )

    private val JUNK_BRACKET_KEYWORDS = listOf(
        "upsample", "upscale", "upscaled", "transcode", "fake", "test",
        "flac", "mp3", "wav", "alac", "aiff", "dsd", "dsf", "dff", "opus", "ogg", "m4a", "aac",
        "16-bit", "24-bit", "32-bit", "16bit", "24bit", "32bit", "hi-res", "hires", "lossless",
        "320kbps", "320k", "256kbps", "192kbps", "128kbps", "kbps", "khz", "hq", "hd", "4k", "8d",
        "official video", "official audio", "official music video", "lyric video", "lyrics video",
        "visualizer", "music video", "audio", "lyrics", "video",
        "explicit", "clean", "remaster", "remastered", "bonus track", "deluxe", "edition", "rip",
    )

    private val BRACKET_GROUP = Regex("""\s*[\[(]([^)\]]+)[\])]""")
    private val FEAT_TAIL = Regex("""\s+(?:feat\.?|ft\.?|featuring)\s+.+$""", RegexOption.IGNORE_CASE)
    private val MULTI_SPACE = Regex("""\s+""")

    /**
     * Returns up to two clean search candidates:
     * 1. Known junk brackets stripped (keeps meaningful subtitles like "(Acoustic)").
     * 2. Fallback with ALL brackets and `feat.` tails stripped.
     */
    fun buildCandidates(rawTitle: String, rawArtist: String): List<SearchQuery> {
        val baseTitle = rawTitle.trim()
        val baseArtist = rawArtist.trim()
        if (baseTitle.isEmpty()) return emptyList()

        val firstTitle = stripKnownJunkBrackets(baseTitle)
        val firstArtist = stripKnownJunkBrackets(baseArtist)

        val fallbackTitle = stripAllBrackets(baseTitle)
        val fallbackArtist = stripFeatTail(stripAllBrackets(baseArtist))

        return buildList {
            if (firstTitle.isNotEmpty()) add(SearchQuery(firstTitle, firstArtist))
            if (fallbackTitle.isNotEmpty()) {
                val fallback = SearchQuery(fallbackTitle, fallbackArtist)
                if (none { it.title.equals(fallback.title, true) && it.artist.equals(fallback.artist, true) }) {
                    add(fallback)
                }
            }
            if (isEmpty()) add(SearchQuery(baseTitle, baseArtist))
        }
    }

    fun stripKnownJunkBrackets(input: String): String {
        val cleaned = BRACKET_GROUP.replace(input) { match ->
            val inside = match.groupValues[1].lowercase()
            if (JUNK_BRACKET_KEYWORDS.any { inside.contains(it) }) "" else match.value
        }
        return normalizeSpaces(cleaned)
    }

    fun stripAllBrackets(input: String): String =
        normalizeSpaces(BRACKET_GROUP.replace(input, ""))

    fun stripFeatTail(input: String): String =
        normalizeSpaces(FEAT_TAIL.replace(input, ""))

    private fun normalizeSpaces(value: String): String =
        MULTI_SPACE.replace(value, " ").trim().trim('-', '—', '–', ' ')
}
