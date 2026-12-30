package com.clashprojects.acoustiq.lyrics

/**
 * Pure-Kotlin multi-format lyrics parser supporting:
 * - Standard & compressed LRC (`[mm:ss.xx]`, `[mm:ss:xxx]`, `[offset:±ms]`)
 * - Enhanced LRC word-by-word spans (`<mm:ss.xx>word`)
 * - Speaker & background cues (`v1:`, `v2:`, `[bg:...]`) and same-timestamp translations
 * - SRT subtitle cues (`HH:MM:SS,mmm --> HH:MM:SS,mmm`)
 * - TTML XML `<p>` / `<span>` timed text trees (including `begin`/`end`/`dur`)
 * - Plain unsynced lyrics fallback
 */
object LyricsParser {

    private val lrcLineTagRegex = Regex("""\[(\d{1,3})[.:](\d{2})(?:[.:](\d{1,3}))?]""")
    private val lrcWordTagRegex = Regex("""<(\d{1,3})[.:](\d{2})(?:[.:](\d{1,3}))?>""")
    private val lrcOffsetRegex = Regex("""^\[offset:([+-]?\d+)]""", RegexOption.IGNORE_CASE)
    private val lrcMetaTagRegex = Regex("""^\[(ti|ar|al|au|by|re|ve|length|tool|#):.*]$""", RegexOption.IGNORE_CASE)
    private val srtTimeLineRegex = Regex(
        """(\d{1,2}):(\d{2}):(\d{2})[,.](\d{3})\s*-->\s*(\d{1,2}):(\d{2}):(\d{2})[,.](\d{3})""",
    )
    private val htmlTagRegex = Regex("""<[^>]+>""")
    private val ttmlParagraphRegex = Regex(
        """<p\b([^>]*)>(.*?)</p>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )
    private val ttmlSpanRegex = Regex(
        """<span\b([^>]*)>(.*?)</span>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )
    private val attrRegex = Regex("""([a-zA-Z0-9:_-]+)\s*=\s*["']([^"']*)["']""")

    fun parse(
        rawText: String,
        formatHint: LyricsFormatHint = LyricsFormatHint.AUTO,
        source: LyricsSource = LyricsSource.SIDECAR_LRC,
        sourceLabel: String = source.label,
    ): LyricsDocument {
        val cleaned = rawText.trim().removePrefix("\uFEFF")
        if (cleaned.isBlank()) return LyricsDocument.Empty

        val resolvedHint = when (formatHint) {
            LyricsFormatHint.AUTO -> detectFormat(cleaned)
            else -> formatHint
        }

        val parsed = when (resolvedHint) {
            LyricsFormatHint.TTML -> parseTtml(cleaned, source, sourceLabel)
            LyricsFormatHint.SRT -> parseSrt(cleaned, source, sourceLabel)
            LyricsFormatHint.LRC, LyricsFormatHint.AUTO -> parseLrc(cleaned, source, sourceLabel)
        }
        if (parsed != null) return parsed

        val plainLines = sanitizeUnsyncedLines(cleaned)
        return if (plainLines.isEmpty()) {
            LyricsDocument.Empty
        } else {
            LyricsDocument.Unsynced(plainLines, source, sourceLabel)
        }
    }

