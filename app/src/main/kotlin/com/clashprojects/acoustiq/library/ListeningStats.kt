package com.clashprojects.acoustiq.library

import java.util.Locale

/** Track lists the library builds by itself. Empty ones are never offered. */
enum class SmartCollection(val label: String) {
    MOST_PLAYED("Most Played"),
    RECENTLY_PLAYED("Recently Played"),
    RECENTLY_ADDED("Recently Added"),
    HI_RES("Hi-Res"),
    NEVER_PLAYED("Never Played"),
    ;

    fun select(tracks: List<AudioTrack>): List<AudioTrack> = when (this) {
        MOST_PLAYED -> tracks.filter { it.playCount > 0 }
            .sortedWith(compareByDescending<AudioTrack> { it.playCount }.thenByDescending { it.totalListenedMs })
            .take(LIMIT)
        RECENTLY_PLAYED -> tracks.filter { it.lastPlayedAtMs > 0L }.sortedByDescending { it.lastPlayedAtMs }.take(LIMIT)
        RECENTLY_ADDED -> tracks.sortedByDescending { it.dateModified }.take(LIMIT)
        HI_RES -> tracks.filter { it.isHiRes }
        NEVER_PLAYED -> tracks.filter { it.playCount == 0 && it.lastPlayedAtMs == 0L }
    }

    private companion object {
        const val LIMIT = 100
    }
}

val AudioTrack.isHiRes: Boolean
    get() = format.isLossless && (sampleRate > 48_000 || bitDepth > 16)

data class GenreSummary(
    val key: String,
    val name: String,
    val tracks: List<AudioTrack>,
)

/** Groups by genre tag, largest first. A tag such as "Jazz; Soul" counts for both genres. */
fun buildGenres(tracks: List<AudioTrack>): List<GenreSummary> {
    val names = LinkedHashMap<String, String>()
    val members = HashMap<String, MutableList<AudioTrack>>()
    for (track in tracks) {
        for (name in track.genre.split(';', '\u0000').map { it.trim() }.filter { it.isNotEmpty() }) {
            val key = name.lowercase(Locale.US)
            names.putIfAbsent(key, name)
            val list = members.getOrPut(key) { mutableListOf() }
            if (list.lastOrNull() !== track) list += track
        }
    }
    return names.map { (key, name) -> GenreSummary(key, name, members.getValue(key)) }
        .sortedWith(compareByDescending<GenreSummary> { it.tracks.size }.thenBy { it.key })
}

data class RankedEntry<T>(val item: T, val listenedMs: Long)

data class ListeningStats(
    val listenedMs: Long,
    val plays: Int,
    val tracksPlayed: Int,
    val topArtists: List<RankedEntry<ArtistSummary>>,
    val topAlbums: List<RankedEntry<AlbumSummary>>,
    val topTracks: List<RankedEntry<AudioTrack>>,
    val topGenres: List<RankedEntry<GenreSummary>>,
) {
    companion object {
        private const val TOP = 5

        fun from(
            tracks: List<AudioTrack>,
            artists: List<ArtistSummary>,
            albums: List<AlbumSummary>,
            genres: List<GenreSummary>,
        ): ListeningStats {
            fun <T> rank(items: List<T>, tracksOf: (T) -> List<AudioTrack>) = items
                .map { item -> RankedEntry(item, tracksOf(item).sumOf { it.totalListenedMs }) }
                .filter { it.listenedMs > 0L }
                .sortedByDescending { it.listenedMs }
                .take(TOP)
            return ListeningStats(
                listenedMs = tracks.sumOf { it.totalListenedMs },
                plays = tracks.sumOf { it.playCount },
                tracksPlayed = tracks.count { it.totalListenedMs > 0L },
                topArtists = rank(artists) { it.tracks },
                topAlbums = rank(albums) { it.tracks },
                topTracks = rank(tracks) { listOf(it) },
                topGenres = rank(genres) { it.tracks },
            )
        }
    }
}
