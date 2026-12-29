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
import kotlin.math.roundToInt

/**
 * Key-less HTTP client for optional cover and lyrics lookups.
 * Respects caller opt-in and Wi-Fi-only settings; never writes to audio files.
 */
object OnlineLookupClient {
    private const val CONNECT_TIMEOUT_MS = 6_000
    private const val READ_TIMEOUT_MS = 8_000
    private const val MAX_IMAGE_BYTES = 6 * 1024 * 1024
    private const val USER_AGENT = "AcoustiQ/1.1 (Android)"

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

    suspend fun findLyrics(track: AudioTrack): OnlineLyricsMatch? = withContext(Dispatchers.IO) {
        val rawTitle = track.title.trim()
        val rawArtist = track.artist.ifBlank { track.albumArtist }.trim()
        val candidates = OnlineQueryCleaner.buildCandidates(rawTitle, rawArtist)
        if (candidates.isEmpty()) return@withContext null
        val album = OnlineQueryCleaner.stripKnownJunkBrackets(track.album.trim())
        val durationSec = if (track.durationMs > 0L) (track.durationMs / 1000.0).roundToInt() else 0

        for (candidate in candidates) {
            val exactParams = buildList {
                add("track_name=${encode(candidate.title)}")
                if (candidate.artist.isNotBlank()) add("artist_name=${encode(candidate.artist)}")
                if (album.isNotBlank()) add("album_name=${encode(album)}")
                if (durationSec > 0) add("duration=$durationSec")
            }.joinToString("&")
            httpGetText("https://lrclib.net/api/get?$exactParams")?.let { body ->
                OnlineLookupParsers.parseLrclibResponse(body, track.durationMs)?.let { return@withContext it }
            }

            val searchParams = buildList {
                add("track_name=${encode(candidate.title)}")
                if (candidate.artist.isNotBlank()) add("artist_name=${encode(candidate.artist)}")
            }.joinToString("&")
            httpGetText("https://lrclib.net/api/search?$searchParams")?.let { body ->
                OnlineLookupParsers.parseLrclibResponse(body, track.durationMs)?.let { return@withContext it }
            }
        }
        null
    }

    /** Returns every matching lyrics candidate for manual selection inside Cover & lyrics. */
    suspend fun findAllLyrics(track: AudioTrack): List<OnlineLyricsMatch> = withContext(Dispatchers.IO) {
        val rawTitle = track.title.trim()
        val rawArtist = track.artist.ifBlank { track.albumArtist }.trim()
        val candidates = OnlineQueryCleaner.buildCandidates(rawTitle, rawArtist)
        if (candidates.isEmpty()) return@withContext emptyList()
        val album = OnlineQueryCleaner.stripKnownJunkBrackets(track.album.trim())
        val durationSec = if (track.durationMs > 0L) (track.durationMs / 1000.0).roundToInt() else 0

        val collected = mutableListOf<OnlineLyricsMatch>()
        for (candidate in candidates) {
            val exactParams = buildList {
                add("track_name=${encode(candidate.title)}")
                if (candidate.artist.isNotBlank()) add("artist_name=${encode(candidate.artist)}")
                if (album.isNotBlank()) add("album_name=${encode(album)}")
                if (durationSec > 0) add("duration=$durationSec")
            }.joinToString("&")
            httpGetText("https://lrclib.net/api/get?$exactParams")?.let { body ->
                collected += OnlineLookupParsers.parseAllLrclibResponses(body, track.durationMs)
            }

            val searchParams = buildList {
                add("track_name=${encode(candidate.title)}")
                if (candidate.artist.isNotBlank()) add("artist_name=${encode(candidate.artist)}")
            }.joinToString("&")
            httpGetText("https://lrclib.net/api/search?$searchParams")?.let { body ->
                collected += OnlineLookupParsers.parseAllLrclibResponses(body, track.durationMs)
            }

            if (collected.isNotEmpty()) break
        }

        collected
            .distinctBy { it.text.hashCode() to it.synced }
            .sortedWith(
                compareByDescending<OnlineLyricsMatch> { it.synced }
                    .thenBy { it.deltaSeconds ?: Double.MAX_VALUE },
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