    private fun sanitizeUnsyncedLines(text: String): List<String> =
        text.lines().mapNotNull { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) return@mapNotNull null
            if (lrcOffsetRegex.matches(trimmed) || lrcMetaTagRegex.matches(trimmed)) {
                return@mapNotNull null
            }
            val withoutTags = lrcWordTagRegex.replace(
                lrcLineTagRegex.replace(trimmed, ""),
                "",
            ).trim()
            val (_, cleanedBody) = extractLrcSpeaker(withoutTags)
            cleanedBody.trim().takeIf { it.isNotEmpty() }
        }

    private fun detectFormat(text: String): LyricsFormatHint {
        val head = text.take(512).lowercase()
        return when {
            "<tt" in head && ("<body" in text.lowercase() || "<p " in text.lowercase()) -> LyricsFormatHint.TTML
            srtTimeLineRegex.containsMatchIn(text.take(1024)) -> LyricsFormatHint.SRT
            else -> LyricsFormatHint.LRC
        }
    }

    private fun parseLrc(
        text: String,
        source: LyricsSource,
        sourceLabel: String,
    ): LyricsDocument.Synced? {
        var offsetMs = 0L
        val rawEntries = mutableListOf<LyricLine>()
        val explicitGapMarkersMs = mutableListOf<Long>()

        for (rawLine in text.lines()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue

            lrcOffsetRegex.find(trimmed)?.let { m ->
                offsetMs = m.groupValues[1].toLongOrNull() ?: 0L
                continue
            }
            if (lrcMetaTagRegex.matches(trimmed)) continue

            val tagMatches = lrcLineTagRegex.findAll(trimmed).toList()
            if (tagMatches.isEmpty()) continue

            val contentPart = trimmed.substring(tagMatches.last().range.last + 1).trim()
            val (rawSpeaker, bodyAfterSpeaker) = extractLrcSpeaker(contentPart)
            val words = parseEnhancedWords(bodyAfterSpeaker, offsetMs)
            val plainText = if (words.isNotEmpty()) {
                words.joinToString("") { it.text }.trim()
            } else {
                lrcWordTagRegex.replace(bodyAfterSpeaker, "").trim()
            }
            val speaker = if (rawSpeaker == LyricSpeakerRole.PRIMARY && isStandaloneParenthesizedVocal(plainText)) {
                LyricSpeakerRole.BACKGROUND
            } else {
                rawSpeaker
            }

            if (plainText.isEmpty() && words.isEmpty()) {
                for (tag in tagMatches) {
                    explicitGapMarkersMs += (parseLrcTimestampMs(tag) - offsetMs).coerceAtLeast(0L)
                }
                continue
            }

            val firstAdjustedMs = (parseLrcTimestampMs(tagMatches.first()) - offsetMs).coerceAtLeast(0L)
            for (tag in tagMatches) {
                val baseMs = parseLrcTimestampMs(tag)
                val adjustedMs = (baseMs - offsetMs).coerceAtLeast(0L)
                val deltaMs = adjustedMs - firstAdjustedMs
                val lineWords = if (words.isNotEmpty()) {
                    if (deltaMs == 0L) {
                        words
                    } else {
                        words.map { w ->
                            w.copy(
                                startMs = (w.startMs + deltaMs).coerceAtLeast(0L),
                                endMs = (w.endMs + deltaMs).coerceAtLeast(0L),
                            )
                        }
                    }
                } else {
                    emptyList()
                }
                rawEntries += LyricLine(
                    startMs = adjustedMs,
                    endMs = adjustedMs,
                    text = plainText,
                    words = lineWords,
                    speaker = speaker,
                    hasKnownEnd = lineWords.isNotEmpty(),
                )
            }
        }

        if (rawEntries.isEmpty()) return null
        // Guard against bogus all-zero LRC files (including 1-line 00:00 stubs)
        if (hasBogusZeroTimings(rawEntries)) return null

        val sorted = rawEntries.sortedBy { it.startMs }.toMutableList()
        for (markerMs in explicitGapMarkersMs) {
            val prevIdx = sorted.indexOfLast { it.startMs < markerMs }
            if (prevIdx >= 0) {
                val nextStart = sorted.getOrNull(prevIdx + 1)?.startMs
                if (nextStart == null || markerMs < nextStart) {
                    val prev = sorted[prevIdx]
                    if (!prev.hasKnownEnd || markerMs < prev.endMs) {
                        sorted[prevIdx] = prev.copy(endMs = markerMs, hasKnownEnd = true)
                    }
                }
            }
        }

        val merged = mergeTranslationsAndComputeEndTimes(sorted)
        return LyricsDocument.Synced(merged, source, sourceLabel)
    }

    /** True when a line is a single balanced parenthesized vocal such as "(Hey, hey, hey)" or "(हाँ)". */
    internal fun isStandaloneParenthesizedVocal(text: String): Boolean {
        val t = text.trim()
        if (t.length < 3) return false
        val open = t.first()
        val close = t.last()
        val validPair = (open == '(' && close == ')') || (open == '（' && close == '）')
        if (!validPair) return false
        var depth = 0
        for (i in t.indices) {
            when (t[i]) {
                '(', '（' -> depth++
                ')', '）' -> {
                    depth--
                    // Reject lines like "(First) lyrics (Second)" that close before the end.
                    if (depth == 0 && i < t.lastIndex) return false
                    if (depth < 0) return false
                }
            }
        }
        return depth == 0 && t.substring(1, t.lastIndex).isNotBlank()
    }

    private fun extractLrcSpeaker(content: String): Pair<LyricSpeakerRole, String> {
        var body = content
        var role = LyricSpeakerRole.PRIMARY
        when {
            body.startsWith("v1:", ignoreCase = true) -> {
                role = LyricSpeakerRole.PRIMARY
                body = body.substring(3).trimStart()
            }
            body.startsWith("v2:", ignoreCase = true) -> {
                role = LyricSpeakerRole.SECONDARY
                body = body.substring(3).trimStart()
            }
            body.startsWith("[bg:", ignoreCase = true) -> {
                role = LyricSpeakerRole.BACKGROUND
                body = body.removePrefix("[bg:").removeSuffix("]").trim()
            }
        }
        return role to body
    }

    private fun parseEnhancedWords(body: String, offsetMs: Long): List<LyricWord> {
        val wordMatches = lrcWordTagRegex.findAll(body).toList()
        if (wordMatches.isEmpty()) return emptyList()

        val result = mutableListOf<LyricWord>()
        for (i in wordMatches.indices) {
            val match = wordMatches[i]
            val startMs = (parseLrcTimestampMs(match) - offsetMs).coerceAtLeast(0L)
            val textStart = match.range.last + 1
            val textEnd = if (i + 1 < wordMatches.size) wordMatches[i + 1].range.first else body.length
            val chunk = body.substring(textStart, textEnd)
            if (chunk.isNotEmpty()) {
                val nextStart = if (i + 1 < wordMatches.size) {
                    (parseLrcTimestampMs(wordMatches[i + 1]) - offsetMs).coerceAtLeast(startMs)
                } else {
                    startMs + 400L
                }
                result += LyricWord(
                    text = chunk,
                    startMs = startMs,
                    endMs = nextStart,
                )
            }
        }
        return result
    }

    private fun parseSrt(
        text: String,
        source: LyricsSource,
        sourceLabel: String,
    ): LyricsDocument.Synced? {
        val blocks = text.split(Regex("""\r?\n\s*\r?\n"""))
        val lines = mutableListOf<LyricLine>()

        for (block in blocks) {
            val blockLines = block.lines().map { it.trimEnd() }.filter { it.isNotBlank() }
            if (blockLines.isEmpty()) continue
            val timeLineIdx = blockLines.indexOfFirst { srtTimeLineRegex.containsMatchIn(it) }
            if (timeLineIdx < 0) continue

            val match = srtTimeLineRegex.find(blockLines[timeLineIdx]) ?: continue
            val startMs = srtMatchToMs(match, 1)
            val endMs = srtMatchToMs(match, 5).coerceAtLeast(startMs)
            val payload = blockLines.drop(timeLineIdx + 1)
                .joinToString("\n") { htmlTagRegex.replace(it, "") }
                .trim()
            if (payload.isNotEmpty()) {
                lines += LyricLine(
                    startMs = startMs,
                    endMs = endMs,
                    text = payload,
                    hasKnownEnd = endMs > startMs,
                )
            }
        }
        if (lines.isEmpty() || hasBogusZeroTimings(lines)) return null
        return LyricsDocument.Synced(lines.sortedBy { it.startMs }, source, sourceLabel)
    }

    private fun parseTtml(
        text: String,
        source: LyricsSource,
        sourceLabel: String,
    ): LyricsDocument.Synced? {
        val entries = mutableListOf<LyricLine>()
        for (match in ttmlParagraphRegex.findAll(text)) {
            val attrs = parseAttributes(match.groupValues[1])
            val innerXml = match.groupValues[2]

            val beginMs = parseTtmlTimeMs(attrs["begin"]) ?: continue
            val explicitEnd = parseTtmlTimeMs(attrs["end"])
                ?: parseTtmlTimeMs(attrs["dur"])?.let { beginMs + it }
            val endMs = explicitEnd ?: (beginMs + 3000L)

            val roleAttr = attrs["ttm:role"] ?: attrs["role"]
            val agentAttr = attrs["ttm:agent"] ?: attrs["agent"]
            val speaker = when {
                roleAttr.equals("x-bg", ignoreCase = true) -> LyricSpeakerRole.BACKGROUND
                agentAttr.equals("v2", ignoreCase = true) -> LyricSpeakerRole.SECONDARY
                agentAttr.equals("v3", ignoreCase = true) -> LyricSpeakerRole.GROUP
                else -> LyricSpeakerRole.PRIMARY
            }

            val words = mutableListOf<LyricWord>()
            for (span in ttmlSpanRegex.findAll(innerXml)) {
                val spanAttrs = parseAttributes(span.groupValues[1])
                val wStart = parseTtmlTimeMs(spanAttrs["begin"]) ?: continue
                val wEnd = parseTtmlTimeMs(spanAttrs["end"])
                    ?: parseTtmlTimeMs(spanAttrs["dur"])?.let { wStart + it }
                    ?: endMs
                val wText = decodeXmlEntities(htmlTagRegex.replace(span.groupValues[2], ""))
                if (wText.isNotEmpty()) {
                    words += LyricWord(text = wText, startMs = wStart, endMs = wEnd.coerceAtLeast(wStart))
                }
            }

            val plainText = decodeXmlEntities(
                htmlTagRegex.replace(innerXml.replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n"), ""),
            ).trim()
            if (plainText.isNotEmpty()) {
                entries += LyricLine(
                    startMs = beginMs,
                    endMs = endMs.coerceAtLeast(beginMs),
                    text = plainText,
                    words = words,
                    speaker = speaker,
                    hasKnownEnd = explicitEnd != null || words.isNotEmpty(),
                )
            }
        }
        if (entries.isEmpty() || hasBogusZeroTimings(entries)) return null
        return LyricsDocument.Synced(mergeTranslationsAndComputeEndTimes(entries.sortedBy { it.startMs }), source, sourceLabel)
    }

    private fun mergeTranslationsAndComputeEndTimes(sorted: List<LyricLine>): List<LyricLine> {
        if (sorted.isEmpty()) return emptyList()
        val coalesced = mutableListOf<LyricLine>()
        for (line in sorted) {
            val prev = coalesced.lastOrNull()
            if (prev != null &&
                prev.startMs == line.startMs &&
                prev.translation == null &&
                prev.text != line.text &&
                line.speaker != LyricSpeakerRole.BACKGROUND &&
                prev.speaker != LyricSpeakerRole.BACKGROUND
            ) {
                coalesced[coalesced.lastIndex] = prev.copy(translation = line.text)
            } else {
                coalesced += line
            }
        }
        return coalesced.mapIndexed { idx, line ->
            val nextStart = coalesced.getOrNull(idx + 1)?.startMs
            val lastWordEnd = line.words.lastOrNull()?.endMs?.takeIf { it > line.startMs }
            val resolvedHasKnownEnd = line.hasKnownEnd || line.endMs > line.startMs || lastWordEnd != null
            val inferredEnd = when {
                line.endMs > line.startMs -> line.endMs
                lastWordEnd != null -> lastWordEnd
                nextStart != null && nextStart > line.startMs -> nextStart
                else -> line.startMs + 4_000L
            }
            val fixedWords = if (line.words.isEmpty()) {
                emptyList()
            } else {
                line.words.mapIndexed { wIdx, word ->
                    val wordEnd = if (wIdx == line.words.lastIndex) {
                        inferredEnd.coerceAtLeast(word.startMs)
                    } else {
                        word.endMs.coerceAtLeast(word.startMs)
                    }
                    word.copy(endMs = wordEnd)
                }
            }
            line.copy(endMs = inferredEnd, words = fixedWords, hasKnownEnd = resolvedHasKnownEnd)
        }
    }

    private fun hasBogusZeroTimings(entries: List<LyricLine>): Boolean {
        if (entries.isEmpty()) return true
        val allZeroStarts = entries.all { it.startMs == 0L && it.words.isEmpty() }
        if (allZeroStarts) return true
        if (entries.size > 1 && entries.count { it.startMs > 0L } == 0) return true
        return false
    }

    private fun parseLrcTimestampMs(match: MatchResult): Long {
        val minutes = match.groupValues[1].toLongOrNull() ?: 0L
        val seconds = match.groupValues[2].toLongOrNull() ?: 0L
        val fracRaw = match.groupValues[3]
        val millis = when (fracRaw.length) {
            0 -> 0L
            1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
            2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
            else -> fracRaw.take(3).toLongOrNull() ?: 0L
        }
        return (minutes * 60L + seconds) * 1000L + millis
    }

    private fun srtMatchToMs(match: MatchResult, startGroup: Int): Long {
        val h = match.groupValues[startGroup].toLongOrNull() ?: 0L
        val m = match.groupValues[startGroup + 1].toLongOrNull() ?: 0L
        val s = match.groupValues[startGroup + 2].toLongOrNull() ?: 0L
        val ms = match.groupValues[startGroup + 3].toLongOrNull() ?: 0L
        return ((h * 3600L) + (m * 60L) + s) * 1000L + ms
    }

    private fun parseTtmlTimeMs(raw: String?): Long? {
        val v = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (v.endsWith("ms")) {
            return v.removeSuffix("ms").toDoubleOrNull()?.toLong()
        }
        if (v.endsWith("s")) {
            return v.removeSuffix("s").toDoubleOrNull()?.times(1000.0)?.toLong()
        }
        val parts = v.split(':')
        return when (parts.size) {
            1 -> parts[0].toDoubleOrNull()?.times(1000.0)?.toLong()
            2 -> {
                val m = parts[0].toLongOrNull() ?: return null
                val s = parts[1].toDoubleOrNull() ?: return null
                m * 60_000L + (s * 1000.0).toLong()
            }
            3 -> {
                val h = parts[0].toLongOrNull() ?: return null
                val m = parts[1].toLongOrNull() ?: return null
                val s = parts[2].toDoubleOrNull() ?: return null
                h * 3_600_000L + m * 60_000L + (s * 1000.0).toLong()
            }
            else -> null
        }
    }

    private fun parseAttributes(rawAttrs: String): Map<String, String> {
        if (rawAttrs.isBlank()) return emptyMap()
        val map = HashMap<String, String>()
        for (m in attrRegex.findAll(rawAttrs)) {
            map[m.groupValues[1]] = m.groupValues[2]
        }
        return map
    }

    private fun decodeXmlEntities(text: String): String =
        text.replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
}
