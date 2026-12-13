package com.clashprojects.acoustiq.library

import java.util.Locale

enum class LibrarySortOption(val label: String) {
    TITLE("Title"),
    ARTIST("Artist"),
    ALBUM("Album"),
    DATE_ADDED("Recently Added"),
    QUALITY("Sample Rate / Depth"),
    DURATION("Duration"),
}

enum class LibraryFormatFilter(val label: String) {
    ALL("All Formats"),
    LOSSLESS_ONLY("Lossless Only"),
    HI_RES_ONLY("Hi-Res (> 48 kHz / 24-bit)"),
}

data class AlbumSummary(
    val key: String,
    val title: String,
    val albumArtist: String,
    val trackCount: Int,
    val totalDurationMs: Long,
    val artworkUri: String?,
    val maxSampleRate: Int,
    val maxBitDepth: Int,
    val hasLossless: Boolean,
    val tracks: List<AudioTrack>,
)

data class ArtistSummary(
    val key: String,
    val name: String,
    val albumCount: Int,
    val trackCount: Int,
    val artworkUri: String?,
    val tracks: List<AudioTrack>,
    val albums: List<AlbumSummary>,
)

data class LibraryHealthSummary(
    val totalCount: Int,
    val losslessCount: Int,
    val lossyCount: Int,
    val hiResCount: Int,
)

data class LibraryLookupIndex(
    val tracksById: Map<Long, AudioTrack>,
    val trackIndexById: Map<Long, Int>,
    val albumsByKey: Map<String, AlbumSummary>,
    val albumByTrackId: Map<Long, AlbumSummary>,
    val artistsByKey: Map<String, ArtistSummary>,
    val artistByTrackId: Map<Long, ArtistSummary>,
)

/**
 * Pure-Kotlin grouping, sorting, and filtering helper for `Home` and `Library`.
 */
object LibraryOrganizer {

    fun computeHealth(tracks: List<AudioTrack>): LibraryHealthSummary {
        var lossless = 0
        var hiRes = 0
        for (track in tracks) {
            if (track.format.isLossless) {
                lossless++
                if (track.sampleRate > 48_000 || track.bitDepth > 16) {
                    hiRes++
                }
            }
        }
        return LibraryHealthSummary(
            totalCount = tracks.size,
            losslessCount = lossless,
            lossyCount = tracks.size - lossless,
            hiResCount = hiRes,
        )
    }

    fun filterTracks(
        tracks: List<AudioTrack>,
        formatFilter: LibraryFormatFilter,
        query: String = "",
    ): List<AudioTrack> {
        val q = query.trim().lowercase(Locale.US)
        return tracks.filter { track ->
            val passesFormat = when (formatFilter) {
                LibraryFormatFilter.ALL -> true
                LibraryFormatFilter.LOSSLESS_ONLY -> track.format.isLossless
                LibraryFormatFilter.HI_RES_ONLY ->
                    track.format.isLossless && (track.sampleRate > 48_000 || track.bitDepth > 16)
            }
            if (!passesFormat) return@filter false
            if (q.isEmpty()) return@filter true
            track.title.lowercase(Locale.US).contains(q) ||
                track.artist.lowercase(Locale.US).contains(q) ||
                track.album.lowercase(Locale.US).contains(q) ||
                track.albumArtist.lowercase(Locale.US).contains(q)
        }
    }

    fun sortTracks(
        tracks: List<AudioTrack>,
        sortOption: LibrarySortOption,
        ascending: Boolean = true,
    ): List<AudioTrack> {
        val comparator = when (sortOption) {
            LibrarySortOption.TITLE -> compareBy<AudioTrack>(
                { it.title.lowercase(Locale.US) },
                { it.artist.lowercase(Locale.US) },
            )
            LibrarySortOption.ARTIST -> compareBy<AudioTrack>(
                { it.effectiveAlbumArtist.lowercase(Locale.US) },
                { it.album.lowercase(Locale.US) },
                { it.discNumber },
                { it.trackNumber },
                { it.title.lowercase(Locale.US) },
            )
            LibrarySortOption.ALBUM -> compareBy<AudioTrack>(
                { it.album.lowercase(Locale.US) },
                { it.discNumber },
                { it.trackNumber },
                { it.title.lowercase(Locale.US) },
            )
            LibrarySortOption.DATE_ADDED -> compareBy<AudioTrack>(
                { it.dateModified },
                { it.title.lowercase(Locale.US) },
            )
            LibrarySortOption.QUALITY -> compareBy<AudioTrack>(
                { if (it.format.isLossless) 1 else 0 },
                { it.bitDepth },
                { it.sampleRate },
                { it.bitrateKbps },
            )
            LibrarySortOption.DURATION -> compareBy<AudioTrack>(
                { it.durationMs },
                { it.title.lowercase(Locale.US) },
            )
        }
        val sorted = tracks.sortedWith(comparator)
        return if (ascending) sorted else sorted.asReversed()
    }

