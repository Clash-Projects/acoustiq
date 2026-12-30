package com.clashprojects.acoustiq.online

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

enum class LyricsSyncKind(val label: String, val rank: Int) {
    WORD("Word-synced", 2),
    LINE("Line-synced", 1),
    PLAIN("Plain text", 0),
}

data class OnlineCoverMatch(
    val imageUrl: String,
    val widthPx: Int,
    val heightPx: Int,
    val matchedTitle: String = "",
    val matchedArtist: String = "",
    val matchedAlbum: String = "",
    val matchedAlbumArtist: String = "",
    val matchedGenre: String = "",
    val matchedYear: Int = 0,
    val matchedTrackNumber: Int = 0,
)

data class OnlineLyricsMatch(
    val text: String,
    val synced: Boolean,
    val deltaSeconds: Double?,
    val trackName: String = "",
    val artistName: String = "",
    val albumName: String = "",
    val durationSec: Double? = null,
    val syncKind: LyricsSyncKind = if (synced) LyricsSyncKind.LINE else LyricsSyncKind.PLAIN,
)

/**
 * Pure Kotlin JSON parsers and rankers for free, key-less cover and lyrics lookups.
 */
object OnlineLookupParsers {

    private val MESSY_TITLE_MARKERS = listOf(
        "official video", "official audio", "official music video",
        "lyric video", "lyrics video", "music video", "visualizer",
        "128k", "128kbps", "192k", "192kbps", "256k", "320k", "320kbps",
        "upsample", "upscale", "upscaled",
        "cover", "karaoke", "tribute", "instrumental",
        "nightcore", "slowed", "reverb", "sped up", "8d audio",
    )

    private val VERSION_VARIANT_MARKERS = listOf(
        "feat.", "feat ", "ft.", "ft ", "featuring",
        "remix", "acoustic", "live", "demo", "radio edit", "sped up", "slowed",
    )

    private val ENHANCED_WORD_TAG = Regex("""<\d{1,3}[.:]\d{2}(?:[.:]\d{1,3})?>""")
    private val ANY_LRC_TAG = Regex("""\[\d{1,3}[.:]\d{2}(?:[.:]\d{1,3})?]|<\d{1,3}[.:]\d{2}(?:[.:]\d{1,3})?>""")
    private val BG_PREFIX = Regex("""^\[bg:(.*)]$""", RegexOption.IGNORE_CASE)

