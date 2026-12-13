package com.clashprojects.acoustiq.library

import java.util.Calendar
import java.util.Locale
import kotlin.math.exp
import kotlin.math.min
import kotlin.random.Random

data class DailyMixFeed(
    val quickPicks: List<AudioTrack>,
    val dailyMix: List<AudioTrack> = emptyList(),
    val becauseArtistName: String?,
    val becauseArtistTracks: List<AudioTrack>,
    val forgottenGems: List<AudioTrack>,
)

/**
 * Pure Kotlin offline recommendation and mix generator.
 *
 * Scores tracks strictly from local listening behavior (listen duration, completion plays,
 * early skips, likes, recency, time-of-day) and metadata similarity (artist credits,
 * genre, release year, directory proximity, lossless priority) with artist diversity caps.
 */
object OfflineRecommendationEngine {

    private const val ARTIST_CAP = 2
    private const val COOLDOWN_MS = 20L * 60_000L
    private const val ONE_DAY_MS = 24L * 3600_000L
    private const val ONE_WEEK_MS = 7L * 24L * 3600_000L
    private const val ONE_MONTH_MS = 30L * 24L * 3600_000L
    private const val DECAY_HALF_TAU_DAYS = 14.0
    private const val EARLY_SKIP_COOLDOWN_THRESHOLD = 3