    fun buildAlbums(tracks: List<AudioTrack>): List<AlbumSummary> {
        if (tracks.isEmpty()) return emptyList()
        return tracks
            .groupBy { track ->
                val albumTitle = track.album.ifBlank { "Unknown Album" }
                val groupArtist = track.effectiveAlbumArtist
                "${albumTitle.lowercase(Locale.US)}::${groupArtist.lowercase(Locale.US)}"
            }
            .map { (key, group) ->
                val ordered = group.sortedWith(
                    compareBy<AudioTrack>({ it.discNumber }, { it.trackNumber }, { it.title.lowercase(Locale.US) }),
                )
                val first = ordered.first()
                AlbumSummary(
                    key = key,
                    title = first.album.ifBlank { "Unknown Album" },
                    albumArtist = first.effectiveAlbumArtist,
                    trackCount = ordered.size,
                    totalDurationMs = ordered.sumOf { it.durationMs.coerceAtLeast(0L) },
                    artworkUri = ordered.firstNotNullOfOrNull { it.artworkUri },
                    maxSampleRate = ordered.maxOfOrNull { it.sampleRate } ?: 0,
                    maxBitDepth = ordered.maxOfOrNull { it.bitDepth } ?: 0,
                    hasLossless = ordered.any { it.format.isLossless },
                    tracks = ordered,
                )
            }
            .sortedBy { it.title.lowercase(Locale.US) }
    }

    fun buildArtists(tracks: List<AudioTrack>): List<ArtistSummary> {
        if (tracks.isEmpty()) return emptyList()
        return tracks
            .groupBy { it.effectiveAlbumArtist.lowercase(Locale.US) }
            .map { (key, group) ->
                val name = group.first().effectiveAlbumArtist
                val albums = buildAlbums(group)
                val orderedTracks = group.sortedWith(
                    compareBy<AudioTrack>({ it.album.lowercase(Locale.US) }, { it.discNumber }, { it.trackNumber }),
                )
                ArtistSummary(
                    key = key,
                    name = name,
                    albumCount = albums.size,
                    trackCount = orderedTracks.size,
                    artworkUri = albums.firstNotNullOfOrNull { it.artworkUri }
                        ?: orderedTracks.firstNotNullOfOrNull { it.artworkUri },
                    tracks = orderedTracks,
                    albums = albums,
                )
            }
            .sortedBy { it.name.lowercase(Locale.US) }
    }

    /**
     * Builds O(1) lookup tables in one linear pass so track menus and detail navigation
     * never re-scan the entire library.
     */
    fun buildLookupIndex(
        tracks: List<AudioTrack>,
        albums: List<AlbumSummary>,
        artists: List<ArtistSummary>,
    ): LibraryLookupIndex {
        val tracksById = HashMap<Long, AudioTrack>(tracks.size)
        val trackIndexById = HashMap<Long, Int>(tracks.size)
        tracks.forEachIndexed { idx, track ->
            tracksById[track.id] = track
            trackIndexById[track.id] = idx
        }
        val albumsByKey = HashMap<String, AlbumSummary>(albums.size)
        val albumByTrackId = HashMap<Long, AlbumSummary>(tracks.size)
        for (album in albums) {
            albumsByKey[album.key] = album
            for (t in album.tracks) {
                albumByTrackId[t.id] = album
            }
        }
        val artistsByKey = HashMap<String, ArtistSummary>(artists.size)
        val artistByTrackId = HashMap<Long, ArtistSummary>(tracks.size)
        for (artist in artists) {
            artistsByKey[artist.key] = artist
            for (t in artist.tracks) {
                artistByTrackId[t.id] = artist
            }
        }
        return LibraryLookupIndex(
            tracksById = tracksById,
            trackIndexById = trackIndexById,
            albumsByKey = albumsByKey,
            albumByTrackId = albumByTrackId,
            artistsByKey = artistsByKey,
            artistByTrackId = artistByTrackId,
        )
    }
}
