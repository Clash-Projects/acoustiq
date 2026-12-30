package com.clashprojects.acoustiq.online

import org.json.JSONObject
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale

/**
 * Pure JVM parsers and guards for optional artist photo (Deezer) and bio (Wikipedia) lookups.
 */
object ArtistOnlineParsers {

    private val NON_ALNUM = Regex("""[^\p{L}\p{N}\s]+""")
    private val MULTI_SPACE = Regex("""\s+""")
    private val PAREN_SUFFIX = Regex("""\s*\([^)]*\)\s*$""")
    private val FEAT_SPLIT = Regex("""\s+(?:feat\.?|ft\.?|featuring)\s+""", RegexOption.IGNORE_CASE)
    private val SENTENCE_SPLIT = Regex("""(?<=[.!?])\s+""")

    private val MUSIC_KEYWORDS = listOf(
        "singer", "rapper", "band", "musician", "songwriter", "producer",
        "dj", "duo", "hip hop", "hip-hop", "composer", "group",
        "vocalist", "music", "record", "mc ", "disc jockey", "instrumentalist",
    )

    /** Safe filename stem for artist names with punctuation like `KR$NA` or `AC/DC`. */
    fun artistStorageKey(artistKey: String): String {
        val normalized = artistKey.trim().lowercase(Locale.ROOT)
        val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(24)
    }

    /** Returns the primary artist name if a tag contains `feat.` / `ft.` / `featuring`. */
    fun primaryArtistQuery(artistName: String): String =
        artistName.trim().split(FEAT_SPLIT, limit = 2).firstOrNull().orEmpty().trim()

    /**
     * Picks the best Deezer artist photo URL:
     * requires an exact normalized name match and picks the highest `nb_fan`
     * so small duplicate profiles never beat the main artist.
     */
    fun parseDeezerArtistPhoto(jsonBody: String, targetArtist: String): String? {
        val want = normalizeName(targetArtist)
        if (want.isBlank()) return null
        val wantCompact = want.replace(" ", "")

        val root = runCatching { JSONObject(jsonBody) }.getOrNull() ?: return null
        val data = root.optJSONArray("data") ?: return null

        var bestUrl: String? = null
        var bestFans = -1L
        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val name = item.optString("name")
            val norm = normalizeName(name)
            if (norm != want && norm.replace(" ", "") != wantCompact) continue

            val url = item.optString("picture_xl")
                .ifBlank { item.optString("picture_big") }
                .ifBlank { item.optString("picture_medium") }
                .trim()
            if (isBlankOrPlaceholderArtistImage(url)) continue

            val fans = item.optLong("nb_fan", 0L)
            if (fans > bestFans) {
                bestFans = fans
                bestUrl = url
            }
        }
        return bestUrl
    }

    /**
     * Accepts a Wikipedia REST summary only when it is a standard article,
     * its base title matches [targetArtist], and its description/opening mentions music.
     */
    fun parseWikipediaArtistBio(jsonBody: String, targetArtist: String): String? {
        val want = normalizeName(targetArtist)
        if (want.isBlank()) return null
        val wantCompact = want.replace(" ", "")

        val root = runCatching { JSONObject(jsonBody) }.getOrNull() ?: return null
        if (!root.optString("type").equals("standard", ignoreCase = true)) return null

        val rawTitle = root.optString("title").trim()
        val baseTitle = rawTitle.replace(PAREN_SUFFIX, "").trim()
        val normTitle = normalizeName(baseTitle)
        if (normTitle != want && normTitle.replace(" ", "") != wantCompact) return null

        val description = root.optString("description").trim()
        val extract = root.optString("extract").replace(MULTI_SPACE, " ").trim()
        if (extract.isBlank()) return null

        val probeText = "${description.lowercase(Locale.ROOT)} ${extract.take(220).lowercase(Locale.ROOT)}"
        if (MUSIC_KEYWORDS.none { probeText.contains(it) }) return null

        return trimBio(extract)
    }

    private fun trimBio(extract: String, maxChars: Int = 420): String {
        val sentences = extract.split(SENTENCE_SPLIT).filter { it.isNotBlank() }
        if (sentences.isEmpty()) return extract.take(maxChars).trim()
        val out = StringBuilder()
        for (sentence in sentences.take(2)) {
            val candidate = if (out.isEmpty()) sentence else "$out $sentence"
            if (out.isNotEmpty() && candidate.length > maxChars) break
            out.clear()
            out.append(candidate)
        }
        val text = out.toString().trim()
        return if (text.length <= maxChars) text else text.take(maxChars - 1).trimEnd() + "\u2026"
    }

    private fun isBlankOrPlaceholderArtistImage(url: String): Boolean {
        if (!url.startsWith("https://")) return true
        val lower = url.lowercase(Locale.ROOT)
        // Deezer returns `artist//` or an empty MD5 hash when an artist has no uploaded photo.
        return lower.contains("/artist//") || lower.contains("d41d8cd98f00b204e9800998ecf8427e")
    }

    internal fun normalizeName(raw: String): String {
        val stripped = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .lowercase(Locale.ROOT)
        return stripped
            .replace('$', 's')
            .replace(NON_ALNUM, " ")
            .replace(MULTI_SPACE, " ")
            .trim()
    }
}
