package com.clashprojects.acoustiq.ui.shell

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.clashprojects.acoustiq.library.AlbumSummary
import com.clashprojects.acoustiq.library.ArtistSummary
import com.clashprojects.acoustiq.library.AudioFolder
import com.clashprojects.acoustiq.library.AudioFormat
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.LibraryFormatFilter
import com.clashprojects.acoustiq.library.LibraryOrganizer
import com.clashprojects.acoustiq.library.LibrarySortOption
import com.clashprojects.acoustiq.library.Playlist
import com.clashprojects.acoustiq.playback.PlaybackController
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import com.clashprojects.acoustiq.ui.chrome.AcoustiQBottomChrome
import com.clashprojects.acoustiq.ui.chrome.AcoustiQChromeCircleButton
import com.clashprojects.acoustiq.ui.chrome.AcoustiQTab
import com.clashprojects.acoustiq.ui.chrome.BottomChromeMetrics
import com.clashprojects.acoustiq.ui.chrome.DockScrollState
import com.clashprojects.acoustiq.ui.chrome.LocalAppBackdrop
import com.clashprojects.acoustiq.ui.chrome.LocalBottomChromeInset
import com.clashprojects.acoustiq.ui.chrome.LocalGlassMode
import com.clashprojects.acoustiq.ui.chrome.LocalGlassPerformanceMode
import com.clashprojects.acoustiq.ui.chrome.ProgressiveEdgeScrim
import com.clashprojects.acoustiq.ui.chrome.bottomChromePadding
import com.clashprojects.acoustiq.ui.chrome.computeBottomChromeInsetDp
import com.clashprojects.acoustiq.ui.chrome.isLiquidGlassSupported
import com.clashprojects.acoustiq.ui.components.AddToPlaylistSheet
import com.clashprojects.acoustiq.ui.components.AnimatedNullableOverlay
import com.clashprojects.acoustiq.ui.components.AnimatedOverlayPresence
import com.clashprojects.acoustiq.ui.components.AppearancePreviewSheet
import com.clashprojects.acoustiq.ui.components.AudioOutputSheet
import com.clashprojects.acoustiq.ui.components.CollectionContextMenu
import com.clashprojects.acoustiq.ui.components.ConfirmActionDialog
import com.clashprojects.acoustiq.ui.components.CreateOrRenamePlaylistDialog
import com.clashprojects.acoustiq.ui.components.DirectoryPickerSheet
import com.clashprojects.acoustiq.ui.components.EditPlaylistMetadataDialog
import com.clashprojects.acoustiq.ui.components.PickTrackForPlaylistSheet
import com.clashprojects.acoustiq.ui.components.ProvideOverArtPolarity
import com.clashprojects.acoustiq.ui.components.QueueSheet
import com.clashprojects.acoustiq.ui.components.SignalPathDialog
import com.clashprojects.acoustiq.ui.components.SortFilterSheet
import com.clashprojects.acoustiq.ui.components.TrackOptionsSheet
import com.clashprojects.acoustiq.ui.components.toArtworkModel
import com.clashprojects.acoustiq.ui.screens.AlbumDetailView
import com.clashprojects.acoustiq.ui.screens.ArtistDetailView
import com.clashprojects.acoustiq.ui.screens.FolderDetailView
import com.clashprojects.acoustiq.ui.screens.HomeScreen
import com.clashprojects.acoustiq.ui.screens.LibraryScreen
import com.clashprojects.acoustiq.ui.screens.LibrarySubTab
import com.clashprojects.acoustiq.ui.screens.LikedSongsDetailView
import com.clashprojects.acoustiq.ui.screens.NowPlayingScreen
import com.clashprojects.acoustiq.ui.screens.PlaylistDetailView
import com.clashprojects.acoustiq.ui.theme.AccentPreset
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.AppearanceState
import com.clashprojects.acoustiq.ui.theme.GlassMode
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import com.clashprojects.acoustiq.ui.theme.ThemeMode
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private enum class InspectSubTab(val label: String) {
    TRACK("Track"),
    AUDIT("Audit"),
    DUPLICATES("Duplicates"),
}

private sealed interface LibraryDetailRoute {
    data object LikedSongs : LibraryDetailRoute
    data class Album(val key: String) : LibraryDetailRoute
    data class Artist(val key: String) : LibraryDetailRoute
    data class Folder(val stack: List<String>) : LibraryDetailRoute
    data class PlaylistDetail(val playlistId: Long) : LibraryDetailRoute
}

