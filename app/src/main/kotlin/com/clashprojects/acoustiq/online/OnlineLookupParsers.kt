package com.clashprojects.acoustiq.online

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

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
)

/**
 * Pure Kotlin JSON parsers for free, key-less cover and lyrics lookups.
 */
object OnlineLookupParsers {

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

    fun parseLrclibResponse(
        jsonBody: String,
        targetDurationMs: Long,
        maxDurationDeltaSec: Double = 6.0,
    ): OnlineLyricsMatch? {
        return parseAllLrclibResponses(
            jsonBody = jsonBody,
            targetDurationMs = targetDurationMs,
            maxDurationDeltaSec = maxDurationDeltaSec,
        ).firstOrNull()
    }

    /** Returns every matching lyrics candidate, sorted synced-first then closest duration. */
    fun parseAllLrclibResponses(
        jsonBody: String,
        targetDurationMs: Long,
        maxDurationDeltaSec: Double? = null,
    ): List<OnlineLyricsMatch> {
        val trimmed = jsonBody.trim()
        if (trimmed.isEmpty()) return emptyList()
        val targetSec = if (targetDurationMs > 0L) targetDurationMs / 1000.0 else null

        val rawItems = if (trimmed.startsWith("{")) {
            val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return emptyList()
            listOfNotNull(extractLrclibItem(obj, targetSec, maxDurationDeltaSec))
        } else {
            val array = runCatching { JSONArray(trimmed) }.getOrNull() ?: return emptyList()
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    extractLrclibItem(obj, targetSec, maxDurationDeltaSec)?.let { add(it) }
                }
            }
        }

        return rawItems
            .distinctBy { it.text.hashCode() to it.synced }
            .sortedWith(
                compareByDescending<OnlineLyricsMatch> { it.synced }
                    .thenBy { it.deltaSeconds ?: Double.MAX_VALUE },
            )
    }

    /**
     * Marks row #0 as "Best match" only when multiple candidates exist and the top hit
     * closely matches the track duration (within 3 seconds).
     */
    fun isBestLyricsMatch(
        results: List<OnlineLyricsMatch>,
        index: Int,
        targetDurationMs: Long,
        maxDeltaSec: Double = 3.0,
    ): Boolean {
        if (results.size < 2 || index != 0 || targetDurationMs <= 0L) return false
        val delta = results[0].deltaSeconds ?: return false
        return delta <= maxDeltaSec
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
    ): OnlineLyricsMatch? {
        if (obj.optBoolean("instrumental", false)) return null
        val synced = obj.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
        val plain = obj.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
        val text = synced ?: plain ?: return null
        val duration = if (obj.has("duration") && !obj.isNull("duration")) obj.optDouble("duration", -1.0) else -1.0
        val validDuration = duration.takeIf { it > 0.0 }
        val delta = if (targetSec != null && validDuration != null) abs(validDuration - targetSec) else null
        if (maxDeltaSec != null && delta != null && delta > maxDeltaSec) return null
        return OnlineLyricsMatch(
            text = text.trim(),
            synced = synced != null,
            deltaSeconds = delta,
            trackName = obj.optString("trackName").takeUnless { it == "null" }.orEmpty(),
            artistName = obj.optString("artistName").takeUnless { it == "null" }.orEmpty(),
            albumName = obj.optString("albumName").takeUnless { it == "null" }.orEmpty(),
            durationSec = validDuration,
        )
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
        val ca = normalize(candArtist)
        val cal = normalize(candAlbum)
        val tt = normalize(targetTitle)
        val ta = normalize(targetArtist)
        val tal = normalize(targetAlbum)

        var score = 0
        if (ta.isNotEmpty() && ca.isNotEmpty()) {
            score += when {
                ca == ta -> 40
                ca.contains(ta) || ta.contains(ca) -> 24
                else -> -25
            }
        }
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
