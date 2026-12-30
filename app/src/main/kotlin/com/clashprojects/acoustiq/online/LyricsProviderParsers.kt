package com.clashprojects.acoustiq.online

import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure Kotlin parsers for YouLyPlus (LyricsPlus v2 JSON) and BetterLyrics (TTML-in-JSON).
 * Converts YouLyPlus syllable arrays into Enhanced LRC and passes BetterLyrics TTML through cleanly.
 */
object LyricsProviderParsers {

    private val TTML_SPAN_BEGIN = Regex("""<span\b[^>]*\bbegin=""", RegexOption.IGNORE_CASE)

    /**
     * Parses `GET /v2/lyrics/get` JSON (`type`, `lyrics[]` with `time`, `duration`, `text`,
     * optional `syllabus[]` word/syllable timings, and optional `element.isBackground` / `singer`).
     */
    fun parseYouLyPlusResponse(
        jsonBody: String,
        targetTitle: String,
        targetArtist: String,
        targetDurationMs: Long,
    ): OnlineLyricsMatch? {
        val root = runCatching { JSONObject(jsonBody.trim()) }.getOrNull() ?: return null
        if (root.has("error") && !root.isNull("error")) return null
        val lyricsArray = root.optJSONArray("lyrics") ?: return null
        if (lyricsArray.length() == 0) return null

        val typeRaw = root.optString("type").lowercase()
        val isUnsynced = typeRaw == "unsynced" || typeRaw == "plain"
        val converted = convertYouLyPlusLines(lyricsArray, isUnsynced = isUnsynced) ?: return null

        val syncKind = when {
            isUnsynced -> LyricsSyncKind.PLAIN
            converted.hasSyllables || typeRaw == "word" -> LyricsSyncKind.WORD
            else -> LyricsSyncKind.LINE
        }
        val durationSec = if (targetDurationMs > 0L) targetDurationMs / 1000.0 else null

        return OnlineLyricsMatch(
            text = converted.text,
            synced = syncKind != LyricsSyncKind.PLAIN,
            // YouLyPlus validates duration server-side when requested with `duration` and omits track duration in JSON.
            deltaSeconds = if (durationSec != null && syncKind != LyricsSyncKind.PLAIN) 0.0 else null,
            trackName = targetTitle,
            artistName = targetArtist,
            durationSec = durationSec,
            syncKind = syncKind,
        )
    }

    /**
     * Parses `GET /getLyrics` JSON returning `{ "ttml": "<tt ...>...</tt>" }`.
     * Preserves native TTML so `LyricsParser` handles `<p>`, `<span>`, `x-bg`, and `v2` accurately.
     */
    fun parseBetterLyricsResponse(
        jsonBody: String,
        targetTitle: String,
        targetArtist: String,
        targetDurationMs: Long,
    ): OnlineLyricsMatch? {
        val root = runCatching { JSONObject(jsonBody.trim()) }.getOrNull() ?: return null
        val ttml = if (root.has("ttml") && !root.isNull("ttml")) root.optString("ttml").trim() else ""
        if (ttml.isEmpty() || !ttml.contains("<p", ignoreCase = true)) return null

        val isWord = ttml.contains("timing=\"Word\"", ignoreCase = true) ||
            TTML_SPAN_BEGIN.containsMatchIn(ttml)
        val syncKind = if (isWord) LyricsSyncKind.WORD else LyricsSyncKind.LINE
        val durationSec = if (targetDurationMs > 0L) targetDurationMs / 1000.0 else null

        return OnlineLyricsMatch(
            text = ttml,
            synced = true,
            deltaSeconds = if (durationSec != null) 0.0 else null,
            trackName = targetTitle,
            artistName = targetArtist,
            durationSec = durationSec,
            syncKind = syncKind,
        )
    }

    private data class ConvertedResult(val text: String, val hasSyllables: Boolean)

    private fun convertYouLyPlusLines(lines: JSONArray, isUnsynced: Boolean): ConvertedResult? {
        val out = mutableListOf<String>()
        var anySyllables = false

        for (i in 0 until lines.length()) {
            val item = lines.optJSONObject(i) ?: continue
            val fallbackText = item.optString("text").trim()
            val startMs = item.optLong("time", -1L)
            val durMs = item.optLong("duration", 0L).coerceAtLeast(0L)
            val lineEndMs = if (startMs >= 0L && durMs > 0L) startMs + durMs else null

            if (isUnsynced || startMs < 0L) {
                if (fallbackText.isNotEmpty()) out += fallbackText
                continue
            }

            val element = item.optJSONObject("element")
            val isBg = item.optBoolean("isBackground", false) ||
                item.optBoolean("isBg", false) ||
                element?.optBoolean("isBackground", false) == true ||
                element?.optBoolean("isBg", false) == true
            val isV2 = element?.optString("singer").equals("v2", ignoreCase = true)

            // Live YouLyPlus v2 uses `syllabus`; also accept `syllables` for schema variants.
            val syllabus = item.optJSONArray("syllabus") ?: item.optJSONArray("syllables")
            val body = if (syllabus != null && syllabus.length() > 0) {
                val built = buildSyllabusBody(syllabus, startMs, lineEndMs)
                if (built != null) {
                    anySyllables = true
                    built
                } else {
                    fallbackText
                }
            } else {
                fallbackText
            }
            if (body.isBlank()) continue

            val tag = OnlineLookupParsers.formatLrcTimestamp(startMs)
            out += when {
                isBg -> "$tag[bg:$body]"
                isV2 -> "${tag}v2:$body"
                else -> "$tag$body"
            }
        }

        if (out.isEmpty()) return null
        return ConvertedResult(text = out.joinToString("\n"), hasSyllables = anySyllables)
    }

    private fun buildSyllabusBody(
        syllabus: JSONArray,
        lineStartMs: Long,
        lineEndMs: Long?,
    ): String? {
        data class Token(val text: String, val startMs: Long, val endMs: Long?)
        val tokens = mutableListOf<Token>()
        for (i in 0 until syllabus.length()) {
            val s = syllabus.optJSONObject(i) ?: continue
            val rawText = if (s.has("text") && !s.isNull("text")) s.optString("text") else ""
            if (rawText.isEmpty()) continue
            val start = when {
                s.has("time") && !s.isNull("time") -> s.optLong("time", -1L)
                s.has("startTime") && !s.isNull("startTime") -> s.optLong("startTime", -1L)
                else -> -1L
            }
            if (start < 0L) continue
            val dur = if (s.has("duration") && !s.isNull("duration")) s.optLong("duration", 0L) else 0L
            val explicitEnd = if (s.has("endTime") && !s.isNull("endTime")) s.optLong("endTime", -1L) else -1L
            val end = when {
                explicitEnd > start -> explicitEnd
                dur > 0L -> start + dur
                else -> null
            }
            tokens += Token(rawText, start.coerceAtLeast(lineStartMs), end)
        }
        if (tokens.isEmpty()) return null

        val sb = StringBuilder()
        var lastEnd = tokens.last().startMs
        for (i in tokens.indices) {
            val cur = tokens[i]
            val next = tokens.getOrNull(i + 1)
            lastEnd = cur.endMs
                ?: next?.startMs?.takeIf { it > cur.startMs }
                ?: lineEndMs?.takeIf { it > cur.startMs }
                ?: (cur.startMs + 350L)
            sb.append(OnlineLookupParsers.formatWordTimestamp(cur.startMs))
            sb.append(cur.text)
        }
        if (lastEnd > tokens.last().startMs) {
            sb.append(OnlineLookupParsers.formatWordTimestamp(lastEnd))
        }
        return sb.toString()
    }
}