@Composable
fun AcoustiQAppShell(
    controller: PlaybackController,
    appearance: AppearanceState,
    hasAudioPermission: Boolean,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectAccent: (AccentPreset) -> Unit,
    onSelectGlassMode: (GlassMode) -> Unit,
    onToggleProgressiveBlur: (Boolean) -> Unit,
    onToggleAutoFoldDock: (Boolean) -> Unit,
    onToggleDynamicTint: (Boolean) -> Unit,
    onChangeLyricsFontScale: (Float) -> Unit = {},
    onChangeLyricsCentered: (Boolean) -> Unit = {},
    onChangeLyricsStyle: (String) -> Unit = {},
    onRequestBluetoothPermission: () -> Unit = {},
    onScanOrGrantAudio: () -> Unit,
    onOpenSystemFiles: () -> Unit = {},
    onPlayTracks: (List<AudioTrack>, Int, Boolean) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val scope = rememberCoroutineScope()
    val tracks by controller.libraryRepository.tracks.collectAsStateWithLifecycle(initialValue = emptyList())
    val likedTracks by controller.libraryRepository.likedTracks.collectAsStateWithLifecycle(initialValue = emptyList())
    val artistProfiles by controller.libraryRepository.artistProfiles.collectAsStateWithLifecycle(initialValue = emptyMap())
    val scanState by controller.libraryRepository.scanState.collectAsStateWithLifecycle()
    val folders by controller.libraryRepository.folderTree.collectAsStateWithLifecycle(initialValue = emptyList())
    val playlists by controller.libraryRepository.playlists.collectAsStateWithLifecycle(initialValue = emptyList())
    val currentTrack by controller.currentTrack.collectAsStateWithLifecycle()
    val isPlaying by remember(controller) {
        controller.snapshot.map { it.isPlaying }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)

    var selectedTab by remember { mutableStateOf(AcoustiQTab.HOME) }
    var librarySubTab by remember { mutableStateOf(LibrarySubTab.TRACKS) }
    var detailRoute by remember { mutableStateOf<LibraryDetailRoute?>(null) }

    var sortOption by remember { mutableStateOf(LibrarySortOption.TITLE) }
    var sortAscending by remember { mutableStateOf(true) }
    var formatFilter by remember { mutableStateOf(LibraryFormatFilter.ALL) }

    var isSearchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    var showSettingsSheet by remember { mutableStateOf(false) }
    var showNowPlaying by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showAudioOutputSheet by remember { mutableStateOf(false) }
    var showSignalPathModal by remember { mutableStateOf(false) }
    var showDirectoryPicker by remember { mutableStateOf(false) }
    var showSortFilterSheet by remember { mutableStateOf(false) }
    var sortFilterAnchor by remember { mutableStateOf<Rect?>(null) }
    var selectedTrackForOptions by remember { mutableStateOf<Pair<AudioTrack, Rect?>?>(null) }
    var heldAlbum by remember { mutableStateOf<AlbumSummary?>(null) }
    var heldArtist by remember { mutableStateOf<ArtistSummary?>(null) }
    var heldPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var playlistPendingDelete by remember { mutableStateOf<Playlist?>(null) }
    var trackPendingDelete by remember { mutableStateOf<AudioTrack?>(null) }
    var trackForPlaylistAdd by remember { mutableStateOf<AudioTrack?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var pendingTrackForNewPlaylist by remember { mutableStateOf<AudioTrack?>(null) }
    var editingPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var pickTracksPlaylist by remember { mutableStateOf<Playlist?>(null) }

    val homeListState = rememberLazyListState()
    val libraryListState = rememberLazyListState()
    val detailListState = rememberLazyListState()
    val searchListState = rememberLazyListState()
    val inspectScrollState = rememberScrollState()

    val albums = remember(tracks) { LibraryOrganizer.buildAlbums(tracks) }
    val artists = remember(tracks) { LibraryOrganizer.buildArtists(tracks) }

    val rawScrollBlurFraction by remember(selectedTab, isSearchActive, detailRoute) {
        derivedStateOf {
            when {
                isSearchActive -> listScrollBlurFraction(searchListState)
                selectedTab == AcoustiQTab.HOME -> listScrollBlurFraction(homeListState)
                selectedTab == AcoustiQTab.LIBRARY && detailRoute != null -> listScrollBlurFraction(detailListState)
                selectedTab == AcoustiQTab.LIBRARY -> listScrollBlurFraction(libraryListState)
                else -> (inspectScrollState.value / 48f).coerceIn(0f, 1f)
            }
        }
    }
    val dockScrollState = remember { DockScrollState() }
    val topBlurFraction by animateFloatAsState(
        targetValue = rawScrollBlurFraction,
        label = "topEdgeBlurFraction",
    )
    val settingsHeaderVisible = detailRoute == null &&
        !isSearchActive &&
        (rawScrollBlurFraction < 0.25f || !dockScrollState.folded)
    val settingsReveal by animateFloatAsState(
        targetValue = if (settingsHeaderVisible) 1f else 0f,
        label = "settingsHeaderReveal",
    )

    val glassActive = appearance.isLiquidGlass && isLiquidGlassSupported()
    val backdrop = rememberLayerBackdrop()
    val playerBackdrop = rememberLayerBackdrop()

    val navBottomDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val statusTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInsetDp = computeBottomChromeInsetDp(
        navBarBottomDp = navBottomDp.value,
        hasMiniPlayer = currentTrack != null,
    ).dp

    val filteredSearchTracks = remember(tracks, searchQuery, isSearchActive) {
        if (!isSearchActive) emptyList()
        else LibraryOrganizer.filterTracks(tracks, LibraryFormatFilter.ALL, searchQuery)
    }

    LaunchedEffect(selectedTab) {
        dockScrollState.expand()
    }

    BackHandler(enabled = isSearchActive || (selectedTab == AcoustiQTab.LIBRARY && detailRoute != null)) {
        if (isSearchActive) {
            isSearchActive = false
            searchQuery = ""
            dockScrollState.expand()
            return@BackHandler
        }
        val currentDetail = detailRoute
        if (currentDetail is LibraryDetailRoute.Folder && currentDetail.stack.size > 1) {
            detailRoute = LibraryDetailRoute.Folder(currentDetail.stack.dropLast(1))
        } else {
            detailRoute = null
        }
        dockScrollState.expand()
    }

    CompositionLocalProvider(
        LocalBottomChromeInset provides bottomInsetDp,
        LocalAppBackdrop provides when {
            !glassActive -> null
            showNowPlaying && currentTrack != null -> playerBackdrop
            else -> backdrop
        },
        LocalGlassMode provides appearance.glassMode,
        LocalGlassPerformanceMode provides appearance.betterGlassPerformance,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.canvas),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (glassActive) Modifier.layerBackdrop(backdrop) else Modifier)
                    .background(colors.canvas)
                    .nestedScroll(dockScrollState.nestedScrollConnection),
            ) {
                when {
                    isSearchActive -> LibraryScreen(
                        title = "Search",
                        subTab = LibrarySubTab.TRACKS,
                        onSelectSubTab = {},
                        tracks = filteredSearchTracks,
                        folders = folders,
                        playlists = playlists,
                        artistProfiles = artistProfiles,
                        listState = searchListState,
                        searchQuery = searchQuery,
                        showSearchInput = true,
                        onSearchQueryChange = { searchQuery = it },
                        sortOption = sortOption,
                        sortAscending = sortAscending,
                        formatFilter = LibraryFormatFilter.ALL,
                        currentTrackId = currentTrack?.id,
                        isPlaying = isPlaying,
                        hasAudioPermission = hasAudioPermission,
                        topInset = statusTopDp,
                        onRescan = onScanOrGrantAudio,
                        onOpenDirectoryPicker = { showDirectoryPicker = true },
                        onOpenSystemFiles = onOpenSystemFiles,
                        onOpenSortSheet = {},
                        onCreatePlaylist = { showCreatePlaylistDialog = true },
                        onOpenLikedSongs = {},
                        onOpenAlbum = {},
                        onOpenArtist = {},
                        onOpenFolder = {},
                        onOpenPlaylist = {},
                        onPlayTracks = onPlayTracks,
                        onTrackOptions = { track, anchor -> selectedTrackForOptions = track to anchor },
                    )

                    selectedTab == AcoustiQTab.HOME -> HomeScreen(
                        controller = controller,
                        tracks = tracks,
                        listState = homeListState,
                        currentTrack = currentTrack,
                        isPlaying = isPlaying,
                        hasAudioPermission = hasAudioPermission,
                        topInset = statusTopDp,
                        onOpenSignalPath = { showSignalPathModal = true },
                        onOpenNowPlaying = { showNowPlaying = true },
                        onOpenLikedSongs = {
                            selectedTab = AcoustiQTab.LIBRARY
                            librarySubTab = LibrarySubTab.TRACKS
                            detailRoute = LibraryDetailRoute.LikedSongs
                            dockScrollState.expand()
                        },
                        onOpenAlbum = { album ->
                            selectedTab = AcoustiQTab.LIBRARY
                            librarySubTab = LibrarySubTab.ALBUMS
                            detailRoute = LibraryDetailRoute.Album(album.key)
                            dockScrollState.expand()
                        },
                        onAlbumHold = { album -> heldAlbum = album },
                        onScanOrGrant = onScanOrGrantAudio,
                        onPlayTracks = onPlayTracks,
                        onTrackOptions = { track, anchor -> selectedTrackForOptions = track to anchor },
                    )

                    selectedTab == AcoustiQTab.LIBRARY -> {
                        val activeDetail = detailRoute
                        when (activeDetail) {
                            LibraryDetailRoute.LikedSongs -> LikedSongsDetailView(
                                tracks = likedTracks,
                                listState = detailListState,
                                currentTrackId = currentTrack?.id,
                                isPlaying = isPlaying,
                                topInset = statusTopDp,
                                onBack = { detailRoute = null },
                                onPlayTracks = onPlayTracks,
                                onTrackOptions = { track, anchor -> selectedTrackForOptions = track to anchor },
                            )

                            is LibraryDetailRoute.Album -> {
                                val album = albums.firstOrNull { it.key == activeDetail.key }
                                if (album != null) {
                                    AlbumDetailView(
                                        album = album,
                                        listState = detailListState,
                                        currentTrackId = currentTrack?.id,
                                        isPlaying = isPlaying,
                                        topInset = statusTopDp,
                                        onBack = { detailRoute = null },
                                        onPlayTracks = onPlayTracks,
                                        onTrackOptions = { track, anchor -> selectedTrackForOptions = track to anchor },
                                    )
                                } else {
                                    detailRoute = null
                                }
                            }

                            is LibraryDetailRoute.Artist -> {
                                val artist = artists.firstOrNull { it.key == activeDetail.key }
                                if (artist != null) {
                                    ArtistDetailView(
                                        artist = artist,
                                        profile = artistProfiles[artist.key],
                                        listState = detailListState,
                                        currentTrackId = currentTrack?.id,
                                        isPlaying = isPlaying,
                                        topInset = statusTopDp,
                                        onBack = { detailRoute = null },
                                        onSaveProfile = { customImageUri, bio ->
                                            scope.launch {
                                                controller.libraryRepository.saveArtistProfile(
                                                    artistKey = artist.key,
                                                    displayName = artist.name,
                                                    customImageUri = customImageUri,
                                                    bio = bio,
                                                )
                                            }
                                        },
                                        onOpenAlbum = { album ->
                                            detailRoute = LibraryDetailRoute.Album(album.key)
                                        },
                                        onPlayTracks = onPlayTracks,
                                        onTrackOptions = { track, anchor -> selectedTrackForOptions = track to anchor },
                                    )
                                } else {
                                    detailRoute = null
                                }
                            }

                            is LibraryDetailRoute.Folder -> {
                                val currentFolderPath = activeDetail.stack.lastOrNull()
                                val folder = currentFolderPath?.let { findFolderByPath(folders, it) }
                                if (folder != null) {
                                    FolderDetailView(
                                        folder = folder,
                                        allTracks = tracks,
                                        listState = detailListState,
                                        currentTrackId = currentTrack?.id,
                                        isPlaying = isPlaying,
                                        topInset = statusTopDp,
                                        onBack = {
                                            if (activeDetail.stack.size > 1) {
                                                detailRoute = LibraryDetailRoute.Folder(activeDetail.stack.dropLast(1))
                                            } else {
                                                detailRoute = null
                                            }
                                        },
                                        onOpenSubFolder = { sub ->
                                            detailRoute = LibraryDetailRoute.Folder(activeDetail.stack + sub.path)
                                        },
                                        onPlayTracks = onPlayTracks,
                                        onTrackOptions = { track, anchor -> selectedTrackForOptions = track to anchor },
                                    )
                                } else {
                                    detailRoute = null
                                }
                            }

                            is LibraryDetailRoute.PlaylistDetail -> {
                                val playlist = playlists.firstOrNull { it.id == activeDetail.playlistId }
                                if (playlist != null) {
                                    val playlistTracks by remember(playlist.id) {
                                        controller.libraryRepository.observePlaylistTracks(playlist.id)
                                    }.collectAsStateWithLifecycle(initialValue = emptyList())

                                    PlaylistDetailView(
                                        playlist = playlist,
                                        tracks = playlistTracks,
                                        listState = detailListState,
                                        currentTrackId = currentTrack?.id,
                                        isPlaying = isPlaying,
                                        topInset = statusTopDp,
                                        onBack = { detailRoute = null },
                                        onEditPlaylist = { editingPlaylist = playlist },
                                        onDeletePlaylist = {
                                            scope.launch {
                                                controller.libraryRepository.deletePlaylist(playlist.id)
                                                detailRoute = null
                                            }
                                        },
                                        onAddTracks = { pickTracksPlaylist = playlist },
                                        onMoveTrack = { track, newPos ->
                                            scope.launch {
                                                controller.libraryRepository.reorderPlaylistTrack(playlist.id, track.id, newPos)
                                            }
                                        },
                                        onRemoveTrack = { track ->
                                            scope.launch {
                                                controller.libraryRepository.removeTrackFromPlaylist(playlist.id, track.id)
                                            }
                                        },
                                        onPlayTracks = onPlayTracks,
                                        onTrackOptions = { track, anchor -> selectedTrackForOptions = track to anchor },
                                    )
                                } else {
                                    detailRoute = null
                                }
                            }

                            null -> LibraryScreen(
                                title = "Library",
                                subTab = librarySubTab,
                                onSelectSubTab = { librarySubTab = it },
                                tracks = tracks,
                                folders = folders,
                                playlists = playlists,
                                artistProfiles = artistProfiles,
                                listState = libraryListState,
                                searchQuery = "",
                                showSearchInput = false,
                                onSearchQueryChange = {},
                                sortOption = sortOption,
                                sortAscending = sortAscending,
                                formatFilter = formatFilter,
                                currentTrackId = currentTrack?.id,
                                isPlaying = isPlaying,
                                hasAudioPermission = hasAudioPermission,
                                topInset = statusTopDp,
                                onRescan = onScanOrGrantAudio,
                                onOpenDirectoryPicker = { showDirectoryPicker = true },
                                onOpenSystemFiles = onOpenSystemFiles,
                                onOpenSortSheet = { anchor ->
                                    sortFilterAnchor = anchor
                                    showSortFilterSheet = true
                                },
                                onCreatePlaylist = { showCreatePlaylistDialog = true },
                                onOpenLikedSongs = { detailRoute = LibraryDetailRoute.LikedSongs },
                                onOpenAlbum = { album ->
                                    detailRoute = LibraryDetailRoute.Album(album.key)
                                },
                                onAlbumHold = { album -> heldAlbum = album },
                                onOpenArtist = { artist ->
                                    detailRoute = LibraryDetailRoute.Artist(artist.key)
                                },
                                onArtistHold = { artist -> heldArtist = artist },
                                onOpenFolder = { folder ->
                                    detailRoute = LibraryDetailRoute.Folder(listOf(folder.path))
                                },
                                onOpenPlaylist = { playlist ->
                                    detailRoute = LibraryDetailRoute.PlaylistDetail(playlist.id)
                                },
                                onPlaylistHold = { playlist -> heldPlaylist = playlist },
                                onPlayTracks = onPlayTracks,
                                onTrackOptions = { track, anchor -> selectedTrackForOptions = track to anchor },
                            )
                        }
                    }

                    else -> InspectTabContent(
                        tracks = tracks,
                        scrollState = inspectScrollState,
                        topInset = statusTopDp,
                    )
                }
            }

            ProgressiveEdgeScrim(
                enabled = appearance.progressiveBlurEnabled,
                isTop = true,
                height = statusTopDp + 58.dp,
                glassMode = appearance.glassMode,
                topBlurFraction = topBlurFraction,
                modifier = Modifier.align(Alignment.TopCenter),
            )
            ProgressiveEdgeScrim(
                enabled = appearance.progressiveBlurEnabled,
                isTop = false,
                height = bottomInsetDp * 1.15f,
                glassMode = appearance.glassMode,
                modifier = Modifier.align(Alignment.BottomCenter),
            )

            if (settingsReveal > 0.02f) {
                AcoustiQChromeCircleButton(
                    onClick = { showSettingsSheet = true },
                    glassMode = appearance.glassMode,
                    size = 44.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(top = 10.dp, end = 18.dp)
                        .graphicsLayer {
                            alpha = settingsReveal
                            translationY = -(1f - settingsReveal) * 14.dp.toPx()
                        },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Settings",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            AcoustiQBottomChrome(
                controller = controller,
                selectedTab = selectedTab,
                isSearchActive = isSearchActive,
                hasActiveTrack = currentTrack != null,
                autoFoldDock = appearance.autoFoldDock,
                scrollState = dockScrollState,
                glassMode = appearance.glassMode,
                onSelectTab = { tab ->
                    isSearchActive = false
                    searchQuery = ""
                    if (tab != AcoustiQTab.LIBRARY) {
                        detailRoute = null
                    }
                    selectedTab = tab
                    dockScrollState.expand()
                },
                onToggleSearch = {
                    isSearchActive = !isSearchActive
                    if (!isSearchActive) {
                        searchQuery = ""
                        dockScrollState.expand()
                    }
                },
                onOpenNowPlaying = { showNowPlaying = true },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        start = BottomChromeMetrics.HORIZONTAL_MARGIN,
                        end = BottomChromeMetrics.HORIZONTAL_MARGIN,
                        bottom = navBottomDp + BottomChromeMetrics.CHROME_GAP,
                    ),
            )

            if (showNowPlaying && currentTrack != null) {
                NowPlayingScreen(
                    controller = controller,
                    appearance = appearance,
                    playerBackdrop = if (glassActive) playerBackdrop else null,
                    onChangeLyricsFontScale = onChangeLyricsFontScale,
                    onChangeLyricsCentered = onChangeLyricsCentered,
                    onChangeLyricsStyle = onChangeLyricsStyle,
                    onOpenSignalPath = { showSignalPathModal = true },
                    onOpenAudioOutput = {
                        onRequestBluetoothPermission()
                        controller.refreshAudioOutputs()
                        showAudioOutputSheet = true
                    },
                    onOpenQueueSheet = { showQueueSheet = true },
                    onOpenTrackOptions = { track, anchor -> selectedTrackForOptions = track to anchor },
                    onClose = { showNowPlaying = false },
                )
            }
        }

        AnimatedOverlayPresence(visible = showSettingsSheet) {
            AppearancePreviewSheet(
                appearance = appearance,
                onSelectTheme = onSelectThemeMode,
                onSelectAccent = onSelectAccent,
                onSelectGlassMode = onSelectGlassMode,
                onToggleProgressiveBlur = onToggleProgressiveBlur,
                onToggleAutoFoldDock = onToggleAutoFoldDock,
                onToggleDynamicTint = onToggleDynamicTint,
                onDismiss = { showSettingsSheet = false },
            )
        }

        val overNowPlaying = showNowPlaying && currentTrack != null

        ProvideOverArtPolarity(
            overNowPlaying = overNowPlaying,
            accentPreset = appearance.accentPreset,
        ) {
            AnimatedOverlayPresence(visible = showAudioOutputSheet) {
                val availableOutputs by controller.availableOutputs.collectAsStateWithLifecycle()
                val signalPath by controller.signalPath.collectAsStateWithLifecycle()
                AudioOutputSheet(
                    availableOutputs = availableOutputs,
                    signalPath = signalPath,
                    onRefreshOutputs = {
                        onRequestBluetoothPermission()
                        controller.refreshAudioOutputs()
                    },
                    onOpenSignalPath = {
                        showAudioOutputSheet = false
                        showSignalPathModal = true
                    },
                    onDismiss = { showAudioOutputSheet = false },
                )
            }

            AnimatedOverlayPresence(visible = showSignalPathModal) {
                val snapshot by controller.snapshot.collectAsStateWithLifecycle()
                val signalPath by controller.signalPath.collectAsStateWithLifecycle()
                val xRayMetrics by controller.xRayMetrics.collectAsStateWithLifecycle()
                SignalPathDialog(
                    signalPath = signalPath,
                    isPlaying = snapshot.isPlaying,
                    xRayMetrics = xRayMetrics,
                    onInspectTrack = {
                        showSignalPathModal = false
                        showNowPlaying = false
                        isSearchActive = false
                        selectedTab = AcoustiQTab.INSPECT
                        dockScrollState.expand()
                    },
                    onDismiss = { showSignalPathModal = false },
                )
            }

            AnimatedOverlayPresence(visible = showQueueSheet) {
                val queueState by controller.queueState.collectAsStateWithLifecycle()
                QueueSheet(
                    queueState = queueState,
                    onJumpToIndex = { controller.jumpToQueueIndex(it) },
                    onMoveItem = { from, to -> controller.moveQueueTrack(from, to) },
                    onRemoveItem = { controller.removeQueueTrackAt(it) },
                    onToggleShuffle = { controller.toggleShuffle() },
                    onCycleRepeat = { controller.cycleRepeatMode() },
                    onDismiss = { showQueueSheet = false },
                )
            }
        }

        AnimatedOverlayPresence(visible = showDirectoryPicker) {
            DirectoryPickerSheet(
                scanState = scanState,
                onRescanFolder = onScanOrGrantAudio,
                onImportM3u = { m3uFile ->
                    scope.launch {
                        val (plId, _) = controller.libraryRepository.importM3uFile(m3uFile)
                        selectedTab = AcoustiQTab.LIBRARY
                        librarySubTab = LibrarySubTab.PLAYLISTS
                        detailRoute = LibraryDetailRoute.PlaylistDetail(plId)
                    }
                },
                onOpenSystemFiles = onOpenSystemFiles,
                onDismiss = { showDirectoryPicker = false },
            )
        }

        AnimatedOverlayPresence(visible = showSortFilterSheet) {
            SortFilterSheet(
                sortOption = sortOption,
                ascending = sortAscending,
                formatFilter = formatFilter,
                anchorBounds = sortFilterAnchor,
                showFormatFilter = librarySubTab == LibrarySubTab.TRACKS && !isSearchActive,
                onSelectSort = { opt, asc ->
                    sortOption = opt
                    sortAscending = asc
                },
                onSelectFormatFilter = { formatFilter = it },
                onDismiss = { showSortFilterSheet = false },
            )
        }

        ProvideOverArtPolarity(
            overNowPlaying = overNowPlaying,
            accentPreset = appearance.accentPreset,
        ) {
            AnimatedNullableOverlay(value = selectedTrackForOptions) { (track, anchorBounds) ->
                val liveTrack = tracks.firstOrNull { it.id == track.id } ?: track
                val matchingAlbum = remember(liveTrack.id, albums) {
                    albums.firstOrNull { album -> album.tracks.any { it.id == liveTrack.id } }
                }
                val matchingArtist = remember(liveTrack.id, artists) {
                    artists.firstOrNull { artist -> artist.tracks.any { it.id == liveTrack.id } }
                }
                TrackOptionsSheet(
                    track = liveTrack,
                    isCurrentlyPlaying = liveTrack.id == currentTrack?.id,
                    anchorBounds = anchorBounds,
                    onPlay = {
                        val idx = tracks.indexOfFirst { it.id == liveTrack.id }.coerceAtLeast(0)
                        onPlayTracks(tracks, idx, false)
                        selectedTrackForOptions = null
                    },
                    onToggleLike = {
                        controller.toggleLikeTrack(liveTrack)
                        selectedTrackForOptions = null
                    },
                    onPlayNext = {
                        controller.enqueueNext(liveTrack)
                        selectedTrackForOptions = null
                    },
                    onAddToQueue = {
                        controller.enqueueEnd(liveTrack)
                        selectedTrackForOptions = null
                    },
                    onAddToPlaylist = {
                        selectedTrackForOptions = null
                        trackForPlaylistAdd = liveTrack
                    },
                    onOpenAlbum = matchingAlbum?.let { album ->
                        {
                            selectedTrackForOptions = null
                            showNowPlaying = false
                            isSearchActive = false
                            selectedTab = AcoustiQTab.LIBRARY
                            librarySubTab = LibrarySubTab.ALBUMS
                            detailRoute = LibraryDetailRoute.Album(album.key)
                            dockScrollState.expand()
                        }
                    },
                    onOpenArtist = matchingArtist?.let { artist ->
                        {
                            selectedTrackForOptions = null
                            showNowPlaying = false
                            isSearchActive = false
                            selectedTab = AcoustiQTab.LIBRARY
                            librarySubTab = LibrarySubTab.ARTISTS
                            detailRoute = LibraryDetailRoute.Artist(artist.key)
                            dockScrollState.expand()
                        }
                    },
                    onInspectDetails = {
                        selectedTrackForOptions = null
                        showNowPlaying = false
                        isSearchActive = false
                        selectedTab = AcoustiQTab.INSPECT
                        dockScrollState.expand()
                    },
                    onDeleteTrack = {
                        selectedTrackForOptions = null
                        trackPendingDelete = liveTrack
                    },
                    onDismiss = { selectedTrackForOptions = null },
                )
            }

            trackPendingDelete?.let { pending ->
                ConfirmActionDialog(
                    title = "Delete audio file?",
                    message = "\"${pending.title}\" will be removed from your library and deleted from storage if permitted.",
                    confirmLabel = "Delete",
                    destructive = true,
                    onConfirm = {
                        controller.deleteTrack(pending)
                    },
                    onDismiss = { trackPendingDelete = null },
                )
            }
        }

        AnimatedNullableOverlay(value = heldAlbum) { album ->
            val trackWord = if (album.trackCount == 1) "track" else "tracks"
            CollectionContextMenu(
                title = album.title,
                subtitle = "${album.albumArtist} · ${album.trackCount} $trackWord",
                artworkModel = album.tracks.firstOrNull()?.toArtworkModel(),
                fallbackIcon = Icons.Rounded.Album,
                onPlay = { onPlayTracks(album.tracks, 0, false) },
                onShuffle = { onPlayTracks(album.tracks, -1, true) },
                onAddToQueue = { album.tracks.forEach { controller.enqueueEnd(it) } },
                onOpen = {
                    isSearchActive = false
                    selectedTab = AcoustiQTab.LIBRARY
                    librarySubTab = LibrarySubTab.ALBUMS
                    detailRoute = LibraryDetailRoute.Album(album.key)
                    dockScrollState.expand()
                },
                onDismiss = { heldAlbum = null },
            )
        }

        AnimatedNullableOverlay(value = heldArtist) { artist ->
            val trackWord = if (artist.trackCount == 1) "track" else "tracks"
            val profile = artistProfiles[artist.key]
            val artModel: Any? = profile?.customImageUri?.takeIf { it.isNotBlank() }
                ?: artist.tracks.firstOrNull { it.hasCover }?.toArtworkModel()
            CollectionContextMenu(
                title = artist.name,
                subtitle = "${artist.trackCount} $trackWord",
                artworkModel = artModel,
                fallbackIcon = Icons.Rounded.Person,
                isCircleArt = true,
                onPlay = { onPlayTracks(artist.tracks, 0, false) },
                onShuffle = { onPlayTracks(artist.tracks, -1, true) },
                onAddToQueue = { artist.tracks.forEach { controller.enqueueEnd(it) } },
                onOpen = {
                    isSearchActive = false
                    selectedTab = AcoustiQTab.LIBRARY
                    librarySubTab = LibrarySubTab.ARTISTS
                    detailRoute = LibraryDetailRoute.Artist(artist.key)
                    dockScrollState.expand()
                },
                onDismiss = { heldArtist = null },
            )
        }

        AnimatedNullableOverlay(value = heldPlaylist) { playlist ->
            val playlistTracks by remember(playlist.id) {
                controller.libraryRepository.observePlaylistTracks(playlist.id)
            }.collectAsStateWithLifecycle(initialValue = emptyList())
            val trackWord = if (playlist.trackCount == 1) "track" else "tracks"
            CollectionContextMenu(
                title = playlist.name,
                subtitle = "${playlist.trackCount} $trackWord",
                artworkModel = playlist.coverUri?.takeIf { it.isNotBlank() },
                fallbackIcon = Icons.AutoMirrored.Rounded.QueueMusic,
                onPlay = {
                    scope.launch {
                        val loaded = playlistTracks.ifEmpty {
                            controller.libraryRepository.observePlaylistTracks(playlist.id).first()
                        }
                        if (loaded.isNotEmpty()) onPlayTracks(loaded, 0, false)
                    }
                },
                onShuffle = {
                    scope.launch {
                        val loaded = playlistTracks.ifEmpty {
                            controller.libraryRepository.observePlaylistTracks(playlist.id).first()
                        }
                        if (loaded.isNotEmpty()) onPlayTracks(loaded, -1, true)
                    }
                },
                onAddToQueue = {
                    scope.launch {
                        val loaded = playlistTracks.ifEmpty {
                            controller.libraryRepository.observePlaylistTracks(playlist.id).first()
                        }
                        loaded.forEach { controller.enqueueEnd(it) }
                    }
                },
                onOpen = {
                    isSearchActive = false
                    selectedTab = AcoustiQTab.LIBRARY
                    librarySubTab = LibrarySubTab.PLAYLISTS
                    detailRoute = LibraryDetailRoute.PlaylistDetail(playlist.id)
                    dockScrollState.expand()
                },
                onEdit = { editingPlaylist = playlist },
                onDelete = { playlistPendingDelete = playlist },
                onDismiss = { heldPlaylist = null },
            )
        }

        playlistPendingDelete?.let { pending ->
            ConfirmActionDialog(
                title = "Delete playlist?",
                message = "This will permanently remove \"${pending.name}\". Audio files on your device will not be deleted.",
                confirmLabel = "Delete",
                destructive = true,
                onConfirm = {
                    scope.launch {
                        controller.libraryRepository.deletePlaylist(pending.id)
                        if ((detailRoute as? LibraryDetailRoute.PlaylistDetail)?.playlistId == pending.id) {
                            detailRoute = null
                        }
                    }
                },
                onDismiss = { playlistPendingDelete = null },
            )
        }

        ProvideOverArtPolarity(
            overNowPlaying = overNowPlaying,
            accentPreset = appearance.accentPreset,
        ) {
            AnimatedNullableOverlay(value = trackForPlaylistAdd) { track ->
                AddToPlaylistSheet(
                    track = track,
                    playlists = playlists,
                    onSelectPlaylist = { pl ->
                        scope.launch {
                            controller.libraryRepository.addTracksToPlaylist(pl.id, listOf(track.id))
                        }
                    },
                    onCreateNewAndAdd = {
                        pendingTrackForNewPlaylist = track
                        showCreatePlaylistDialog = true
                    },
                    onDismiss = { trackForPlaylistAdd = null },
                )
            }

            if (showCreatePlaylistDialog) {
                CreateOrRenamePlaylistDialog(
                    title = "New Playlist",
                    confirmLabel = "Create",
                    onConfirm = { name ->
                        scope.launch {
                            val newId = controller.libraryRepository.createPlaylist(name)
                            pendingTrackForNewPlaylist?.let { t ->
                                controller.libraryRepository.addTracksToPlaylist(newId, listOf(t.id))
                                pendingTrackForNewPlaylist = null
                            }
                            selectedTab = AcoustiQTab.LIBRARY
                            librarySubTab = LibrarySubTab.PLAYLISTS
                            detailRoute = LibraryDetailRoute.PlaylistDetail(newId)
                        }
                    },
                    onDismiss = {
                        pendingTrackForNewPlaylist = null
                        showCreatePlaylistDialog = false
                    },
                )
            }
        }

        editingPlaylist?.let { pl ->
            EditPlaylistMetadataDialog(
                playlist = pl,
                onSave = { newName, description, coverUri ->
                    scope.launch {
                        controller.libraryRepository.updatePlaylistMetadata(
                            id = pl.id,
                            name = newName,
                            description = description,
                            coverUri = coverUri,
                        )
                    }
                },
                onDismiss = { editingPlaylist = null },
            )
        }

        AnimatedNullableOverlay(value = pickTracksPlaylist) { pl ->
            PickTrackForPlaylistSheet(
                playlistName = pl.name,
                allTracks = tracks,
                onAddTrack = { track ->
                    scope.launch {
                        controller.libraryRepository.addTracksToPlaylist(pl.id, listOf(track.id))
                    }
                },
                onDismiss = { pickTracksPlaylist = null },
            )
        }
    }
}

