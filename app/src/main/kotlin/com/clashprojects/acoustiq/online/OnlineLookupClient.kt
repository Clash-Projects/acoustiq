package com.clashprojects.acoustiq.online

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.clashprojects.acoustiq.library.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Key-less HTTP client for optional cover and lyrics lookups.
 * Respects caller opt-in and Wi-Fi-only settings; never writes to audio files.
 */
object OnlineLookupClient {
    private const val CONNECT_TIMEOUT_MS = 6_000
    private const val READ_TIMEOUT_MS = 8_000
    private const val MAX_IMAGE_BYTES = 6 * 1024 * 1024
    private const val USER_AGENT = "AcoustiQ/1.1 (https://github.com/Clash-Projects/acoustiq)"
    private const val YOULYPLUS_LYRICS_URL = "https://lyricsplus.binimum.org/v2/lyrics/get"
    private const val BETTERLYRICS_URL = "https://lyrics-api.boidu.dev/getLyrics"
    private const val LRCLIB_SEARCH_URL = "https://lrclib.net/api/search"
    private const val CLASHGRAM_LYRICS_URL = "https://clashgram.org/v1/lyrics"
    private const val AUTO_DURATION_TOLERANCE_SEC = 6.0
    private const val MANUAL_DURATION_TOLERANCE_SEC = 10.0

