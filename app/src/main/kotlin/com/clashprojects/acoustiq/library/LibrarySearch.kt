package com.clashprojects.acoustiq.library

import java.text.Normalizer
import java.util.Locale

data class LibrarySearchResults(
    val artists: List<ArtistSummary> = emptyList(),
    val albums: List<AlbumSummary> = emptyList(),
    val genres: List<GenreSummary> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val tracks: List<AudioTrack> = emptyList(),
) {
    val isEmpty: Boolean
        get() = artists.isEmpty() && albums.isEmpty() && genres.isEmpty() && playlists.isEmpty() && tracks.isEmpty()
}

/** Accent-insensitive search over a library snapshot. Every typed word has to match, name matches rank first. */
class LibrarySearch(
    tracks: List<AudioTrack>,
    artists: List<ArtistSummary>,
    albums: List<AlbumSummary>,
    genres: List<GenreSummary>,
    playlists: List<Playlist>,
) {
    private class Entry<T>(val item: T, val name: String, val all: String)

    private val tracks = tracks.map { entry(it, it.title, "${it.artist} ${it.album} ${it.albumArtist}") }
    private val artists = artists.map { entry(it, it.name, "") }
    private val albums = albums.map { entry(it, it.title, it.albumArtist) }
    private val genres = genres.map { entry(it, it.name, "") }
    private val playlists = playlists.map { entry(it, it.name, it.description) }

    fun find(query: String): LibrarySearchResults {
        val words = normalize(query).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return LibrarySearchResults()
        return LibrarySearchResults(
            artists = match(artists, words),
            albums = match(albums, words),
            genres = match(genres, words),
            playlists = match(playlists, words),
            tracks = match(tracks, words),
        )
    }

    private fun <T> match(entries: List<Entry<T>>, words: List<String>): List<T> {
        val phrase = words.joinToString(" ")
        return entries
            .filter { entry -> words.all { it in entry.all } }
            .sortedBy { entry ->
                when {
                    entry.name == phrase -> 0
                    entry.name.startsWith(phrase) -> 1
                    " $phrase" in entry.name -> 2
                    words.all { it in entry.name } -> 3
                    else -> 4
                }
            }
            .map { it.item }
    }

    private companion object {
        val MARKS = Regex("\\p{Mn}+")
        val GAPS = Regex("[^\\p{L}\\p{N}]+")

        fun <T> entry(item: T, name: String, rest: String) =
            normalize(name).let { Entry(item, it, if (rest.isBlank()) it else "$it ${normalize(rest)}") }

        fun normalize(raw: String): String = Normalizer.normalize(raw, Normalizer.Form.NFD)
            .replace(MARKS, "")
            .lowercase(Locale.ROOT)
            // "Don't" and "dont" are the same search
            .replace("'", "").replace("\u2019", "")
            .replace(GAPS, " ")
            .trim()
    }
}
