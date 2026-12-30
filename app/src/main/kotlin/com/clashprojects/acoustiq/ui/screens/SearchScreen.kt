package com.clashprojects.acoustiq.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.library.AlbumSummary
import com.clashprojects.acoustiq.library.ArtistProfile
import com.clashprojects.acoustiq.library.ArtistSummary
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.GenreSummary
import com.clashprojects.acoustiq.library.LibraryCatalog
import com.clashprojects.acoustiq.library.LibrarySearch
import com.clashprojects.acoustiq.library.LibrarySearchResults
import com.clashprojects.acoustiq.library.Playlist
import com.clashprojects.acoustiq.ui.chrome.bottomChromePadding
import com.clashprojects.acoustiq.ui.components.CoverTile
import com.clashprojects.acoustiq.ui.components.SectionTitle
import com.clashprojects.acoustiq.ui.components.TrackListRow
import com.clashprojects.acoustiq.ui.components.toArtworkModel
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import com.clashprojects.acoustiq.ui.theme.LocalWindowWidthClass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Search over everything in the library. With no query it offers recent searches and genres. */
@Composable
fun SearchScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    catalog: LibraryCatalog,
    playlists: List<Playlist>,
    artistProfiles: Map<String, ArtistProfile>,
    recentSearches: List<String>,
    onRememberSearch: (String) -> Unit,
    onClearRecentSearches: () -> Unit,
    listState: LazyListState,
    currentTrackId: Long?,
    isPlaying: Boolean,
    topInset: Dp,
    onOpenAlbum: (AlbumSummary) -> Unit,
    onAlbumHold: (AlbumSummary) -> Unit,
    onOpenArtist: (ArtistSummary) -> Unit,
    onArtistHold: (ArtistSummary) -> Unit,
    onOpenGenre: (GenreSummary) -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onPlaylistHold: (Playlist) -> Unit,
    onPlayTracks: (List<AudioTrack>, Int, Boolean) -> Unit,
    onTrackOptions: (AudioTrack, Rect?) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val columns = LocalWindowWidthClass.current.albumGridColumns
    val index by produceState<LibrarySearch?>(initialValue = null, catalog, playlists) {
        value = withContext(Dispatchers.Default) {
            LibrarySearch(catalog.tracks, catalog.artists, catalog.albums, catalog.genres, playlists)
        }
    }
    // Keeps the last results until the next ones are ready, so typing never flashes an empty page.
    val results by produceState<LibrarySearchResults?>(initialValue = null, index, query) {
        val search = index ?: return@produceState
        value = if (query.isBlank()) null else withContext(Dispatchers.Default) { search.find(query) }
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        // Coming back from a result keeps the keyboard down.
        if (query.isEmpty()) focus.requestFocus()
    }
    LaunchedEffect(query) { listState.scrollToItem(0) }

    fun <T> opening(action: (T) -> Unit): (T) -> Unit = { item ->
        onRememberSearch(query)
        action(item)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = topInset + SEARCH_BAR_HEIGHT, bottom = bottomChromePadding),
        ) {
            val found = results
            when {
                query.isBlank() || found == null -> {
                    recentSearches(recentSearches, onQueryChange, onClearRecentSearches)
                    if (catalog.genres.isNotEmpty()) {
                        item(key = "genres") { SectionTitle(title = "Browse Genres") }
                        gridRows(catalog.genres, columns, key = { "browse_${it.key}" }) { genre, modifier ->
                            GenreTile(genre = genre, onClick = { onOpenGenre(genre) }, modifier = modifier)
                        }
                    }
                }

                found.isEmpty -> item(key = "none") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 32.dp, vertical = 72.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(text = "No results", style = AcoustiQTypography.SectionTitle, color = colors.textPrimary)
                        Text(
                            text = "Nothing in your library matches \"${query.trim()}\"",
                            style = AcoustiQTypography.RowSubtitle,
                            color = colors.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                else -> {
                    if (found.artists.isNotEmpty()) {
                        resultShelf("Artists", found.artists, key = { it.key }) { artist ->
                            CoverTile(
                                title = artist.name,
                                subtitle = "",
                                model = rememberArtistImage(artist, artistProfiles[artist.key]),
                                onClick = { opening(onOpenArtist)(artist) },
                                onHold = { onArtistHold(artist) },
                                modifier = Modifier.width(108.dp),
                                shape = CircleShape,
                                fallbackIcon = Icons.Rounded.Person,
                                centered = true,
                            )
                        }
                    }
                    if (found.albums.isNotEmpty()) {
                        resultShelf("Albums", found.albums, key = { it.key }) { album ->
                            CoverTile(
                                title = album.title,
                                subtitle = album.albumArtist,
                                model = album.tracks.firstOrNull()?.toArtworkModel(),
                                onClick = { opening(onOpenAlbum)(album) },
                                onHold = { onAlbumHold(album) },
                                modifier = Modifier.width(136.dp),
                            )
                        }
                    }
                    if (found.tracks.isNotEmpty()) {
                        item(key = "tracks") { SectionTitle(title = "Tracks") }
                        itemsIndexed(found.tracks, key = { _, t -> t.id }) { idx, track ->
                            TrackListRow(
                                track = track,
                                isCurrentTrack = currentTrackId == track.id,
                                isPlaying = isPlaying,
                                onClick = {
                                    onRememberSearch(query)
                                    onPlayTracks(found.tracks, idx, false)
                                },
                                onAnchoredOptionsClick = { rect -> onTrackOptions(track, rect) },
                                onHoldOptions = { onTrackOptions(track, null) },
                                showDivider = idx < found.tracks.lastIndex,
                            )
                        }
                    }
                    if (found.playlists.isNotEmpty()) {
                        item(key = "playlists") { SectionTitle(title = "Playlists") }
                        itemsIndexed(found.playlists, key = { _, p -> "playlist_${p.id}" }) { idx, playlist ->
                            LibraryEntryRow(
                                title = playlist.name,
                                subtitle = countLabel(playlist.trackCount, "track"),
                                model = playlist.coverUri?.takeIf { it.isNotBlank() },
                                fallbackIcon = Icons.AutoMirrored.Rounded.QueueMusic,
                                onClick = { opening(onOpenPlaylist)(playlist) },
                                onHold = { onPlaylistHold(playlist) },
                                showDivider = idx < found.playlists.lastIndex,
                            )
                        }
                    }
                    if (found.genres.isNotEmpty()) {
                        item(key = "found_genres") { SectionTitle(title = "Genres") }
                        gridRows(found.genres, columns, key = { "genre_${it.key}" }) { genre, modifier ->
                            GenreTile(genre = genre, onClick = { opening(onOpenGenre)(genre) }, modifier = modifier)
                        }
                    }
                }
            }
        }

        SearchBar(
            query = query,
            onQueryChange = onQueryChange,
            onSubmit = { onRememberSearch(query) },
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.canvas)
                .pointerInput(Unit) {}
                .padding(start = 20.dp, end = 20.dp, top = topInset + 8.dp, bottom = 8.dp),
            fieldModifier = Modifier.focusRequester(focus),
        )
    }
}

