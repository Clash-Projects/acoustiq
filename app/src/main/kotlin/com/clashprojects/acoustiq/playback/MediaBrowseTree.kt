package com.clashprojects.acoustiq.playback

import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.LibraryCatalog
import com.clashprojects.acoustiq.library.LibrarySearch
import com.clashprojects.acoustiq.library.Playlist
import com.clashprojects.acoustiq.library.SmartCollection

/** One entry of the library as a car, watch, or other media browser sees it. */
data class BrowseNode(
    val id: String,
    val title: String,
    val subtitle: String = "",
    /** Track whose cover stands for this entry. */
    val coverTrackId: Long? = null,
    val playable: Boolean = false,
    val showAsGrid: Boolean = false,
)

/** What to play for a chosen entry: a list and where in it to start, or -1 to shuffle. */
data class BrowseSelection(val tracks: List<AudioTrack>, val startIndex: Int)

/**
 * The library as a tree of ids for media browsers. A track id carries the list it was shown in,
 * so choosing a track queues that whole list.
 */
class MediaBrowseTree(
    private val catalog: LibraryCatalog,
    private val playlists: List<Playlist>,
    private val playlistTracks: suspend (Long) -> List<AudioTrack>,
) {
    suspend fun children(parentId: String): List<BrowseNode> {
        val (kind, _) = split(parentId)
        return when (kind) {
            ROOT -> listOf(
                BrowseNode(HOME, "Home"),
                BrowseNode(ALBUMS, "Albums", showAsGrid = true),
                BrowseNode(ARTISTS, "Artists"),
                BrowseNode(PLAYLISTS, "Playlists"),
            )
            RECENT -> catalog.collections[SmartCollection.RECENTLY_PLAYED].orEmpty().take(1).map { track ->
                BrowseNode(
                    id = join(TRACK, track.id.toString(), COLLECTION, SmartCollection.RECENTLY_PLAYED.name),
                    title = track.title,
                    subtitle = track.artist,
                    coverTrackId = track.id,
                    playable = true,
                )
            }
            HOME -> home()
            ALBUMS -> catalog.albums.take(MAX_ENTRIES).map { album ->
                BrowseNode(join(ALBUM, album.key), album.title, album.albumArtist, album.tracks.firstOrNull()?.id)
            }
            ARTISTS -> catalog.artists.take(MAX_ENTRIES).map { artist ->
                val albums = if (artist.albumCount == 1) "1 album" else "${artist.albumCount} albums"
                BrowseNode(join(ARTIST, artist.key), artist.name, albums, artist.tracks.firstOrNull { it.hasCover }?.id)
            }
            PLAYLISTS -> playlists.take(MAX_ENTRIES).map { playlist ->
                BrowseNode(join(PLAYLIST, playlist.id.toString()), playlist.name, trackCount(playlist.trackCount))
            }
            else -> tracksOf(parentId).let { tracks ->
                if (tracks.isEmpty()) return emptyList()
                listOf(BrowseNode(join(SHUFFLE, parentId), "Shuffle All", trackCount(tracks.size), playable = true)) +
                    tracks.take(MAX_ENTRIES).map { track ->
                        BrowseNode(
                            id = join(TRACK, track.id.toString(), parentId),
                            title = track.title,
                            subtitle = track.artist,
                            coverTrackId = track.id,
                            playable = true,
                        )
                    }
            }
        }
    }

    suspend fun select(mediaId: String): BrowseSelection? {
        val (kind, rest) = split(mediaId)
        val selection = when (kind) {
            SHUFFLE -> BrowseSelection(tracksOf(rest), -1)
            TRACK -> {
                val (trackId, parentId) = split(rest)
                val tracks = tracksOf(parentId)
                BrowseSelection(tracks, tracks.indexOfFirst { it.id.toString() == trackId }.coerceAtLeast(0))
            }
            else -> BrowseSelection(tracksOf(mediaId), 0)
        }
        return selection.takeIf { it.tracks.isNotEmpty() }
    }

    /** Voice request. The best artist or album match plays whole, and no words at all means "play something". */
    fun search(query: String): BrowseSelection? {
        if (query.isBlank()) return BrowseSelection(catalog.dailyMix, -1).takeIf { it.tracks.isNotEmpty() }
        val found = LibrarySearch(catalog.tracks, catalog.artists, catalog.albums, catalog.genres, emptyList()).find(query)
        val exactTrack = found.tracks.firstOrNull { it.title.equals(query.trim(), ignoreCase = true) }
        val tracks = when {
            exactTrack != null -> found.tracks
            found.artists.isNotEmpty() -> found.artists.first().tracks
            found.albums.isNotEmpty() -> found.albums.first().tracks
            found.tracks.isNotEmpty() -> found.tracks
            else -> found.genres.firstOrNull()?.tracks.orEmpty()
        }
        return BrowseSelection(tracks, 0).takeIf { tracks.isNotEmpty() }
    }

    private fun home(): List<BrowseNode> = buildList {
        fun add(id: String, title: String, tracks: List<AudioTrack>) {
            if (tracks.isNotEmpty()) {
                add(BrowseNode(id, title, trackCount(tracks.size), tracks.firstOrNull { it.hasCover }?.id))
            }
        }
        add(MIX, "Daily Mix", catalog.dailyMix)
        add(LIKED, "Liked Songs", catalog.tracks.filter { it.isLiked })
        for (collection in SmartCollection.entries) {
            add(join(COLLECTION, collection.name), collection.label, catalog.collections[collection].orEmpty())
        }
    }

    private suspend fun tracksOf(parentId: String): List<AudioTrack> {
        val (kind, key) = split(parentId)
        return when (kind) {
            MIX -> catalog.dailyMix
            LIKED -> catalog.tracks.filter { it.isLiked }
            COLLECTION -> catalog.collections.entries.firstOrNull { it.key.name == key }?.value.orEmpty()
            ALBUM -> catalog.lookup.albumsByKey[key]?.tracks.orEmpty()
            ARTIST -> catalog.lookup.artistsByKey[key]?.tracks.orEmpty()
            PLAYLIST -> key.toLongOrNull()?.let { playlistTracks(it) }.orEmpty()
            else -> emptyList()
        }
    }

    private fun trackCount(count: Int) = if (count == 1) "1 track" else "$count tracks"

    companion object {
        const val ROOT = "root"

        /** Holds only the last track, which the system offers to resume after a restart. */
        const val RECENT = "recent"
        private const val HOME = "home"
        private const val ALBUMS = "albums"
        private const val ARTISTS = "artists"
        private const val PLAYLISTS = "playlists"
        private const val MIX = "mix"
        private const val LIKED = "liked"
        private const val COLLECTION = "collection"
        private const val ALBUM = "album"
        private const val ARTIST = "artist"
        private const val PLAYLIST = "playlist"
        private const val TRACK = "track"
        private const val SHUFFLE = "shuffle"

        // shortcut: longer lists are cut because one binder reply holds about 1 MB, page them if that is ever missed
        private const val MAX_ENTRIES = 600

        // A character no tag contains, because album keys are made of tags.
        private const val SEPARATOR = '\u001F'

        private fun join(vararg parts: String) = parts.joinToString(SEPARATOR.toString())
        private fun split(id: String) = id.substringBefore(SEPARATOR) to id.substringAfter(SEPARATOR, "")
    }
}
