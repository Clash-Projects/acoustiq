package com.clashprojects.acoustiq.ui.shell

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.clashprojects.acoustiq.DebugLogBuffer
import com.clashprojects.acoustiq.forensics.AuditScanMode
import com.clashprojects.acoustiq.forensics.DuplicateGroupUi
import com.clashprojects.acoustiq.forensics.DuplicateRepository
import com.clashprojects.acoustiq.forensics.ExportPreviewState
import com.clashprojects.acoustiq.forensics.IntegrityVerifyState
import com.clashprojects.acoustiq.forensics.TrackAuditRecord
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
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
import com.clashprojects.acoustiq.ui.components.AnchoredFrostPopover
import com.clashprojects.acoustiq.ui.components.AnimatedNullableOverlay
import com.clashprojects.acoustiq.ui.components.AnimatedOverlayPresence
import com.clashprojects.acoustiq.ui.components.AppearancePreviewSheet
import com.clashprojects.acoustiq.ui.components.AudioOutputSheet
import com.clashprojects.acoustiq.ui.components.AuditSpectrogramOverlay
import com.clashprojects.acoustiq.ui.components.AuditTrackDetailSheet
import com.clashprojects.acoustiq.ui.components.ScanModeGuideOverlay
import com.clashprojects.acoustiq.ui.components.CollectionContextMenu
import com.clashprojects.acoustiq.ui.components.ConfirmActionDialog
import com.clashprojects.acoustiq.ui.components.ContextMenuAction
import com.clashprojects.acoustiq.ui.components.CoverExportPreviewSheet
import com.clashprojects.acoustiq.ui.components.CreateOrRenamePlaylistDialog
import com.clashprojects.acoustiq.ui.components.DirectoryPickerSheet
import com.clashprojects.acoustiq.ui.components.DuplicateCompareOverlay
import com.clashprojects.acoustiq.ui.components.EditPlaylistMetadataDialog
import com.clashprojects.acoustiq.ui.components.ExactVsSimilarGuideOverlay
import com.clashprojects.acoustiq.ui.components.HeldContextMenu
import com.clashprojects.acoustiq.ui.components.HeldPreviewHeader
import com.clashprojects.acoustiq.ui.components.InspectFolderFileSheet
import com.clashprojects.acoustiq.ui.components.InspectSearchSheet
import com.clashprojects.acoustiq.ui.components.IntegrityResultSheet
import com.clashprojects.acoustiq.ui.components.LyricsExportPreviewSheet
import com.clashprojects.acoustiq.ui.components.MeasurementGuideOverlay
import com.clashprojects.acoustiq.ui.components.PickTrackForPlaylistSheet
import com.clashprojects.acoustiq.ui.components.PopupMenuActionRow
import com.clashprojects.acoustiq.ui.components.PopupMenuDivider
import com.clashprojects.acoustiq.ui.components.ProvideOverArtPolarity
import com.clashprojects.acoustiq.ui.components.QueueSheet
import com.clashprojects.acoustiq.ui.components.SignalPathDialog
import com.clashprojects.acoustiq.ui.components.SortFilterSheet
import com.clashprojects.acoustiq.ui.components.StartAuditSheet
import com.clashprojects.acoustiq.ui.components.TrackOptionsSheet
import com.clashprojects.acoustiq.ui.components.toArtworkModel
import com.clashprojects.acoustiq.ui.screens.AlbumDetailView
import com.clashprojects.acoustiq.dsp.CrossfeedMode
import com.clashprojects.acoustiq.dsp.DspRouteKey
import com.clashprojects.acoustiq.ui.screens.ArtistDetailView
import com.clashprojects.acoustiq.ui.screens.DspSettingsPage
import com.clashprojects.acoustiq.ui.screens.FolderDetailView
import com.clashprojects.acoustiq.ui.screens.HomeScreen
import com.clashprojects.acoustiq.ui.screens.InspectAuditView
import com.clashprojects.acoustiq.ui.screens.InspectDuplicatesView
import com.clashprojects.acoustiq.ui.screens.InspectTrackView
import com.clashprojects.acoustiq.ui.screens.LibraryScreen
import com.clashprojects.acoustiq.ui.screens.LibrarySubTab
import com.clashprojects.acoustiq.ui.screens.LikedSongsDetailView
import com.clashprojects.acoustiq.ui.screens.NowPlayingScreen
import com.clashprojects.acoustiq.ui.screens.PlaylistDetailView
import com.clashprojects.acoustiq.ui.screens.CreditsOverlay
import com.clashprojects.acoustiq.ui.screens.SettingsPage
import com.clashprojects.acoustiq.ui.screens.SettingsScreen
import com.clashprojects.acoustiq.ui.screens.UpdateAvailableOverlay
import com.clashprojects.acoustiq.ui.theme.AccentPreset
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.AppFontOption
import com.clashprojects.acoustiq.ui.theme.AppearanceState
import com.clashprojects.acoustiq.ui.theme.GlassMode
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import com.clashprojects.acoustiq.ui.theme.PlayerBackgroundMode
import com.clashprojects.acoustiq.ui.theme.ThemeMode
import com.clashprojects.acoustiq.updater.UpdateStatus
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.delay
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
    onSelectAppFont: (AppFontOption) -> Unit = {},
    onToggleProgressiveBlur: (Boolean) -> Unit,
    onToggleAutoFoldDock: (Boolean) -> Unit,
    onToggleDynamicTint: (Boolean) -> Unit,
    onSelectPlayerBackgroundMode: (PlayerBackgroundMode) -> Unit = {},
    onChangeLyricsFontScale: (Float) -> Unit = {},
    onChangeLyricsCentered: (Boolean) -> Unit = {},
    onChangeLyricsStyle: (String) -> Unit = {},
    onRequestBluetoothPermission: () -> Unit = {},
    onScanOrGrantAudio: () -> Unit,
    onOpenSystemFiles: () -> Unit = {},
    onOpenInspectSystemFiles: () -> Unit = {},
    onPlayTracks: (List<AudioTrack>, Int, Boolean) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appSettings by controller.appSettings.state.collectAsStateWithLifecycle()
    val updateStatus by controller.updateRepository.status.collectAsStateWithLifecycle()
    val bannerDismissedTag by controller.updateRepository.bannerDismissedForTag.collectAsStateWithLifecycle()
    val signalPathForSettings by controller.signalPath.collectAsStateWithLifecycle()
    val dspState by controller.dspState.collectAsStateWithLifecycle()
    val activeOutputState by controller.activeOutput.collectAsStateWithLifecycle()
    val activeDspRoute = remember(activeOutputState.route, signalPathForSettings.route) {
        val route = if (activeOutputState.usbDevice != null) activeOutputState.route else signalPathForSettings.route
        DspRouteKey.fromOutputRoute(route)
    }
    val isUsbConnectedNow = activeOutputState.usbDevice != null
    val hasUpdateDot = updateStatus is UpdateStatus.Available || updateStatus is UpdateStatus.Ready

    LaunchedEffect(Unit) {
        controller.updateRepository.checkOnceOnLaunch(
            channel = appSettings.updateChannel,
            skippedVersion = appSettings.skippedUpdateTag,
        )
    }
    val allTracks by controller.libraryRepository.tracks.collectAsStateWithLifecycle(initialValue = emptyList())
    val excludedFolders = appSettings.excludedFolders
    val tracks = remember(allTracks, excludedFolders) {
        if (excludedFolders.isEmpty()) {
            allTracks
        } else {
            // Match exact parent folder so toggling /Download never hides or includes /Download/LastWave.
            allTracks.filter { track ->
                val parent = java.io.File(track.filePath).parent?.trimEnd('/') ?: "/"
                parent !in excludedFolders
            }
        }
    }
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
    var inspectSubTab by remember { mutableStateOf(InspectSubTab.TRACK) }
    var detailRoute by remember { mutableStateOf<LibraryDetailRoute?>(null) }

    val m3uPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull()
            if (content.isNullOrBlank()) {
                Toast.makeText(context, "Could not read playlist file", Toast.LENGTH_SHORT).show()
                return@launch
            }
            val displayName = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Imported Playlist"
            val playlistName = displayName.substringBeforeLast('.').ifBlank { "Imported Playlist" }
            val (plId, matchedCount) = controller.libraryRepository.importM3uContent(
                content = content,
                baseDir = null,
                playlistName = playlistName,
            )
            if (plId > 0L && matchedCount > 0) {
                Toast.makeText(context, "Imported $matchedCount tracks", Toast.LENGTH_SHORT).show()
                selectedTab = AcoustiQTab.LIBRARY
                librarySubTab = LibrarySubTab.PLAYLISTS
                detailRoute = LibraryDetailRoute.PlaylistDetail(plId)
            } else {
                Toast.makeText(context, "No matching library tracks found in playlist", Toast.LENGTH_SHORT).show()
            }
        }
    }

    var sortOption by remember { mutableStateOf(LibrarySortOption.TITLE) }
    var sortAscending by remember { mutableStateOf(true) }
    var formatFilter by remember { mutableStateOf(LibraryFormatFilter.ALL) }

    var isSearchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    var showSettingsSheet by remember { mutableStateOf(false) }
    var settingsInitialPage by remember { mutableStateOf<SettingsPage?>(null) }
    var showCreditsDialog by remember { mutableStateOf(false) }
    var showNowPlaying by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showAudioOutputSheet by remember { mutableStateOf(false) }
    var showDspSheet by remember { mutableStateOf(false) }
    var showSignalPathModal by remember { mutableStateOf(false) }
    var showDirectoryPicker by remember { mutableStateOf(false) }
    var showInspectSearchSheet by remember { mutableStateOf(false) }
    var showInspectFolderSheet by remember { mutableStateOf(false) }
    var showInspectGuideModal by remember { mutableStateOf(false) }
    var showStartAuditSheet by remember { mutableStateOf(false) }
    var showAuditModeGuide by remember { mutableStateOf(false) }
    var auditCustomFolderMode by remember { mutableStateOf<AuditScanMode?>(null) }
    var selectedAuditRecord by remember { mutableStateOf<TrackAuditRecord?>(null) }
    var auditSpectrogramRecord by remember { mutableStateOf<TrackAuditRecord?>(null) }
    var heldAuditRecord by remember { mutableStateOf<TrackAuditRecord?>(null) }
    var showDuplicatesGuide by remember { mutableStateOf(false) }
    var selectedDuplicateGroupKey by remember { mutableStateOf<String?>(null) }
    var pendingDuplicateDelete by remember { mutableStateOf<Pair<List<AudioTrack>, String>?>(null) }
    var showSortFilterSheet by remember { mutableStateOf(false) }
    var sortFilterAnchor by remember { mutableStateOf<Rect?>(null) }
    var selectedTrackForOptions by remember { mutableStateOf<Pair<AudioTrack, Rect?>?>(null) }
    var heldAlbum by remember { mutableStateOf<AlbumSummary?>(null) }
    var heldArtist by remember { mutableStateOf<ArtistSummary?>(null) }
    var heldPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var playlistMenuTarget by remember { mutableStateOf<Pair<Playlist, Rect?>?>(null) }
    var reorderPlaylistId by remember { mutableStateOf<Long?>(null) }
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
    val auditListState = rememberLazyListState()
    val duplicatesListState = rememberLazyListState()
    val inspectScrollState = rememberScrollState()

    val albums = remember(tracks) { LibraryOrganizer.buildAlbums(tracks) }
    val artists = remember(tracks) { LibraryOrganizer.buildArtists(tracks) }
    val lookupIndex = remember(tracks, albums, artists) {
        LibraryOrganizer.buildLookupIndex(tracks, albums, artists)
    }

    val rawScrollBlurFraction by remember(selectedTab, isSearchActive, detailRoute, inspectSubTab) {
        derivedStateOf {
            when {
                isSearchActive -> listScrollBlurFraction(searchListState)
                selectedTab == AcoustiQTab.HOME -> listScrollBlurFraction(homeListState)
                selectedTab == AcoustiQTab.LIBRARY && detailRoute != null -> listScrollBlurFraction(detailListState)
                selectedTab == AcoustiQTab.LIBRARY -> listScrollBlurFraction(libraryListState)
                selectedTab == AcoustiQTab.INSPECT && inspectSubTab == InspectSubTab.AUDIT -> listScrollBlurFraction(auditListState)
                selectedTab == AcoustiQTab.INSPECT && inspectSubTab == InspectSubTab.DUPLICATES -> listScrollBlurFraction(duplicatesListState)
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
        rawScrollBlurFraction < 0.25f
    val settingsReveal by animateFloatAsState(
        targetValue = if (settingsHeaderVisible) 1f else 0f,
        label = "settingsHeaderReveal",
    )

    val glassActive = appearance.isLiquidGlass && isLiquidGlassSupported()
    val backdrop = rememberLayerBackdrop()
    val playerBackdrop = rememberLayerBackdrop()
    val settingsBackdrop = rememberLayerBackdrop()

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
            showSettingsSheet -> settingsBackdrop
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
                                val album = lookupIndex.albumsByKey[activeDetail.key]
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
                                val artist = lookupIndex.artistsByKey[activeDetail.key]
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
                                        showReorderControls = reorderPlaylistId == playlist.id,
                                        onBack = {
                                            if (reorderPlaylistId == playlist.id) reorderPlaylistId = null
                                            detailRoute = null
                                        },
                                        onOpenPlaylistMenu = { anchor -> playlistMenuTarget = playlist to anchor },
                                        onEditPlaylist = { editingPlaylist = playlist },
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
                                onImportM3u = {
                                    m3uPickerLauncher.launch(
                                        arrayOf(
                                            "audio/x-mpegurl",
                                            "application/vnd.apple.mpegurl",
                                            "audio/mpegurl",
                                            "text/plain",
                                            "*/*",
                                        ),
                                    )
                                },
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
                        controller = controller,
                        tracks = tracks,
                        subTab = inspectSubTab,
                        onSelectSubTab = { inspectSubTab = it },
                        scrollState = inspectScrollState,
                        auditListState = auditListState,
                        duplicatesListState = duplicatesListState,
                        topInset = statusTopDp,
                        onOpenSearchPicker = { showInspectSearchSheet = true },
                        onOpenFolderPicker = { showInspectFolderSheet = true },
                        onOpenSystemFiles = onOpenInspectSystemFiles,
                        onOpenGuide = { showInspectGuideModal = true },
                        onOpenStartAudit = { showStartAuditSheet = true },
                        onSelectAuditRecord = { record ->
                            selectedAuditRecord = record
                        },
                        onHoldAuditRecord = { heldAuditRecord = it },
                        onOpenDuplicatesGuide = { showDuplicatesGuide = true },
                        onOpenDuplicateGroup = { entry -> selectedDuplicateGroupKey = entry.key },
                        onRemoveAllDuplicates = { extraTracks, label ->
                            if (extraTracks.isNotEmpty()) {
                                pendingDuplicateDelete = extraTracks to label
                            }
                        },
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
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(top = 10.dp, end = 18.dp)
                        .graphicsLayer {
                            alpha = settingsReveal
                            translationY = -(1f - settingsReveal) * 14.dp.toPx()
                        },
                ) {
                    AcoustiQChromeCircleButton(
                        onClick = { showSettingsSheet = true },
                        glassMode = appearance.glassMode,
                        size = 44.dp,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Settings",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    if (hasUpdateDot) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 6.dp, end = 6.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(colors.genuineEmerald),
                        )
                    }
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

        var settingsToast by remember { mutableStateOf<String?>(null) }
        AnimatedOverlayPresence(visible = showSettingsSheet) {
            val verInfo = remember { controller.updateRepository.currentVersionInfo }
            val rateKhz = if (signalPathForSettings.outputRateHz > 0) {
                "${signalPathForSettings.outputRateHz / 1000}k"
            } else {
                "48k"
            }
            val depthLabel = if (signalPathForSettings.outputBitDepth > 0) {
                "${signalPathForSettings.outputBitDepth}/"
            } else {
                ""
            }
            val rawDriver = signalPathForSettings.driverLabel.trim()
            val cleanDriver = if (rawDriver.isBlank() || rawDriver == "-" || rawDriver == "\u2014") {
                "AAudio"
            } else {
                rawDriver
            }
            val routeLabel = "$cleanDriver · $depthLabel$rateKhz"
            // Capture Settings as its own backdrop so frosted popups blur Settings instead of Home.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (glassActive) Modifier.layerBackdrop(settingsBackdrop) else Modifier),
            ) {
                SettingsScreen(
                    appearance = appearance,
                    appSettings = appSettings,
                    dspState = dspState,
                    activeDspRoute = activeDspRoute,
                    isUsbConnected = isUsbConnectedNow,
                    tracks = allTracks,
                    folders = folders,
                    activeRouteLabel = routeLabel,
                    currentVersionName = verInfo.versionName,
                    currentVersionCode = verInfo.versionCode,
                    updateStatus = updateStatus,
                    canInstallUpdates = controller.updateRepository.canRequestPackageInstalls(),
                    onSelectThemeMode = onSelectThemeMode,
                    onSelectAccent = onSelectAccent,
                    onSelectGlassMode = onSelectGlassMode,
                    onSelectAppFont = onSelectAppFont,
                    onToggleProgressiveBlur = onToggleProgressiveBlur,
                    onToggleAutoFoldDock = onToggleAutoFoldDock,
                    onToggleDynamicTint = onToggleDynamicTint,
                    onSelectPlayerBackgroundMode = onSelectPlayerBackgroundMode,
                    onToggleAutoWatch = { controller.appSettings.setAutoWatchFolders(it) },
                    onToggleExcludedFolder = { controller.appSettings.toggleExcludedFolder(it) },
                    onClearExcludedFolders = { controller.appSettings.clearExcludedFolders() },
                    onToggleKeepPlaying = { controller.appSettings.setKeepPlayingWhenClosed(it) },
                    onToggleRestoreQueue = { controller.appSettings.setRestoreQueueOnOpen(it) },
                    onTogglePauseUnplugged = { controller.appSettings.setPauseWhenUnplugged(it) },
                    onToggleUsbDirect = { controller.appSettings.setUsbDirectEnabled(it) },
                    onToggleHardwareVolume = { controller.appSettings.setHardwareVolumeKeysEnabled(it) },
                    onUpdateDspProfile = { route, cfg, presetName ->
                        controller.dspPreferences.updateProfile(route, cfg, presetName)
                    },
                    onSetReplayGainMode = { controller.dspPreferences.setReplayGainMode(it) },
                    onSetReplayGainPreampDb = { controller.dspPreferences.setReplayGainPreampDb(it) },
                    onSetAllowDspOnBitPerfect = { controller.dspPreferences.setAllowDspOnBitPerfect(it) },
                    onSaveCustomPreset = { controller.dspPreferences.saveCustomPreset(it) },
                    onDspMessage = { msg -> settingsToast = msg },
                    onAddFolder = { showDirectoryPicker = true },
                    onRescanLibrary = {
                        onScanOrGrantAudio()
                        settingsToast = "Rescanning library"
                    },
                    onOpenSignalPath = { showSignalPathModal = true },
                    onSelectUpdateChannel = { ch ->
                        controller.appSettings.setUpdateChannel(ch)
                        controller.updateRepository.checkForUpdates(ch, appSettings.skippedUpdateTag, silent = false)
                    },
                    onCheckUpdates = {
                        controller.updateRepository.checkForUpdates(
                            channel = appSettings.updateChannel,
                            skippedVersion = null,
                            silent = false,
                        )
                    },
                    onDownloadUpdate = { release -> controller.updateRepository.downloadUpdate(release) },
                    onCancelDownload = { release -> controller.updateRepository.cancelDownload(release) },
                    onInstallUpdate = { path, release -> controller.updateRepository.installDownloaded(path, release) },
                    onSkipUpdate = { release ->
                        controller.appSettings.setSkippedUpdateTag(release.tag)
                        controller.updateRepository.markSkipped()
                    },
                    onOpenReleasePage = { url -> controller.updateRepository.openReleasePage(url) },
                    onOpenInstallPermission = { controller.updateRepository.openUnknownSourcesSettings() },
                    onOpenCredits = { showCreditsDialog = true },
                    diagnosticsHeader = buildString {
                        val sp = signalPathForSettings
                        appendLine("AcoustiQ v${verInfo.versionName} (${verInfo.versionCode})")
                        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
                        appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
                        appendLine("Output: $routeLabel")
                        appendLine("Signal: ${sp.verdict.name} · ${sp.driverLabel} (${sp.outputRateHz}Hz/${sp.outputBitDepth}b, hwVol=${sp.hardwareVolumeActive})")
                        appendLine("Tracks: ${tracks.size} (${tracks.count { it.format.isLossless }} lossless)")
                    },
                    onDismiss = {
                        showSettingsSheet = false
                        settingsInitialPage = null
                    },
                    initialPage = settingsInitialPage,
                )
            }
        }

        AnimatedOverlayPresence(visible = showCreditsDialog) {
            CreditsOverlay(onDismiss = { showCreditsDialog = false })
        }

        val pendingUpdateRelease = (updateStatus as? UpdateStatus.Available)?.release
        val showUpdatePrompt = pendingUpdateRelease != null &&
            bannerDismissedTag != pendingUpdateRelease.tag &&
            !showSettingsSheet &&
            !showCreditsDialog &&
            !showSignalPathModal &&
            !showDirectoryPicker &&
            !showAudioOutputSheet
        var lastPromptRelease by remember { mutableStateOf(pendingUpdateRelease) }
        if (pendingUpdateRelease != null) lastPromptRelease = pendingUpdateRelease
        AnimatedOverlayPresence(visible = showUpdatePrompt) {
            val release = lastPromptRelease ?: return@AnimatedOverlayPresence
            val verInfo = remember { controller.updateRepository.currentVersionInfo }
            UpdateAvailableOverlay(
                release = release,
                currentVersionName = verInfo.versionName,
                onDownload = {
                    controller.updateRepository.dismissBanner(release.tag)
                    controller.updateRepository.downloadUpdate(release)
                    settingsInitialPage = SettingsPage.UPDATES
                    showSettingsSheet = true
                },
                onLater = {
                    controller.updateRepository.dismissBanner(release.tag)
                },
                onSkip = {
                    controller.appSettings.setSkippedUpdateTag(release.tag)
                    controller.updateRepository.dismissBanner(release.tag)
                    controller.updateRepository.markSkipped()
                },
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
                val activeProfile = dspState.profileFor(activeDspRoute)
                val isUsbProtected = activeDspRoute == DspRouteKey.USB_DAC && !dspState.allowDspOnBitPerfect
                AudioOutputSheet(
                    availableOutputs = availableOutputs,
                    signalPath = signalPath,
                    isEqActive = !isUsbProtected && activeProfile.eqEnabled,
                    isCrossfeedActive = !isUsbProtected && activeProfile.crossfeed != CrossfeedMode.OFF,
                    onRefreshOutputs = {
                        onRequestBluetoothPermission()
                        controller.refreshAudioOutputs()
                    },
                    onOpenEqualizer = {
                        showAudioOutputSheet = false
                        showDspSheet = true
                    },
                    onToggleCrossfeed = {
                        if (isUsbProtected) {
                            showAudioOutputSheet = false
                            showDspSheet = true
                        } else {
                            val next = if (activeProfile.crossfeed == CrossfeedMode.OFF) {
                                CrossfeedMode.BS2B
                            } else {
                                CrossfeedMode.OFF
                            }
                            controller.dspPreferences.updateProfile(
                                activeDspRoute,
                                activeProfile.copy(crossfeed = next),
                                dspState.presetNameFor(activeDspRoute),
                            )
                        }
                    },
                    onOpenSignalPath = {
                        showAudioOutputSheet = false
                        showSignalPathModal = true
                    },
                    onDismiss = { showAudioOutputSheet = false },
                )
            }

            AnimatedOverlayPresence(visible = showDspSheet) {
                DspSettingsPage(
                    dspState = dspState,
                    activeRoute = activeDspRoute,
                    isUsbConnected = isUsbConnectedNow,
                    showBack = false,
                    onBack = { showDspSheet = false },
                    onUpdateProfile = { route, cfg, presetName ->
                        controller.dspPreferences.updateProfile(route, cfg, presetName)
                    },
                    onSetReplayGainMode = { controller.dspPreferences.setReplayGainMode(it) },
                    onSetReplayGainPreampDb = { controller.dspPreferences.setReplayGainPreampDb(it) },
                    onSetAllowDspOnBitPerfect = { controller.dspPreferences.setAllowDspOnBitPerfect(it) },
                    onSaveCustomPreset = { controller.dspPreferences.saveCustomPreset(it) },
                    onShowMessage = { msg -> settingsToast = msg },
                    asSheet = true,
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
                    onInspectTrack = if (showSettingsSheet) null else {
                        {
                            currentTrack?.let { controller.inspectRepository.inspectTrack(it) }
                            showSignalPathModal = false
                            showNowPlaying = false
                            isSearchActive = false
                            inspectSubTab = InspectSubTab.TRACK
                            selectedTab = AcoustiQTab.INSPECT
                            dockScrollState.expand()
                        }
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
                        val (plId, matchedCount) = controller.libraryRepository.importM3uFile(m3uFile)
                        if (plId > 0L && matchedCount > 0) {
                            Toast.makeText(context, "Imported $matchedCount tracks", Toast.LENGTH_SHORT).show()
                            selectedTab = AcoustiQTab.LIBRARY
                            librarySubTab = LibrarySubTab.PLAYLISTS
                            detailRoute = LibraryDetailRoute.PlaylistDetail(plId)
                        } else {
                            Toast.makeText(context, "No matching library tracks found in playlist", Toast.LENGTH_SHORT).show()
                        }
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
                val liveTrack = lookupIndex.tracksById[track.id] ?: track
                val matchingAlbum = lookupIndex.albumByTrackId[liveTrack.id]
                val matchingArtist = lookupIndex.artistByTrackId[liveTrack.id]
                TrackOptionsSheet(
                    track = liveTrack,
                    isCurrentlyPlaying = liveTrack.id == currentTrack?.id,
                    anchorBounds = anchorBounds,
                    onPlay = {
                        val idx = lookupIndex.trackIndexById[liveTrack.id] ?: 0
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
                        controller.inspectRepository.inspectTrack(liveTrack)
                        selectedTrackForOptions = null
                        showNowPlaying = false
                        isSearchActive = false
                        inspectSubTab = InspectSubTab.TRACK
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
                        controller.auditRepository.removeRecordForTrack(pending)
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

        AnimatedOverlayPresence(visible = showInspectSearchSheet) {
            InspectSearchSheet(
                tracks = tracks,
                onSelectTrack = { picked ->
                    controller.inspectRepository.inspectTrack(picked)
                },
                onDismiss = { showInspectSearchSheet = false },
            )
        }

        AnimatedOverlayPresence(visible = showInspectFolderSheet) {
            InspectFolderFileSheet(
                onPickFile = { file ->
                    val picked = controller.inspectRepository.buildTrackFromFile(file)
                    controller.inspectRepository.inspectTrack(picked)
                },
                onOpenSystemFiles = onOpenInspectSystemFiles,
                onDismiss = { showInspectFolderSheet = false },
            )
        }

        val inspectIntegrityState by controller.inspectRepository.integrityState.collectAsStateWithLifecycle()
        val inspectExportPreview by controller.inspectRepository.exportPreview.collectAsStateWithLifecycle()

        AnimatedNullableOverlay(
            value = (inspectIntegrityState as? IntegrityVerifyState.Complete)?.result,
        ) { result ->
            IntegrityResultSheet(
                result = result,
                onDismiss = { controller.inspectRepository.dismissIntegrityResult() },
            )
        }

        AnimatedNullableOverlay(
            value = inspectExportPreview as? ExportPreviewState.Cover,
        ) { cover ->
            CoverExportPreviewSheet(
                preview = cover,
                onSave = { controller.inspectRepository.confirmCoverExport(cover) },
                onDismiss = { controller.inspectRepository.dismissExportPreview() },
            )
        }

        AnimatedNullableOverlay(
            value = inspectExportPreview as? ExportPreviewState.Lyrics,
        ) { lyrics ->
            LyricsExportPreviewSheet(
                preview = lyrics,
                onSave = { controller.inspectRepository.confirmLyricsExport(lyrics) },
                onDismiss = { controller.inspectRepository.dismissExportPreview() },
            )
        }

        AnimatedOverlayPresence(visible = showInspectGuideModal) {
            MeasurementGuideOverlay(onDismiss = { showInspectGuideModal = false })
        }

        val auditLosslessTracks = remember(tracks) { tracks.filter { it.format.isLossless } }
        val auditLossyCount = (tracks.size - auditLosslessTracks.size).coerceAtLeast(0)
        val auditRecordsForSheets by controller.auditRepository.records.collectAsStateWithLifecycle()
        val duplicateGroups by controller.duplicateRepository.groups.collectAsStateWithLifecycle()
        val tracksByAuditKey = remember(tracks) {
            tracks.associateBy { if (it.filePath.isNotBlank()) it.filePath else it.uri }
        }

        // Auto-scan duplicates in the background whenever the tab is viewed or tracks/audit cache update
        LaunchedEffect(inspectSubTab, tracks, auditRecordsForSheets) {
            if (selectedTab == AcoustiQTab.INSPECT && inspectSubTab == InspectSubTab.DUPLICATES) {
                controller.duplicateRepository.scan(tracks, auditRecordsForSheets)
            }
        }
        LaunchedEffect(selectedTab) {
            if (selectedTab == AcoustiQTab.INSPECT && inspectSubTab == InspectSubTab.DUPLICATES) {
                controller.duplicateRepository.scan(tracks, auditRecordsForSheets)
            }
        }

        AnimatedOverlayPresence(visible = showStartAuditSheet) {
            StartAuditSheet(
                libraryLosslessTracks = auditLosslessTracks,
                libraryLossyCount = auditLossyCount,
                existingRecords = auditRecordsForSheets,
                onStartLibrary = { mode ->
                    controller.auditRepository.startLibraryAudit(tracks, mode = mode, forceRescan = false)
                },
                onForceRescanAll = { mode ->
                    controller.auditRepository.startLibraryAudit(tracks, mode = mode, forceRescan = true)
                },
                onStartFolder = { dir, label, mode ->
                    controller.auditRepository.startFolderAudit(dir, label, mode = mode, forceRescan = false)
                },
                onPickCustomFolder = { mode ->
                    auditCustomFolderMode = mode
                },
                onOpenModeGuide = { showAuditModeGuide = true },
                onDismiss = { showStartAuditSheet = false },
            )
        }

        AnimatedOverlayPresence(visible = showAuditModeGuide) {
            ScanModeGuideOverlay(onDismiss = { showAuditModeGuide = false })
        }

        AnimatedNullableOverlay(value = auditCustomFolderMode) { mode ->
            InspectFolderFileSheet(
                onPickFile = {},
                onOpenSystemFiles = {},
                onSelectFolder = { folder ->
                    controller.auditRepository.startFolderAudit(
                        dir = folder,
                        label = folder.name.ifBlank { "Folder" },
                        mode = mode,
                        forceRescan = false,
                    )
                },
                onDismiss = { auditCustomFolderMode = null },
            )
        }

        AnimatedNullableOverlay(value = selectedAuditRecord) { record ->
            val matchingTrack = tracksByAuditKey[record.key]
            val targetTrack = matchingTrack ?: record.filePath.takeIf { it.isNotBlank() }?.let { path ->
                controller.inspectRepository.buildTrackFromFile(java.io.File(path))
            }
            AuditTrackDetailSheet(
                record = record,
                matchingTrack = matchingTrack,
                onOpenSpectrogram = { auditSpectrogramRecord = record },
                onRescan = { mode ->
                    if (targetTrack != null) {
                        controller.auditRepository.rescanSingleTrack(targetTrack, mode)
                    }
                },
                onDelete = {
                    if (matchingTrack != null) {
                        trackPendingDelete = matchingTrack
                    } else if (targetTrack != null) {
                        trackPendingDelete = targetTrack
                    }
                },
                onDismiss = { selectedAuditRecord = null },
            )
        }

        AnimatedNullableOverlay(value = auditSpectrogramRecord) { record ->
            val matchingTrack = tracksByAuditKey[record.key]
            val targetTrack = matchingTrack ?: record.filePath.takeIf { it.isNotBlank() }?.let { path ->
                controller.inspectRepository.buildTrackFromFile(java.io.File(path))
            }
            AuditSpectrogramOverlay(
                record = record,
                targetTrack = targetTrack,
                inspectRepository = controller.inspectRepository,
                onDismiss = { auditSpectrogramRecord = null },
                onOpenFullReport = { cachedReport ->
                    auditSpectrogramRecord = null
                    selectedAuditRecord = null
                    if (targetTrack != null) {
                        if (cachedReport != null) {
                            controller.inspectRepository.cacheReport(targetTrack, cachedReport)
                        }
                        controller.inspectRepository.inspectTrack(targetTrack)
                        inspectSubTab = InspectSubTab.TRACK
                        dockScrollState.expand()
                    }
                },
            )
        }

        AnimatedNullableOverlay(value = heldAuditRecord) { record ->
            val matchingTrack = tracksByAuditKey[record.key]
            val targetTrack = matchingTrack ?: record.filePath.takeIf { it.isNotBlank() }?.let { path ->
                controller.inspectRepository.buildTrackFromFile(java.io.File(path))
            }
            val oppositeMode = if (record.scanMode == AuditScanMode.QUICK) AuditScanMode.FULL else AuditScanMode.QUICK
            HeldContextMenu(
                header = HeldPreviewHeader(
                    title = record.title,
                    subtitle = record.artist,
                    trailingLabel = "${record.purityScore}%",
                    artworkModel = matchingTrack?.toArtworkModel(),
                    fallbackIcon = Icons.Rounded.MusicNote,
                ),
                quickActions = listOf(
                    ContextMenuAction(
                        icon = Icons.Rounded.PlayArrow,
                        label = "Play",
                        onClick = {
                            if (matchingTrack != null) {
                                val idx = tracks.indexOfFirst { it.id == matchingTrack.id }.coerceAtLeast(0)
                                onPlayTracks(tracks, idx, false)
                            } else if (targetTrack != null) {
                                onPlayTracks(listOf(targetTrack), 0, false)
                            }
                        },
                    ),
                    ContextMenuAction(
                        icon = Icons.Rounded.GraphicEq,
                        label = "Spectrogram",
                        onClick = { auditSpectrogramRecord = record },
                    ),
                ),
                listActions = listOf(
                    ContextMenuAction(
                        icon = if (oppositeMode == AuditScanMode.QUICK) Icons.Rounded.Bolt else Icons.Rounded.GraphicEq,
                        label = oppositeMode.label,
                        subtitle = if (oppositeMode == AuditScanMode.FULL) "Check whole track and cache chart" else "Fast 5-slice check",
                        onClick = {
                            if (targetTrack != null) {
                                controller.auditRepository.rescanSingleTrack(targetTrack, oppositeMode)
                            }
                        },
                    ),
                    ContextMenuAction(
                        icon = Icons.Rounded.DeleteOutline,
                        label = "Delete file",
                        tint = colors.fakeCoral,
                        onClick = {
                            if (matchingTrack != null) {
                                trackPendingDelete = matchingTrack
                            } else if (targetTrack != null) {
                                trackPendingDelete = targetTrack
                            }
                        },
                    ),
                ),
                onDismiss = { heldAuditRecord = null },
            )
        }

        // Hoisted outside layerBackdrop(backdrop) so frosted popup blur never recurses on itself
        AnimatedNullableOverlay(value = playlistMenuTarget) { (playlist, anchor) ->
            val isReordering = reorderPlaylistId == playlist.id
            AnchoredFrostPopover(
                anchorBoundsInWindow = anchor,
                onDismiss = { playlistMenuTarget = null },
                width = 236.dp,
            ) {
                PopupMenuActionRow(
                    icon = Icons.Rounded.Add,
                    label = "Add tracks",
                    tint = colors.accent,
                    onClick = {
                        playlistMenuTarget = null
                        pickTracksPlaylist = playlist
                    },
                )
                PopupMenuActionRow(
                    icon = Icons.Rounded.DragHandle,
                    label = if (isReordering) "Done rearranging" else "Rearrange tracks",
                    onClick = {
                        playlistMenuTarget = null
                        reorderPlaylistId = if (isReordering) null else playlist.id
                    },
                )
                PopupMenuActionRow(
                    icon = Icons.Rounded.Edit,
                    label = "Edit details & cover",
                    onClick = {
                        playlistMenuTarget = null
                        editingPlaylist = playlist
                    },
                )
                PopupMenuDivider()
                PopupMenuActionRow(
                    icon = Icons.Rounded.DeleteOutline,
                    label = "Delete playlist",
                    tint = colors.fakeCoral,
                    onClick = {
                        playlistMenuTarget = null
                        playlistPendingDelete = playlist
                    },
                )
            }
        }

        AnimatedOverlayPresence(visible = showDuplicatesGuide) {
            ExactVsSimilarGuideOverlay(onDismiss = { showDuplicatesGuide = false })
        }

        val activeDuplicateEntry = selectedDuplicateGroupKey?.let { key ->
            duplicateGroups.firstOrNull { it.key == key }
        }
        AnimatedNullableOverlay(value = activeDuplicateEntry) { entry ->
            DuplicateCompareOverlay(
                entry = entry,
                onSelectKeep = { path ->
                    controller.duplicateRepository.selectKeepCopy(entry.key, path)
                },
                onRequestDeleteExtras = {
                    val extras = entry.extraTracks
                    if (extras.isNotEmpty()) {
                        val noun = if (extras.size == 1) "copy" else "copies"
                        val freed = DuplicateRepository.formatMb(entry.group.wastedMb)
                        pendingDuplicateDelete = extras to "Remove ${extras.size} extra $noun ($freed) for \"${entry.group.title}\"?"
                    }
                },
                onDismiss = { selectedDuplicateGroupKey = null },
            )
        }

        pendingDuplicateDelete?.let { (extrasToDelete, messageTitle) ->
            val count = extrasToDelete.size
            val totalMb = extrasToDelete.sumOf { it.fileSizeBytes / (1024.0 * 1024.0) }.toFloat()
            ConfirmActionDialog(
                title = if (count == 1) "Remove 1 extra copy?" else "Remove $count extra copies?",
                message = "$messageTitle\nThis deletes ${if (count == 1) "1 file" else "$count files"} (${DuplicateRepository.formatMb(totalMb)}) from your device. Every copy marked Keep stays untouched.",
                confirmLabel = if (count == 1) "Delete File" else "Delete $count Files",
                destructive = true,
                onConfirm = {
                    selectedDuplicateGroupKey = null
                    scope.launch {
                        var deleted = 0
                        var freedBytes = 0L
                        for (track in extrasToDelete) {
                            if (controller.deleteTrackAsync(track)) {
                                controller.auditRepository.removeRecordForTrack(track)
                                deleted++
                                freedBytes += track.fileSizeBytes.coerceAtLeast(0L)
                            }
                        }
                        val freedMb = (freedBytes / (1024.0 * 1024.0)).toFloat()
                        controller.duplicateRepository.postCleanupMessage(deleted, freedMb)
                    }
                },
                onDismiss = { pendingDuplicateDelete = null },
            )
        }

        val inspectToast by controller.inspectRepository.actionMessage.collectAsStateWithLifecycle()
        val auditToast by controller.auditRepository.actionMessage.collectAsStateWithLifecycle()
        val duplicateToast by controller.duplicateRepository.actionMessage.collectAsStateWithLifecycle()
        val updateToast by controller.updateRepository.actionMessage.collectAsStateWithLifecycle()
        val activeToast = inspectToast ?: auditToast ?: duplicateToast ?: updateToast ?: settingsToast
        // Hold last visible text so the exit fade/slide never flashes an empty pill
        var lastToastText by remember { mutableStateOf("") }
        if (!activeToast.isNullOrBlank()) {
            lastToastText = activeToast
        }

        LaunchedEffect(activeToast) {
            if (!activeToast.isNullOrBlank()) {
                delay(2_500L)
                if (inspectToast == activeToast) controller.inspectRepository.clearMessage()
                if (auditToast == activeToast) controller.auditRepository.clearMessage()
                if (duplicateToast == activeToast) controller.duplicateRepository.clearMessage()
                if (updateToast == activeToast) controller.updateRepository.clearMessage()
                if (settingsToast == activeToast) settingsToast = null
            }
        }

        val bottomChromeHidden = showSettingsSheet ||
            (showNowPlaying && currentTrack != null) ||
            selectedDuplicateGroupKey != null ||
            auditSpectrogramRecord != null
        val toastBottomPadding by animateDpAsState(
            targetValue = if (bottomChromeHidden) navBottomDp + 24.dp else bottomInsetDp,
            label = "toastBottomPadding",
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp)
                .padding(bottom = toastBottomPadding),
            contentAlignment = Alignment.BottomCenter,
        ) {
            AnimatedVisibility(
                visible = !activeToast.isNullOrBlank(),
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.surfaceElevated)
                        .border(0.5.dp, colors.hairline, CircleShape)
                        .clickable {
                            controller.inspectRepository.clearMessage()
                            controller.auditRepository.clearMessage()
                            controller.duplicateRepository.clearMessage()
                            controller.updateRepository.clearMessage()
                            settingsToast = null
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = lastToastText,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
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
    controller: PlaybackController,
    tracks: List<AudioTrack>,
    subTab: InspectSubTab,
    onSelectSubTab: (InspectSubTab) -> Unit,
    scrollState: ScrollState,
    auditListState: LazyListState,
    duplicatesListState: LazyListState,
    topInset: Dp,
    onOpenSearchPicker: () -> Unit,
    onOpenFolderPicker: () -> Unit,
    onOpenSystemFiles: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenStartAudit: () -> Unit,
    onSelectAuditRecord: (TrackAuditRecord) -> Unit,
    onHoldAuditRecord: (TrackAuditRecord) -> Unit,
    onOpenDuplicatesGuide: () -> Unit,
    onOpenDuplicateGroup: (DuplicateGroupUi) -> Unit,
    onRemoveAllDuplicates: (List<AudioTrack>, String) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val trackState by controller.inspectRepository.trackState.collectAsStateWithLifecycle()
    val integrityState by controller.inspectRepository.integrityState.collectAsStateWithLifecycle()
    val auditRecords by controller.auditRepository.records.collectAsStateWithLifecycle()
    val auditRunState by controller.auditRepository.runState.collectAsStateWithLifecycle()
    val auditSourceLabel by controller.auditRepository.sourceLabel.collectAsStateWithLifecycle()
    val auditLossySkipped by controller.auditRepository.lossySkipped.collectAsStateWithLifecycle()
    val duplicateGroups by controller.duplicateRepository.groups.collectAsStateWithLifecycle()
    val duplicatesScanning by controller.duplicateRepository.isScanning.collectAsStateWithLifecycle()
    val duplicatesHasScanned by controller.duplicateRepository.hasScanned.collectAsStateWithLifecycle()
    val losslessCount = remember(tracks) { tracks.count { it.format.isLossless } }
    val lossyCount = (tracks.size - losslessCount).coerceAtLeast(0)
    val tracksByAuditKey = remember(tracks) {
        tracks.associateBy { if (it.filePath.isNotBlank()) it.filePath else it.uri }
    }

    val headerBlock: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxWidth()) {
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
                    text = if (lossyCount > 0) {
                        "$losslessCount lossless · $lossyCount lossy skipped"
                    } else {
                        "$losslessCount lossless"
                    },
                    style = AcoustiQTypography.MonoBadge,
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
                            .clickable { onSelectSubTab(tab) }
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
        }
    }

    if (subTab == InspectSubTab.AUDIT) {
        InspectAuditView(
            listState = auditListState,
            topInset = topInset,
            records = auditRecords,
            tracksByKey = tracksByAuditKey,
            runState = auditRunState,
            sourceLabel = auditSourceLabel,
            lossySkipped = auditLossySkipped,
            libraryLosslessCount = losslessCount,
            onOpenStartSheet = onOpenStartAudit,
            onCancelScan = { controller.auditRepository.cancelAudit() },
            onSaveCsv = { controller.auditRepository.exportCsv() },
            onSelectRecord = onSelectAuditRecord,
            onHoldRecord = onHoldAuditRecord,
            headerContent = headerBlock,
        )
        return
    }

    if (subTab == InspectSubTab.DUPLICATES) {
        val dupSummary = remember(duplicateGroups) {
            controller.duplicateRepository.computeSummary(duplicateGroups)
        }
        InspectDuplicatesView(
            listState = duplicatesListState,
            topInset = topInset,
            groups = duplicateGroups,
            summary = dupSummary,
            isScanning = duplicatesScanning,
            hasScanned = duplicatesHasScanned,
            onRescan = { controller.duplicateRepository.scan(tracks, auditRecords) },
            onOpenGuide = onOpenDuplicatesGuide,
            onOpenGroup = onOpenDuplicateGroup,
            onRemoveAll = {
                val allExtras = duplicateGroups.flatMap { it.extraTracks }
                val label = if (dupSummary.groupCount == 1) {
                    "Cleaning 1 duplicate group."
                } else {
                    "Cleaning across ${dupSummary.groupCount} duplicate groups."
                }
                onRemoveAllDuplicates(allExtras, label)
            },
            headerContent = headerBlock,
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(top = topInset, bottom = bottomChromePadding),
    ) {
        headerBlock()

        when (subTab) {
            InspectSubTab.TRACK -> InspectTrackView(
                state = trackState,
                integrityState = integrityState,
                onOpenSearchPicker = onOpenSearchPicker,
                onOpenFolderPicker = onOpenFolderPicker,
                onOpenSystemFiles = onOpenSystemFiles,
                onCancelScan = { controller.inspectRepository.cancelTrackScan() },
                onRescan = { track -> controller.inspectRepository.inspectTrack(track, forceRescan = true) },
                onVerifyIntegrity = { controller.inspectRepository.verifyActiveIntegrity() },
                onPreviewCover = { track -> controller.inspectRepository.prepareCoverPreview(track) },
                onPreviewLyrics = { track -> controller.inspectRepository.prepareLyricsPreview(track) },
                onOpenGuide = onOpenGuide,
            )

            InspectSubTab.DUPLICATES -> Unit
            InspectSubTab.AUDIT -> Unit
        }
    }
}