private fun LazyListScope.recentSearches(
    searches: List<String>,
    onPick: (String) -> Unit,
    onClear: () -> Unit,
) {
    if (searches.isEmpty()) return
    item(key = "recent") { SectionTitle(title = "Recent Searches", actionLabel = "Clear", onAction = onClear) }
    items(searches, key = { "recent_$it" }) { search ->
        val colors = LocalAcoustiQColors.current
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onPick(search) }
                .padding(horizontal = 20.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(Icons.Rounded.History, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(20.dp))
            Text(
                text = search,
                style = AcoustiQTypography.RowTitle,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun <T> LazyListScope.resultShelf(
    title: String,
    results: List<T>,
    key: (T) -> Any,
    tile: @Composable (T) -> Unit,
) {
    item(key = "shelf_$title") {
        SectionTitle(title = title)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(results, key = key) { tile(it) }
        }
    }
}

@Composable
private fun SearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier,
    fieldModifier: Modifier,
) {
    val colors = LocalAcoustiQColors.current
    val focusManager = LocalFocusManager.current
    Box(modifier = modifier) {
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = fieldModifier.fillMaxWidth(),
            singleLine = true,
            textStyle = AcoustiQTypography.RowTitle.copy(fontSize = 16.sp, color = colors.textPrimary),
            cursorBrush = SolidColor(colors.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    onSubmit()
                    focusManager.clearFocus()
                },
            ),
            decorationBox = { field ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(colors.surfaceElevated)
                        .padding(start = 16.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(22.dp))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Songs, artists, albums, genres",
                                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 16.sp),
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        field()
                    }
                    if (query.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button) { onQueryChange("") },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            },
        )
    }
}

private val SEARCH_BAR_HEIGHT = 68.dp