    fun canUseNetwork(context: Context, wifiOnly: Boolean): Boolean {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        if (!hasInternet) return false
        if (!wifiOnly) return true
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    suspend fun findCover(track: AudioTrack): OnlineCoverMatch? = withContext(Dispatchers.IO) {
        val rawArtist = track.artist.ifBlank { track.albumArtist }.trim()
        val rawTitle = track.title.trim()
        val album = OnlineQueryCleaner.stripKnownJunkBrackets(track.album.trim())
        val candidates = OnlineQueryCleaner.buildCandidates(rawTitle.ifBlank { album }, rawArtist)
        if (candidates.isEmpty()) return@withContext null

        for (candidate in candidates) {
            val query = listOf(candidate.artist, candidate.title)
                .filter { it.isNotBlank() }
                .joinToString(" ")
            if (query.isBlank()) continue

            val itunesUrl = "https://itunes.apple.com/search?entity=song&limit=5&term=${encode(query)}"
            val itunesBody = httpGetText(itunesUrl)
            if (itunesBody != null) {
                OnlineLookupParsers.parseItunesCoverResponse(itunesBody, candidate.title, candidate.artist, album)
                    ?.let { return@withContext it }
            }

            val deezerUrl = "https://api.deezer.com/search?limit=5&q=${encode(query)}"
            val deezerBody = httpGetText(deezerUrl)
            if (deezerBody != null) {
                OnlineLookupParsers.parseDeezerCoverResponse(deezerBody, candidate.title, candidate.artist, album)
                    ?.let { return@withContext it }
            }
        }
        null
    }

    suspend fun downloadBytes(url: String): ByteArray? = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://")) return@withContext null
        val conn = runCatching { URL(url).openConnection() as HttpURLConnection }.getOrNull() ?: return@withContext null
        return@withContext try {
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", USER_AGENT)
            if (conn.responseCode !in 200..299) return@withContext null
            conn.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_IMAGE_BYTES) return@withContext null
                    out.write(buf, 0, read)
                }
                out.toByteArray().takeIf { it.size >= 256 }
            }
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Auto-fetch priority chain:
     * 1. YouLyPlus (word/syllable-synced)
     * 2. BetterLyrics (word-synced TTML with x-bg background vocals)
     * 3. LRCLIB (line-synced fallback)
     * 4. clashgram.org (last resort only when the top 3 find nothing; read-only)
     */
    suspend fun findLyrics(track: AudioTrack): OnlineLyricsMatch? = withContext(Dispatchers.IO) {
        val rawTitle = track.title.trim()
        val rawArtist = track.artist.ifBlank { track.albumArtist }.trim()
        val candidates = OnlineQueryCleaner.buildCandidates(rawTitle, rawArtist)
        if (candidates.isEmpty()) return@withContext null
        val album = OnlineQueryCleaner.stripKnownJunkBrackets(track.album.trim())

        for (candidate in candidates) {
            fetchYouLyPlus(candidate, album, track.durationMs)?.let { return@withContext it }
        }
        for (candidate in candidates) {
            fetchBetterLyrics(candidate, album, track.durationMs)?.let { return@withContext it }
        }
        for (candidate in candidates) {
            fetchLrclibFallback(candidate, track.durationMs, AUTO_DURATION_TOLERANCE_SEC)
                .firstOrNull()
                ?.let { return@withContext it }
        }
        // Last resort only when YouLyPlus, BetterLyrics, and LRCLIB all miss.
        for (candidate in candidates) {
            fetchClashgramLastResort(candidate, album, track.durationMs, AUTO_DURATION_TOLERANCE_SEC)
                ?.let { return@withContext it }
        }
        null
    }

    /**
     * Manual picker lookup: queries YouLyPlus, BetterLyrics, and LRCLIB,
     * falling back to clashgram.org only when none of the top 3 return a match.
     */
    suspend fun findAllLyrics(track: AudioTrack): List<OnlineLyricsMatch> = withContext(Dispatchers.IO) {
        val rawTitle = track.title.trim()
        val rawArtist = track.artist.ifBlank { track.albumArtist }.trim()
        val candidates = OnlineQueryCleaner.buildCandidates(rawTitle, rawArtist)
        if (candidates.isEmpty()) return@withContext emptyList()
        val album = OnlineQueryCleaner.stripKnownJunkBrackets(track.album.trim())

        val collected = mutableListOf<OnlineLyricsMatch>()
        for (candidate in candidates) {
            fetchYouLyPlus(candidate, album, track.durationMs)?.let { collected += it }
            fetchBetterLyrics(candidate, album, track.durationMs)?.let { collected += it }
            collected += fetchLrclibFallback(candidate, track.durationMs, MANUAL_DURATION_TOLERANCE_SEC)
            if (collected.isNotEmpty()) break
        }
        if (collected.isEmpty()) {
            for (candidate in candidates) {
                fetchClashgramLastResort(candidate, album, track.durationMs, MANUAL_DURATION_TOLERANCE_SEC)
                    ?.let { collected += it }
                if (collected.isNotEmpty()) break
            }
        }

        OnlineLookupParsers.rankAndDedupeLyrics(collected, targetTitle = candidates.first().title)
    }

    suspend fun findArtistPhoto(artistName: String): String? = withContext(Dispatchers.IO) {
        val queries = listOf(artistName.trim(), ArtistOnlineParsers.primaryArtistQuery(artistName))
            .filter { it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true) }
            .distinct()
        for (query in queries) {
            val url = "https://api.deezer.com/search/artist?limit=10&q=${encode(query)}"
            val body = httpGetText(url) ?: continue
            ArtistOnlineParsers.parseDeezerArtistPhoto(body, query)?.let { return@withContext it }
        }
        null
    }

    suspend fun findArtistBio(artistName: String): String? = withContext(Dispatchers.IO) {
        val base = ArtistOnlineParsers.primaryArtistQuery(artistName)
        if (base.isBlank() || base.equals("Unknown Artist", ignoreCase = true)) return@withContext null
        val slug = base.replace(' ', '_')
        val candidates = listOf(
            slug,
            "${slug}_(musician)",
            "${slug}_(singer)",
            "${slug}_(rapper)",
            "${slug}_(band)",
        )
        for (page in candidates) {
            val encodedPath = encode(page).replace("+", "%20").replace("%28", "(").replace("%29", ")")
            val body = httpGetText("https://en.wikipedia.org/api/rest_v1/page/summary/$encodedPath") ?: continue
            ArtistOnlineParsers.parseWikipediaArtistBio(body, base)?.let { return@withContext it }
        }
        null
    }

    private fun fetchYouLyPlus(
        candidate: OnlineQueryCleaner.SearchQuery,
        album: String,
        durationMs: Long,
    ): OnlineLyricsMatch? {
        val durationSec = if (durationMs > 0L) (durationMs / 1000L).toInt() else 0
        val params = buildList {
            add("title=${encode(candidate.title)}")
            if (candidate.artist.isNotBlank()) add("artist=${encode(candidate.artist)}")
            if (album.isNotBlank()) add("album=${encode(album)}")
            if (durationSec > 0) add("duration=$durationSec")
        }.joinToString("&")
        val body = httpGetText("$YOULYPLUS_LYRICS_URL?$params") ?: return null
        return LyricsProviderParsers.parseYouLyPlusResponse(
            jsonBody = body,
            targetTitle = candidate.title,
            targetArtist = candidate.artist,
            targetDurationMs = durationMs,
        )
    }

    private fun fetchBetterLyrics(
        candidate: OnlineQueryCleaner.SearchQuery,
        album: String,
        durationMs: Long,
    ): OnlineLyricsMatch? {
        val durationSec = if (durationMs > 0L) (durationMs / 1000L).toInt() else 0
        val params = buildList {
            add("s=${encode(candidate.title)}")
            if (candidate.artist.isNotBlank()) add("a=${encode(candidate.artist)}")
            if (album.isNotBlank()) add("al=${encode(album)}")
            if (durationSec > 0) add("d=$durationSec")
        }.joinToString("&")
        val body = httpGetText("$BETTERLYRICS_URL?$params") ?: return null
        return LyricsProviderParsers.parseBetterLyricsResponse(
            jsonBody = body,
            targetTitle = candidate.title,
            targetArtist = candidate.artist,
            targetDurationMs = durationMs,
        )
    }

    private fun fetchClashgramLastResort(
        candidate: OnlineQueryCleaner.SearchQuery,
        album: String,
        durationMs: Long,
        maxDeltaSec: Double,
    ): OnlineLyricsMatch? {
        val params = buildList {
            add("title=${encode(candidate.title)}")
            if (candidate.artist.isNotBlank()) add("artist=${encode(candidate.artist)}")
            if (album.isNotBlank()) add("album=${encode(album)}")
            if (durationMs > 0L) add("duration_ms=$durationMs")
        }.joinToString("&")
        val body = httpGetText("$CLASHGRAM_LYRICS_URL?$params") ?: return null
        return OnlineLookupParsers.parseWordSyncedApiResponse(
            jsonBody = body,
            targetTitle = candidate.title,
            targetArtist = candidate.artist,
            targetDurationMs = durationMs,
            maxDurationDeltaSec = maxDeltaSec,
        )
    }

    private fun fetchLrclibFallback(
        candidate: OnlineQueryCleaner.SearchQuery,
        durationMs: Long,
        maxDeltaSec: Double,
    ): List<OnlineLyricsMatch> {
        val searchParams = buildList {
            add("track_name=${encode(candidate.title)}")
            if (candidate.artist.isNotBlank()) add("artist_name=${encode(candidate.artist)}")
        }.joinToString("&")
        val body = httpGetText("$LRCLIB_SEARCH_URL?$searchParams") ?: return emptyList()
        return OnlineLookupParsers.parseAllLrclibResponses(
            jsonBody = body,
            targetDurationMs = durationMs,
            maxDurationDeltaSec = maxDeltaSec,
            targetTitle = candidate.title,
        )
    }

    private fun httpGetText(url: String): String? {
        val conn = runCatching { URL(url).openConnection() as HttpURLConnection }.getOrNull() ?: return null
        return try {
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", USER_AGENT)
            conn.setRequestProperty("Accept", "application/json")
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
}