private fun findFolderByPath(nodes: List<AudioFolder>, targetPath: String): AudioFolder? {
    for (node in nodes) {
        if (node.path == targetPath) return node
        findFolderByPath(node.subFolders, targetPath)?.let { return it }
    }
    return null
}

private fun listScrollBlurFraction(state: LazyListState): Float {
    val px = state.firstVisibleItemIndex * 160 + state.firstVisibleItemScrollOffset
    return (px / 56f).coerceIn(0f, 1f)
}

@Composable
private fun InspectTabContent(
    tracks: List<AudioTrack>,
    scrollState: ScrollState,
    topInset: Dp,
) {
    val colors = LocalAcoustiQColors.current
    var subTab by remember { mutableStateOf(InspectSubTab.TRACK) }
    val losslessCount = remember(tracks) {
        tracks.count {
            it.format in setOf(AudioFormat.FLAC, AudioFormat.ALAC, AudioFormat.WAV, AudioFormat.AIFF)
        }
    }
    val lossyCount = (tracks.size - losslessCount).coerceAtLeast(0)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(top = topInset, bottom = bottomChromePadding),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 72.dp, top = 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "Inspect",
                style = AcoustiQTypography.ScreenTitle,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "$losslessCount lossless · $lossyCount lossy",
                style = AcoustiQTypography.MonoTelemetry,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(CircleShape)
                .background(colors.surfaceElevated)
                .border(0.5.dp, colors.hairline, CircleShape)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            InspectSubTab.entries.forEach { tab ->
                val active = subTab == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(if (active) colors.accent else colors.surfaceElevated)
                        .clickable { subTab = tab }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = tab.label,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (active) colors.onAccent else colors.textSecondary,
                        maxLines = 1,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(colors.surface)
                .border(0.5.dp, colors.hairline, RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = when (subTab) {
                    InspectSubTab.TRACK -> "Track Analysis"
                    InspectSubTab.AUDIT -> "Lossless Audit"
                    InspectSubTab.DUPLICATES -> "Duplicate Files"
                },
                style = AcoustiQTypography.RowTitle,
                color = colors.textPrimary,
            )
            Text(
                text = when (subTab) {
                    InspectSubTab.TRACK -> "$losslessCount lossless tracks indexed for spectral cutoff and integrity checks."
                    InspectSubTab.AUDIT -> "$losslessCount lossless tracks ready for batch scan · $lossyCount lossy skipped."
                    InspectSubTab.DUPLICATES -> "${tracks.size} indexed tracks ready for audio stream and metadata grouping."
                },
                style = AcoustiQTypography.RowSubtitle,
                color = colors.textSecondary,
            )
        }
    }
}