    fun parseItunesCoverResponse(
        jsonBody: String,
        targetTitle: String,
        targetArtist: String,
        targetAlbum: String,
    ): OnlineCoverMatch? {
        val root = runCatching { JSONObject(jsonBody) }.getOrNull() ?: return null
        val results = root.optJSONArray("results") ?: return null
        var best: Pair<Int, OnlineCoverMatch>? = null
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            val rawUrl = item.optString("artworkUrl100").ifBlank { item.optString("artworkUrl60") }
            if (rawUrl.isBlank()) continue
            val highResUrl = upgradeItunesArtworkUrl(rawUrl)
            val title = item.optString("trackName")
            val artist = item.optString("artistName")
            val album = item.optString("collectionName")
            val albumArtist = item.optString("collectionArtistName").ifBlank { artist }
            val genre = item.optString("primaryGenreName")
            val releaseDate = item.optString("releaseDate")
            val year = parseLeadingYear(releaseDate)
            val trackNo = item.optInt("trackNumber", 0).coerceAtLeast(0)

            val score = scoreMatch(
                candTitle = title,
                candArtist = artist,
                candAlbum = album,
                targetTitle = targetTitle,
                targetArtist = targetArtist,
                targetAlbum = targetAlbum,
            )
            if (score <= 0) continue
            val candidate = OnlineCoverMatch(
                imageUrl = highResUrl,
                widthPx = 1000,
                heightPx = 1000,
                matchedTitle = title,
                matchedArtist = artist,
                matchedAlbum = album,
                matchedAlbumArtist = albumArtist,
                matchedGenre = genre,
                matchedYear = year,
                matchedTrackNumber = trackNo,
            )
            if (best == null || score > best.first) best = score to candidate
        }
        return best?.second
    }

    fun parseDeezerCoverResponse(
        jsonBody: String,
        targetTitle: String,
        targetArtist: String,
        targetAlbum: String,
    ): OnlineCoverMatch? {
        val root = runCatching { JSONObject(jsonBody) }.getOrNull() ?: return null
        val data = root.optJSONArray("data") ?: return null
        var best: Pair<Int, OnlineCoverMatch>? = null
        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val albumObj = item.optJSONObject("album")
            val artistObj = item.optJSONObject("artist")
            val imageUrl = albumObj?.optString("cover_xl").orEmpty()
                .ifBlank { albumObj?.optString("cover_big").orEmpty() }
                .ifBlank { albumObj?.optString("cover_medium").orEmpty() }
            if (imageUrl.isBlank()) continue
            val dim = when {
                albumObj?.optString("cover_xl").orEmpty().isNotBlank() -> 1000
                albumObj?.optString("cover_big").orEmpty().isNotBlank() -> 500
                else -> 250
            }
            val title = item.optString("title")
            val artist = artistObj?.optString("name").orEmpty()
            val album = albumObj?.optString("title").orEmpty()
            val score = scoreMatch(
                candTitle = title,
                candArtist = artist,
                candAlbum = album,
                targetTitle = targetTitle,
                targetArtist = targetArtist,
                targetAlbum = targetAlbum,
            )
            if (score <= 0) continue
            val candidate = OnlineCoverMatch(
                imageUrl = imageUrl,
                widthPx = dim,
                heightPx = dim,
                matchedTitle = title,
                matchedArtist = artist,
                matchedAlbum = album,
                matchedAlbumArtist = artist,
            )
            if (best == null || score > best.first) best = score to candidate
        }
        return best?.second
    }

    /**
     * Parses structured JSON returned by `GET /v1/lyrics`, converting `lines` / `words` / `isBg`
     * into Enhanced LRC (`[mm:ss.xx]<mm:ss.xx>word`, with `[bg:...]` when `isBg == true`).
     */
    fun parseWordSyncedApiResponse(
        jsonBody: String,
        targetTitle: String,
        targetArtist: String,
        targetDurationMs: Long,
        maxDurationDeltaSec: Double? = 6.0,
    ): OnlineLyricsMatch? {
        val root = runCatching { JSONObject(jsonBody.trim()) }.getOrNull() ?: return null
        if (root.optBoolean("instrumental", false)) return null

        val trackName = optNonBlank(root, "title") ?: optNonBlank(root, "trackName") ?: ""
        val artistName = optNonBlank(root, "artist") ?: optNonBlank(root, "artistName") ?: ""
        val albumName = optNonBlank(root, "album") ?: optNonBlank(root, "albumName") ?: ""

        if (isMessyCandidate(trackName, targetTitle)) return null
        if (targetArtist.isNotBlank() && artistName.isNotBlank() && scoreArtist(artistName, targetArtist) < 0) {
            return null
        }

        val durationSec = extractDurationSeconds(root)
        val targetSec = if (targetDurationMs > 0L) targetDurationMs / 1000.0 else null
        val delta = if (targetSec != null && durationSec != null) abs(durationSec - targetSec) else null
        if (maxDurationDeltaSec != null && delta != null && delta > maxDurationDeltaSec) return null

        val linesArray = root.optJSONArray("lines")
        if (linesArray != null && linesArray.length() > 0) {
            val converted = convertStructuredLinesToEnhancedLrc(linesArray)
            if (converted != null) {
                return OnlineLyricsMatch(
                    text = converted.text,
                    synced = true,
                    deltaSeconds = delta,
                    trackName = trackName,
                    artistName = artistName,
                    albumName = albumName,
                    durationSec = durationSec,
                    syncKind = if (converted.hasWordTimings) LyricsSyncKind.WORD else LyricsSyncKind.LINE,
                )
            }
        }

        // Fall back to pre-rendered LRC or plain fields if structured lines are absent.
        val synced = optNonBlank(root, "syncedLyrics")
        if (synced != null) {
            val kind = if (ENHANCED_WORD_TAG.containsMatchIn(synced)) LyricsSyncKind.WORD else LyricsSyncKind.LINE
            return OnlineLyricsMatch(
                text = synced,
                synced = true,
                deltaSeconds = delta,
                trackName = trackName,
                artistName = artistName,
                albumName = albumName,
                durationSec = durationSec,
                syncKind = kind,
            )
        }
        val plain = optNonBlank(root, "plainLyrics") ?: return null
        return OnlineLyricsMatch(
            text = plain,
            synced = false,
            deltaSeconds = delta,
            trackName = trackName,
            artistName = artistName,
            albumName = albumName,
            durationSec = durationSec,
            syncKind = LyricsSyncKind.PLAIN,
        )
    }

    private data class ConvertedLrc(val text: String, val hasWordTimings: Boolean)

    private fun convertStructuredLinesToEnhancedLrc(lines: JSONArray): ConvertedLrc? {
        val out = mutableListOf<String>()
        var anyWords = false

        for (i in 0 until lines.length()) {
            val lineObj = lines.optJSONObject(i) ?: continue
            val lineStart = lineObj.optLong("start", -1L).takeIf { it >= 0L } ?: continue
            val lineEnd = lineObj.optLong("end", -1L).takeIf { it > lineStart }
            val isBg = lineObj.optBoolean("isBg", false)
            val fallbackText = optNonBlank(lineObj, "text").orEmpty()
            val wordsArr = lineObj.optJSONArray("words")

            val body = if (wordsArr != null && wordsArr.length() > 0) {
                val wordLrc = buildWordLrcBody(wordsArr, lineStart, lineEnd)
                if (wordLrc != null) {
                    anyWords = true
                    wordLrc
                } else {
                    fallbackText
                }
            } else {
                fallbackText
            }

            if (body.isBlank()) continue
            val lineTag = formatLrcTimestamp(lineStart)
            out += if (isBg) "$lineTag[bg:$body]" else "$lineTag$body"
        }

        if (out.isEmpty()) return null
        return ConvertedLrc(text = out.joinToString("\n"), hasWordTimings = anyWords)
    }

    private fun buildWordLrcBody(
        words: JSONArray,
        lineStartMs: Long,
        lineEndMs: Long?,
    ): String? {
        data class RawWord(val text: String, val startMs: Long, val endMs: Long?)
        val parsed = mutableListOf<RawWord>()
        for (i in 0 until words.length()) {
            val w = words.optJSONObject(i) ?: continue
            val rawText = if (w.has("text") && !w.isNull("text")) w.optString("text") else ""
            if (rawText.isEmpty()) continue
            val start = w.optLong("start", -1L).takeIf { it >= 0L } ?: continue
            val end = if (w.has("end") && !w.isNull("end")) w.optLong("end", -1L).takeIf { it > start } else null
            parsed += RawWord(text = rawText, startMs = start.coerceAtLeast(lineStartMs), endMs = end)
        }
        if (parsed.isEmpty()) return null

        val sb = StringBuilder()
        var lastEndMs = parsed.last().startMs
        for (i in parsed.indices) {
            val cur = parsed[i]
            val next = parsed.getOrNull(i + 1)
            val inferredEnd = cur.endMs
                ?: next?.startMs?.takeIf { it > cur.startMs }
                ?: lineEndMs?.takeIf { it > cur.startMs }
                ?: (cur.startMs + 400L)
            lastEndMs = inferredEnd

            sb.append(formatWordTimestamp(cur.startMs))
            sb.append(cur.text)
            if (next != null && !cur.text.last().isWhitespace() && !next.text.first().isWhitespace()) {
                sb.append(' ')
            }
        }
        if (lastEndMs > parsed.last().startMs) {
            // Trailing empty tag gives LyricsParser the exact endMs of the final word.
            sb.append(formatWordTimestamp(lastEndMs))
        }
        return sb.toString()
    }

    fun parseLrclibResponse(
        jsonBody: String,
        targetDurationMs: Long,
        maxDurationDeltaSec: Double = 6.0,
        targetTitle: String = "",
    ): OnlineLyricsMatch? {
        return parseAllLrclibResponses(
            jsonBody = jsonBody,
            targetDurationMs = targetDurationMs,
            maxDurationDeltaSec = maxDurationDeltaSec,
            targetTitle = targetTitle,
        ).firstOrNull()
    }

    /** Returns every clean matching lyrics candidate, ranked Word > Line > Plain then closest duration. */
    fun parseAllLrclibResponses(
        jsonBody: String,
        targetDurationMs: Long,
        maxDurationDeltaSec: Double? = null,
        targetTitle: String = "",
    ): List<OnlineLyricsMatch> {
        val trimmed = jsonBody.trim()
        if (trimmed.isEmpty()) return emptyList()
        val targetSec = if (targetDurationMs > 0L) targetDurationMs / 1000.0 else null

        val rawItems = if (trimmed.startsWith("{")) {
            val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return emptyList()
            listOfNotNull(extractLrclibItem(obj, targetSec, maxDurationDeltaSec, targetTitle))
        } else {
            val array = runCatching { JSONArray(trimmed) }.getOrNull() ?: return emptyList()
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    extractLrclibItem(obj, targetSec, maxDurationDeltaSec, targetTitle)?.let { add(it) }
                }
            }
        }

        return rankAndDedupeLyrics(rawItems, targetTitle = targetTitle)
    }

    /**
     * Deduplicates matching lyrics (keeping the best match) and ranks by:
     * 1. Accurate duration match first (within 2.5s of track length).
     * 2. No unrequested version/feature mismatch (so solo "Levitating" beats "(feat. DaBaby)").
     * 3. Sync richness inside the same accuracy bucket (Word-synced > Line-synced > Plain text).
     * 4. Closest duration delta as final tiebreaker.
     */
    fun rankAndDedupeLyrics(
        matches: List<OnlineLyricsMatch>,
        targetTitle: String = "",
    ): List<OnlineLyricsMatch> {
        val sorted = matches.sortedWith(
            compareByDescending<OnlineLyricsMatch> { it.deltaSeconds != null && it.deltaSeconds <= EXACT_DURATION_BUCKET_SEC }
                .thenBy { hasUnrequestedVersionMismatch(it.trackName, targetTitle) }
                .thenByDescending { it.syncKind.rank }
                .thenBy { it.deltaSeconds ?: Double.MAX_VALUE },
        )
        val seenKeys = HashSet<String>()
        val result = mutableListOf<OnlineLyricsMatch>()
        for (item in sorted) {
            val contentKey = plainLyricsDedupeKey(item.text)
            if (seenKeys.add(contentKey)) {
                result += item
            }
        }
        return result
    }

    /** True when the candidate carries a feature/version tag (like `(feat. ...)`) missing from [targetTitle]. */
    fun hasUnrequestedVersionMismatch(candidateTitle: String, targetTitle: String): Boolean {
        if (candidateTitle.isBlank() || targetTitle.isBlank()) return false
        val candLow = candidateTitle.lowercase()
        val targetLow = targetTitle.lowercase()
        return VERSION_VARIANT_MARKERS.any { marker ->
            marker in candLow && marker !in targetLow
        }
    }

    /** Rejects covers, karaoke, video rips, and low-bitrate tags unless the target song itself includes them. */
    fun isMessyCandidate(candidateTitle: String, targetTitle: String): Boolean {
        if (candidateTitle.isBlank()) return false
        val candLow = candidateTitle.lowercase()
        val targetLow = targetTitle.lowercase()
        for (marker in MESSY_TITLE_MARKERS) {
            val pattern = Regex("""(?<![a-z0-9])${Regex.escape(marker)}(?![a-z0-9])""")
            if (pattern.containsMatchIn(candLow) && !pattern.containsMatchIn(targetLow)) {
                return true
            }
        }
        return false
    }

    private const val EXACT_DURATION_BUCKET_SEC = 2.5

    /**
     * Marks row #0 as "Best match" only when multiple candidates exist, it is actually synced,
     * and it closely matches the track duration (within 3 seconds).
     */
    fun isBestLyricsMatch(
        results: List<OnlineLyricsMatch>,
        index: Int,
        targetDurationMs: Long,
        maxDeltaSec: Double = 3.0,
    ): Boolean {
        if (results.size < 2 || index != 0 || targetDurationMs <= 0L) return false
        if (!results[0].synced) return false
        val delta = results[0].deltaSeconds ?: return false
        return delta <= maxDeltaSec
    }

    internal fun formatLrcTimestamp(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val totalCs = (safe + 5L) / 10L
        val mm = totalCs / 6000L
        val ss = (totalCs % 6000L) / 100L
        val cs = totalCs % 100L
        return "[%02d:%02d.%02d]".format(mm, ss, cs)
    }

    internal fun formatWordTimestamp(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val totalCs = (safe + 5L) / 10L
        val mm = totalCs / 6000L
        val ss = (totalCs % 6000L) / 100L
        val cs = totalCs % 100L
        return "<%02d:%02d.%02d>".format(mm, ss, cs)
    }

    internal fun upgradeItunesArtworkUrl(rawUrl: String): String =
        rawUrl.replace(Regex("""/\d+x\d+bb\."""), "/1000x1000bb.")

    internal fun parseLeadingYear(raw: String): Int {
        val match = Regex("""^(\d{4})""").find(raw.trim()) ?: return 0
        val y = match.groupValues[1].toIntOrNull() ?: return 0
        return if (y in 1900..2100) y else 0
    }

    private fun extractLrclibItem(
        obj: JSONObject,
        targetSec: Double?,
        maxDeltaSec: Double?,
        targetTitle: String,
    ): OnlineLyricsMatch? {
        if (obj.optBoolean("instrumental", false)) return null
        val trackName = optNonBlank(obj, "trackName") ?: optNonBlank(obj, "title") ?: ""
        if (isMessyCandidate(trackName, targetTitle)) return null

        val synced = optNonBlank(obj, "syncedLyrics")
        val plain = optNonBlank(obj, "plainLyrics")
        val text = synced ?: plain ?: return null
        val durationSec = extractDurationSeconds(obj)
        val delta = if (targetSec != null && durationSec != null) abs(durationSec - targetSec) else null
        if (maxDeltaSec != null && delta != null && delta > maxDeltaSec) return null
        val kind = when {
            synced == null -> LyricsSyncKind.PLAIN
            ENHANCED_WORD_TAG.containsMatchIn(synced) -> LyricsSyncKind.WORD
            else -> LyricsSyncKind.LINE
        }
        return OnlineLyricsMatch(
            text = text.trim(),
            synced = synced != null,
            deltaSeconds = delta,
            trackName = trackName,
            artistName = optNonBlank(obj, "artistName") ?: optNonBlank(obj, "artist") ?: "",
            albumName = optNonBlank(obj, "albumName") ?: optNonBlank(obj, "album") ?: "",
            durationSec = durationSec,
            syncKind = kind,
        )
    }

    private fun extractDurationSeconds(obj: JSONObject): Double? {
        // `/v1/lyrics` takes `duration_ms` in the query string but returns `durationMs` in JSON.
        for (key in listOf("durationMs", "duration_ms")) {
            if (obj.has(key) && !obj.isNull(key)) {
                val ms = obj.optDouble(key, -1.0)
                if (ms > 0.0) return ms / 1000.0
            }
        }
        if (obj.has("duration") && !obj.isNull("duration")) {
            val sec = obj.optDouble("duration", -1.0)
            if (sec > 0.0) return sec
        }
        return null
    }

    private fun plainLyricsDedupeKey(rawText: String): String {
        val strippedLines = rawText.lines().mapNotNull { line ->
            val noTags = ANY_LRC_TAG.replace(line, "").trim()
            val bgUnwrapped = BG_PREFIX.matchEntire(noTags)?.groupValues?.get(1)?.trim() ?: noTags
            bgUnwrapped.lowercase()
                .replace(Regex("""[^a-z0-9\s]"""), "")
                .replace(Regex("""\s+"""), " ")
                .trim()
                .takeIf { it.isNotEmpty() }
        }
        return strippedLines.joinToString("|")
    }

    private fun optNonBlank(obj: JSONObject, key: String): String? {
        if (!obj.has(key) || obj.isNull(key)) return null
        return obj.optString(key).takeIf { it.isNotBlank() && it != "null" }
    }

    private fun scoreArtist(candArtist: String, targetArtist: String): Int {
        val ca = normalize(candArtist)
        val ta = normalize(targetArtist)
        if (ca.isEmpty() || ta.isEmpty()) return 0
        return when {
            ca == ta -> 40
            ca.contains(ta) || ta.contains(ca) -> 24
            else -> -25
        }
    }

    private fun scoreMatch(
        candTitle: String,
        candArtist: String,
        candAlbum: String,
        targetTitle: String,
        targetArtist: String,
        targetAlbum: String,
    ): Int {
        val ct = normalize(candTitle)
        val cal = normalize(candAlbum)
        val tt = normalize(targetTitle)
        val tal = normalize(targetAlbum)

        var score = scoreArtist(candArtist, targetArtist)
        if (tt.isNotEmpty() && ct.isNotEmpty()) {
            score += when {
                ct == tt -> 40
                ct.contains(tt) || tt.contains(ct) -> 22
                else -> 0
            }
        }
        if (tal.isNotEmpty() && cal.isNotEmpty()) {
            score += when {
                cal == tal -> 20
                cal.contains(tal) || tal.contains(cal) -> 12
                else -> 0
            }
        }
        return score
    }

    private fun normalize(value: String): String =
        value.lowercase()
            .replace(Regex("""\([^)]*\)|\[[^\]]*]"""), " ")
            .replace(Regex("""[^a-z0-9\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
}
