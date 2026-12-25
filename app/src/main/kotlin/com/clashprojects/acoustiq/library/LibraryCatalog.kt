package com.clashprojects.acoustiq.library

/** Everything derived from the track list, built once per change and off the main thread. */
class LibraryCatalog(
    val tracks: List<AudioTrack>,
    val albums: List<AlbumSummary>,
    val artists: List<ArtistSummary>,
    val genres: List<GenreSummary>,
    val lookup: LibraryLookupIndex,
    val feed: DailyMixFeed,
    val recentAlbums: List<AlbumSummary>,
    val collections: Map<SmartCollection, List<AudioTrack>>,
    val stats: ListeningStats,
    /** False only until the first read of the database has finished. */
    val isLoaded: Boolean = true,
) {
    val dailyMix: List<AudioTrack> get() = feed.dailyMix.ifEmpty { feed.quickPicks }

    companion object {
        private const val RECENT_ALBUMS = 12

        /** Keeps the picks of [previous] while the same tracks are in the library, so Home holds still during playback. */
        fun build(tracks: List<AudioTrack>, previous: LibraryCatalog?): LibraryCatalog {
            val albums = LibraryOrganizer.buildAlbums(tracks)
            val artists = LibraryOrganizer.buildArtists(tracks)
            val genres = buildGenres(tracks)
            val lookup = LibraryOrganizer.buildLookupIndex(tracks, albums, artists)
            val sameTracks = previous != null && previous.isLoaded && previous.lookup.tracksById.keys == lookup.tracksById.keys
            return LibraryCatalog(
                tracks = tracks,
                albums = albums,
                artists = artists,
                genres = genres,
                lookup = lookup,
                feed = if (sameTracks) previous.feed.refreshed(lookup.tracksById)
                else OfflineRecommendationEngine.buildHomeFeed(tracks),
                recentAlbums = albums.sortedByDescending { album -> album.tracks.maxOf { it.dateModified } }.take(RECENT_ALBUMS),
                collections = SmartCollection.entries.associateWith { it.select(tracks) },
                stats = ListeningStats.from(tracks, artists, albums, genres),
            )
        }

        val EMPTY = LibraryCatalog(
            tracks = emptyList(),
            albums = emptyList(),
            artists = emptyList(),
            genres = emptyList(),
            lookup = LibraryOrganizer.buildLookupIndex(emptyList(), emptyList(), emptyList()),
            feed = OfflineRecommendationEngine.buildHomeFeed(emptyList()),
            recentAlbums = emptyList(),
            collections = emptyMap(),
            stats = ListeningStats.from(emptyList(), emptyList(), emptyList(), emptyList()),
            isLoaded = false,
        )

        private fun DailyMixFeed.refreshed(byId: Map<Long, AudioTrack>): DailyMixFeed {
            fun List<AudioTrack>.latest() = mapNotNull { byId[it.id] }
            return copy(
                quickPicks = quickPicks.latest(),
                dailyMix = dailyMix.latest(),
                becauseArtistTracks = becauseArtistTracks.latest(),
                forgottenGems = forgottenGems.latest(),
            )
        }
    }
}