    fun currentTimeBucket(nowMs: Long = System.currentTimeMillis()): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        return when (cal.get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> 0 // morning
            in 12..16 -> 1 // afternoon
            in 17..21 -> 2 // evening
            else -> 3 // night
        }
    }

    fun scoreTrack(
        track: AudioTrack,
        artistAffinity: Map<String, Float>,
        genreAffinity: Map<String, Float>,
        nowMs: Long = System.currentTimeMillis(),
        timeBucket: Int = currentTimeBucket(nowMs),
        artistSkipCounts: Map<String, Int> = emptyMap(),
    ): Float {
        val listenedMin = (track.totalListenedMs / 60_000f).coerceIn(0f, 12f)
        val historyDecay = if (track.lastPlayedAtMs > 0L) {
            val ageDays = ((nowMs - track.lastPlayedAtMs).coerceAtLeast(0L)).toDouble() / ONE_DAY_MS.toDouble()
            exp(-ageDays / DECAY_HALF_TAU_DAYS).toFloat()
        } else {
            1f
        }
        var score = listenedMin * 2.2f * historyDecay +
            track.playCount * 2.4f * (0.35f + 0.65f * historyDecay) -
            track.skipCount * 3.5f

        if (track.isLiked) score += 6.0f

        val primaryArtist = normalizeToken(track.artist)
        score += (artistAffinity[primaryArtist] ?: 0f) * 2.5f
        if ((artistSkipCounts[primaryArtist] ?: 0) >= EARLY_SKIP_COOLDOWN_THRESHOLD) {
            score -= 6.0f
        }

        val normGenre = normalizeToken(track.genre)
        if (normGenre.isNotEmpty()) {
            score += (genreAffinity[normGenre] ?: 0f) * 1.8f
        }

        if (track.lastPlayedAtMs > 0L) {
            val ageMs = nowMs - track.lastPlayedAtMs
            when {
                ageMs in 0L until COOLDOWN_MS -> score -= 4.0f
                ageMs < ONE_WEEK_MS -> score += 2.0f * historyDecay
                ageMs > ONE_MONTH_MS && (track.isLiked || track.playCount > 0) -> score += 2.5f
            }
        }

        // Mild quality preference toward lossless / hi-res masters
        if (track.format.isLossless) score += 1.4f
        if (track.sampleRate > 48_000 || track.bitDepth > 16) score += 0.6f

        // Time-of-day subtle tilt: night leans toward liked comfort tracks; morning favors fresh/recent
        when (timeBucket) {
            0 -> if (track.lastPlayedAtMs in COOLDOWN_MS until ONE_WEEK_MS) score += 1.2f
            3 -> if (track.isLiked) score += 1.5f
        }

        return score
    }

    fun buildHomeFeed(
        tracks: List<AudioTrack>,
        currentTrack: AudioTrack? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): DailyMixFeed {
        if (tracks.isEmpty()) {
            return DailyMixFeed(
                quickPicks = emptyList(),
                dailyMix = emptyList(),
                becauseArtistName = null,
                becauseArtistTracks = emptyList(),
                forgottenGems = emptyList(),
            )
        }

        val deduped = preferLosslessDuplicates(tracks)
        val (artistAffinity, genreAffinity) = buildAffinities(deduped)
        val artistSkipCounts = buildArtistSkipCounts(deduped)
        val bucket = currentTimeBucket(nowMs)

        val scored = deduped
            .filter { it.id != currentTrack?.id }
            .map { track ->
                track to scoreTrack(track, artistAffinity, genreAffinity, nowMs, bucket, artistSkipCounts)
            }
            .sortedWith(compareByDescending<Pair<AudioTrack, Float>> { it.second }.thenByDescending { it.first.dateModified })
            .map { it.first }

        val quickPicks = capPerArtist(scored, limit = 12, maxPerArtist = ARTIST_CAP)

        // Anchor "Because you listen to X" strictly on listening history (stable across track taps)
        val anchorArtist = pickAnchorArtist(deduped, artistAffinity, artistSkipCounts)
        val anchorTracks = if (anchorArtist != null) {
            val anchorLower = anchorArtist.lowercase(Locale.US)
            val related = deduped.filter { t ->
                t.id != currentTrack?.id && (
                    extractArtistCredits(t.artist).any { it == anchorLower } ||
                        normalizeToken(t.albumArtist) == anchorLower ||
                        shareGenreWithArtist(t, anchorLower, deduped)
                    )
            }
            val prioritized = related.sortedByDescending { t ->
                val directMatch = if (extractArtistCredits(t.artist).any { it == anchorLower }) 10f else 0f
                directMatch + scoreTrack(t, artistAffinity, genreAffinity, nowMs, bucket, artistSkipCounts)
            }
            capPerArtist(prioritized, limit = 10, maxPerArtist = 3)
        } else {
            emptyList()
        }

        val quickPickIds = quickPicks.mapTo(HashSet(quickPicks.size)) { it.id }
        val forgotten = deduped
            .filter { t ->
                t.id != currentTrack?.id &&
                    t.id !in quickPickIds &&
                    (artistSkipCounts[normalizeToken(t.artist)] ?: 0) < EARLY_SKIP_COOLDOWN_THRESHOLD &&
                    (t.lastPlayedAtMs == 0L || (nowMs - t.lastPlayedAtMs) > ONE_WEEK_MS)
            }
            .sortedByDescending { t ->
                val base = if (t.isLiked) 5f else 0f
                base + (artistAffinity[normalizeToken(t.artist)] ?: 0f) + if (t.format.isLossless) 1f else 0f
            }
            .take(10)

        val dailyMix = buildDailyMix(
            scored = scored,
            forgotten = forgotten,
            nowMs = nowMs,
        )

        return DailyMixFeed(
            quickPicks = quickPicks,
            dailyMix = dailyMix,
            becauseArtistName = anchorArtist,
            becauseArtistTracks = anchorTracks,
            forgottenGems = forgotten,
        )
    }

    private fun buildDailyMix(
        scored: List<AudioTrack>,
        forgotten: List<AudioTrack>,
        nowMs: Long,
    ): List<AudioTrack> {
        if (scored.isEmpty()) return emptyList()
        val pool = LinkedHashSet<AudioTrack>(32)
        // Rotate candidates daily so Daily Mix differs from Quick Picks and refreshes each day.
        pool.addAll(scored.drop(4).take(20))
        pool.addAll(forgotten)
        pool.addAll(scored.take(8))
        val daySeed = (nowMs / ONE_DAY_MS).coerceAtLeast(1L)
        val rotated = pool.toList().shuffled(Random(daySeed))
        return capPerArtist(rotated, limit = 18, maxPerArtist = ARTIST_CAP)
    }

    private fun buildArtistSkipCounts(tracks: List<AudioTrack>): Map<String, Int> {
        val skips = HashMap<String, Int>()
        for (track in tracks) {
            if (track.skipCount > 0) {
                for (credit in extractArtistCredits(track.artist)) {
                    skips[credit] = (skips[credit] ?: 0) + track.skipCount
                }
            }
        }
        return skips
    }

    fun buildUpNextMix(
        seedTrack: AudioTrack,
        allTracks: List<AudioTrack>,
        limit: Int = 25,
        nowMs: Long = System.currentTimeMillis(),
    ): List<AudioTrack> {
        val deduped = preferLosslessDuplicates(allTracks)
        val (artistAffinity, genreAffinity) = buildAffinities(deduped)
        val seedArtists = extractArtistCredits(seedTrack.artist).toSet()
        val seedGenre = normalizeToken(seedTrack.genre)
        val seedFolder = seedTrack.folderPath

        val scored = deduped
            .filter { it.id != seedTrack.id }
            .sortedByDescending { candidate ->
                var sim = scoreTrack(candidate, artistAffinity, genreAffinity, nowMs)
                val candArtists = extractArtistCredits(candidate.artist)
                if (candArtists.any { it in seedArtists }) sim += 7.0f
                if (seedGenre.isNotEmpty() && normalizeToken(candidate.genre) == seedGenre) sim += 4.5f
                if (candidate.album.equals(seedTrack.album, ignoreCase = true) &&
                    !candidate.album.equals("Unknown Album", ignoreCase = true) &&
                    !candidate.album.equals("Music", ignoreCase = true)
                ) {
                    sim += 3.0f
                }
                if (candidate.folderPath == seedFolder) sim += 1.5f
                if (seedTrack.year > 0 && candidate.year > 0 && kotlin.math.abs(seedTrack.year - candidate.year) <= 3) {
                    sim += 1.0f
                }
                sim
            }

        return capPerArtist(scored, limit = limit, maxPerArtist = 3)
    }

    private fun buildAffinities(tracks: List<AudioTrack>): Pair<Map<String, Float>, Map<String, Float>> {
        val artistAcc = HashMap<String, Float>()
        val genreAcc = HashMap<String, Float>()
        for (track in tracks) {
            val weight = (track.totalListenedMs / 60_000f).coerceAtMost(8f) +
                track.playCount * 1.2f +
                (if (track.isLiked) 3.0f else 0f) -
                track.skipCount * 1.5f

            if (weight > 0f) {
                for (credit in extractArtistCredits(track.artist)) {
                    artistAcc[credit] = (artistAcc[credit] ?: 0f) + weight
                }
                val g = normalizeToken(track.genre)
                if (g.isNotEmpty()) {
                    genreAcc[g] = (genreAcc[g] ?: 0f) + weight
                }
            }
        }
        val maxArtist = artistAcc.values.maxOrNull()?.takeIf { it > 0f } ?: 1f
        val maxGenre = genreAcc.values.maxOrNull()?.takeIf { it > 0f } ?: 1f
        return artistAcc.mapValues { min(1f, it.value / maxArtist) } to
            genreAcc.mapValues { min(1f, it.value / maxGenre) }
    }

    private fun pickAnchorArtist(
        tracks: List<AudioTrack>,
        artistAffinity: Map<String, Float>,
        artistSkipCounts: Map<String, Int>,
    ): String? {
        val topKey = artistAffinity.entries
            .filter { (artistSkipCounts[it.key] ?: 0) < EARLY_SKIP_COOLDOWN_THRESHOLD }
            .maxByOrNull { it.value }
            ?.key
            ?: artistAffinity.maxByOrNull { it.value }?.key
        if (topKey != null) {
            return tracks.firstOrNull { normalizeToken(it.artist) == topKey }
                ?.artist
                ?.substringBefore(",")
                ?.trim()
        }
        // Fallback when zero history exists yet: most represented artist in library
        return tracks
            .filterNot { it.artist.equals("Unknown Artist", ignoreCase = true) }
            .groupingBy { it.artist.substringBefore(",").trim() }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key
    }

    private fun shareGenreWithArtist(
        track: AudioTrack,
        artistLower: String,
        allTracks: List<AudioTrack>,
    ): Boolean {
        val g = normalizeToken(track.genre)
        if (g.isEmpty()) return false
        return allTracks.any {
            normalizeToken(it.genre) == g && extractArtistCredits(it.artist).any { c -> c == artistLower }
        }
    }

    /**
     * When the library holds both a lossy copy and a lossless copy of the same normalized
     * `(title, artist)`, keep the higher-fidelity version for mix generation.
     */
    internal fun preferLosslessDuplicates(tracks: List<AudioTrack>): List<AudioTrack> {
        val bestByKey = LinkedHashMap<String, AudioTrack>(tracks.size)
        for (t in tracks) {
            val key = "${normalizeToken(t.title)}|${normalizeToken(t.artist)}"
            val existing = bestByKey[key]
            if (existing == null || fidelityRank(t) > fidelityRank(existing)) {
                bestByKey[key] = t
            }
        }
        return bestByKey.values.toList()
    }

    private fun fidelityRank(track: AudioTrack): Int {
        var rank = if (track.format.isLossless) 100 else 0
        rank += (track.bitDepth / 8) * 10
        rank += (track.sampleRate / 1000)
        return rank
    }

    private fun capPerArtist(
        ordered: List<AudioTrack>,
        limit: Int,
        maxPerArtist: Int,
    ): List<AudioTrack> {
        val result = ArrayList<AudioTrack>(limit)
        val counts = HashMap<String, Int>()
        for (track in ordered) {
            if (result.size >= limit) break
            val key = normalizeToken(track.artist.substringBefore(","))
            val used = counts[key] ?: 0
            if (used < maxPerArtist) {
                result += track
                counts[key] = used + 1
            }
        }
        return result
    }

    internal fun extractArtistCredits(raw: String): List<String> =
        raw.split(",", "&", "feat.", "ft.", "featuring", "with", "/")
            .map { normalizeToken(it) }
            .filter { it.isNotEmpty() && it != "unknown artist" }
            .distinct()

    private fun normalizeToken(raw: String): String =
        raw.trim().lowercase(Locale.US)
}
