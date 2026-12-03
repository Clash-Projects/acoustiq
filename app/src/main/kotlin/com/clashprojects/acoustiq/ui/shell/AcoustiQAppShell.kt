package com.clashprojects.acoustiq.ui.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.clashprojects.acoustiq.library.AudioFormat
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.playback.PlaybackController
import com.clashprojects.acoustiq.playback.SignalPathVerdict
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
import com.clashprojects.acoustiq.ui.components.AppearancePreviewSheet
import com.clashprojects.acoustiq.ui.components.SignalPathDialog
import com.clashprojects.acoustiq.ui.components.TrackListRow
import com.clashprojects.acoustiq.ui.components.TrackOptionsSheet
import com.clashprojects.acoustiq.ui.theme.AccentPreset
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.AppearanceState
import com.clashprojects.acoustiq.ui.theme.GlassMode
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import com.clashprojects.acoustiq.ui.theme.ThemeMode
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private enum class InspectSubTab(val label: String) {
    TRACK("Track"),
    AUDIT("Audit"),
    DUPLICATES("Duplicates"),
}

/**
 * Primary Phase 3 App Shell uniting edge-to-edge scrolling backdrop capture,
 * 3-mode optical floating chrome, SharedTransition auto-folding dock + capsule mini-player,
 * floating Settings circle button, top progressive blur + bottom cubic scrim, and flat 120 FPS lists.
 */
@Composable
fun AcoustiQAppShell(
    controller: PlaybackController,
    appearance: AppearanceState,
    hasAudioPermission: Boolean,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectAccent: (AccentPreset) -> Unit,
    onSelectGlassMode: (GlassMode) -> Unit,
    onToggleBetterGlassPerformance: (Boolean) -> Unit,
    onToggleProgressiveBlur: (Boolean) -> Unit,
    onToggleAutoFoldDock: (Boolean) -> Unit,
    onToggleDynamicTint: (Boolean) -> Unit,
    onScanOrGrantAudio: () -> Unit,
    onPlayTracks: (List<AudioTrack>, Int, Boolean) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val tracks by controller.libraryRepository.tracks.collectAsStateWithLifecycle(initialValue = emptyList())
    val currentTrack by controller.currentTrack.collectAsStateWithLifecycle()
    val isPlaying by remember(controller) {
        controller.snapshot.map { it.isPlaying }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)

    var selectedTab by remember { mutableStateOf(AcoustiQTab.HOME) }
    var isSearchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showSignalPathModal by remember { mutableStateOf(false) }
    var selectedTrackForOptions by remember { mutableStateOf<AudioTrack?>(null) }

    val homeListState = rememberLazyListState()
    val libraryListState = rememberLazyListState()
    val searchListState = rememberLazyListState()
    val inspectScrollState = rememberScrollState()

    val rawScrollBlurFraction by remember(selectedTab, isSearchActive) {
        derivedStateOf {
            when {
                isSearchActive -> listScrollBlurFraction(searchListState)
                selectedTab == AcoustiQTab.HOME -> listScrollBlurFraction(homeListState)
                selectedTab == AcoustiQTab.LIBRARY -> listScrollBlurFraction(libraryListState)
                else -> (inspectScrollState.value / 48f).coerceIn(0f, 1f)
            }
        }
    }
    val topBlurFraction by animateFloatAsState(
        targetValue = rawScrollBlurFraction,
        label = "topEdgeBlurFraction",
    )

    val glassActive = appearance.isLiquidGlass && isLiquidGlassSupported()
    val backdrop = rememberLayerBackdrop()
    val dockScrollState = remember { DockScrollState() }

    val navBottomDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val statusTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInsetDp = computeBottomChromeInsetDp(
        navBarBottomDp = navBottomDp.value,
        hasMiniPlayer = currentTrack != null,
    ).dp

    val filteredTracks = remember(tracks, searchQuery, isSearchActive) {
        val q = searchQuery.trim()
        if (!isSearchActive || q.isEmpty()) {
            tracks
        } else {
            tracks.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.artist.contains(q, ignoreCase = true) ||
                    it.album.contains(q, ignoreCase = true)
            }
        }
    }

    LaunchedEffect(selectedTab) {
        dockScrollState.expand()
    }

    CompositionLocalProvider(
        LocalBottomChromeInset provides bottomInsetDp,
        LocalAppBackdrop provides if (glassActive) backdrop else null,
        LocalGlassMode provides appearance.glassMode,
        LocalGlassPerformanceMode provides appearance.betterGlassPerformance,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.canvas),
        ) {
            // Content layer with opaque canvas floor recorded into LayerBackdrop
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (glassActive) Modifier.layerBackdrop(backdrop) else Modifier)
                    .background(colors.canvas)
                    .nestedScroll(dockScrollState.nestedScrollConnection),
            ) {
                when {
                    isSearchActive -> LibraryTabContent(
                        title = "Search",
                        tracks = filteredTracks,
                        listState = searchListState,
                        searchQuery = searchQuery,
                        showSearchInput = true,
                        onSearchQueryChange = { searchQuery = it },
                        currentTrackId = currentTrack?.id,
                        isPlaying = isPlaying,
                        hasAudioPermission = hasAudioPermission,
                        topInset = statusTopDp,
                        onRescan = onScanOrGrantAudio,
                        onTrackClick = { idx -> onPlayTracks(filteredTracks, idx, false) },
                        onTrackOptions = { track -> selectedTrackForOptions = track },
                    )

                    selectedTab == AcoustiQTab.HOME -> HomeTabContent(
                        controller = controller,
                        tracks = tracks,
                        listState = homeListState,
                        currentTrack = currentTrack,
                        isPlaying = isPlaying,
                        hasAudioPermission = hasAudioPermission,
                        topInset = statusTopDp,
                        onOpenSignalPath = { showSignalPathModal = true },
                        onScanOrGrant = onScanOrGrantAudio,
                        onPlayTracks = onPlayTracks,
                        onTrackOptions = { track -> selectedTrackForOptions = track },
                    )

                    selectedTab == AcoustiQTab.LIBRARY -> LibraryTabContent(
                        title = "Library",
                        tracks = tracks,
                        listState = libraryListState,
                        searchQuery = "",
                        showSearchInput = false,
                        onSearchQueryChange = {},
                        currentTrackId = currentTrack?.id,
                        isPlaying = isPlaying,
                        hasAudioPermission = hasAudioPermission,
                        topInset = statusTopDp,
                        onRescan = onScanOrGrantAudio,
                        onTrackClick = { idx -> onPlayTracks(tracks, idx, false) },
                        onTrackOptions = { track -> selectedTrackForOptions = track },
                    )

                    else -> InspectTabContent(
                        tracks = tracks,
                        scrollState = inspectScrollState,
                        topInset = statusTopDp,
                    )
                }
            }

            // Scroll-gated progressive top edge blur + bottom cubic fade scrim beneath floating chrome
            ProgressiveEdgeScrim(
                enabled = appearance.progressiveBlurEnabled,
                isTop = true,
                height = statusTopDp + 52.dp,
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

            // Floating top-right glass/matte Settings trigger
            AcoustiQChromeCircleButton(
                onClick = { showSettingsSheet = true },
                glassMode = appearance.glassMode,
                size = 44.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 10.dp, end = 18.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Settings",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }

            // Unified floating bottom chrome with SharedTransition morphing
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
                onOpenNowPlaying = { showSignalPathModal = true },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        start = BottomChromeMetrics.HORIZONTAL_MARGIN,
                        end = BottomChromeMetrics.HORIZONTAL_MARGIN,
                        bottom = navBottomDp + BottomChromeMetrics.CHROME_GAP,
                    ),
            )
        }
    }

    if (showSettingsSheet) {
        AppearancePreviewSheet(
            appearance = appearance,
            onSelectTheme = onSelectThemeMode,
            onSelectAccent = onSelectAccent,
            onSelectGlassMode = onSelectGlassMode,
            onToggleBetterGlassPerformance = onToggleBetterGlassPerformance,
            onToggleProgressiveBlur = onToggleProgressiveBlur,
            onToggleAutoFoldDock = onToggleAutoFoldDock,
            onToggleDynamicTint = onToggleDynamicTint,
            onDismiss = { showSettingsSheet = false },
        )
    }

    if (showSignalPathModal) {
        val snapshot by controller.snapshot.collectAsStateWithLifecycle()
        val pendingPosMs by controller.pendingRestorePositionMs.collectAsStateWithLifecycle()
        val signalPath by controller.signalPath.collectAsStateWithLifecycle()
        val activePosMs = if (snapshot.isPlaying || snapshot.isPaused) snapshot.positionMs else pendingPosMs
        val totalDurMs = snapshot.durationMs.takeIf { it > 0L } ?: currentTrack?.durationMs ?: 0L
        SignalPathDialog(
            signalPath = signalPath,
            hasActiveTrack = currentTrack != null,
            positionMs = activePosMs,
            durationMs = totalDurMs,
            onSeek = { controller.seekTo(it) },
            onDismiss = { showSignalPathModal = false },
        )
    }

    selectedTrackForOptions?.let { track ->
        TrackOptionsSheet(
            track = track,
            onPlay = {
                val idx = tracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                onPlayTracks(tracks, idx, false)
                selectedTrackForOptions = null
            },
            onPlayNext = {
                controller.enqueueNext(track)
                selectedTrackForOptions = null
            },
            onAddToQueue = {
                controller.enqueueEnd(track)
                selectedTrackForOptions = null
            },
            onInspectDetails = {
                selectedTrackForOptions = null
                isSearchActive = false
                selectedTab = AcoustiQTab.INSPECT
                dockScrollState.expand()
            },
            onDismiss = { selectedTrackForOptions = null },
        )
    }
}

@Composable
private fun TopTabHeader(
    title: String,
    subtitle: String? = null,
    trailingAction: (@Composable () -> Unit)? = null,
) {
    val colors = LocalAcoustiQColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 72.dp, top = 10.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = AcoustiQTypography.ScreenTitle,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = AcoustiQTypography.MonoTelemetry,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailingAction?.invoke()
    }
}

private fun listScrollBlurFraction(state: LazyListState): Float {
    val px = state.firstVisibleItemIndex * 160 + state.firstVisibleItemScrollOffset
    return (px / 56f).coerceIn(0f, 1f)
}

@Composable
private fun HomeTabContent(
    controller: PlaybackController,
    tracks: List<AudioTrack>,
    listState: LazyListState,
    currentTrack: AudioTrack?,
    isPlaying: Boolean,
    hasAudioPermission: Boolean,
    topInset: Dp,
    onOpenSignalPath: () -> Unit,
    onScanOrGrant: () -> Unit,
    onPlayTracks: (List<AudioTrack>, Int, Boolean) -> Unit,
    onTrackOptions: (AudioTrack) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val activeOutput by controller.activeOutput.collectAsStateWithLifecycle()
    val signalPath by controller.signalPath.collectAsStateWithLifecycle()
    val xRay by controller.xRayMetrics.collectAsStateWithLifecycle()

    val recentTracks = remember(tracks) { tracks.take(14) }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topInset, bottom = bottomChromePadding),
    ) {
        item {
            TopTabHeader(
                title = "Home",
                subtitle = "${activeOutput.label} · ${tracks.size} tracks",
            )
        }

        item {
            val verdictText = when (signalPath.verdict) {
                SignalPathVerdict.BIT_PERFECT -> "Bit-Perfect"
                SignalPathVerdict.DIRECT_TO_HAL -> "Direct HAL"
                SignalPathVerdict.MIXED_OR_LOSSY -> "System Mixer"
            }
            val xRaySuffix = when {
                xRay.hasMeasuredSamples && xRay.isPadded16Bit -> "Padded 16b"
                xRay.hasMeasuredSamples -> "${xRay.effectiveBitDepth}-bit"
                xRay.hasDynamicsSample -> "16b PCM"
                else -> signalPath.driverLabel
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(CircleShape)
                    .background(colors.surface)
                    .border(0.5.dp, colors.hairline, CircleShape)
                    .clickable(onClick = onOpenSignalPath)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "$verdictText · ${signalPath.outputBitDepth}b/${signalPath.outputRateHz / 1000}k",
                    style = AcoustiQTypography.MonoTelemetry,
                    color = if (signalPath.verdict == SignalPathVerdict.BIT_PERFECT) {
                        colors.genuineEmerald
                    } else {
                        colors.textPrimary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = xRaySuffix,
                    style = AcoustiQTypography.MonoBadge,
                    color = colors.textSecondary,
                    maxLines = 1,
                )
            }
        }

        if (tracks.isEmpty()) {
            item {
                EmptyLibraryState(
                    hasAudioPermission = hasAudioPermission,
                    onScanOrGrant = onScanOrGrant,
                )
            }
        } else {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "RECENT",
                        style = AcoustiQTypography.SectionHeader,
                        color = colors.textSecondary,
                    )
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.surfaceElevated)
                            .border(0.5.dp, colors.hairline, CircleShape)
                            .clickable { onPlayTracks(tracks, 0, true) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Shuffle All",
                            style = AcoustiQTypography.DockLabel,
                            color = colors.textPrimary,
                        )
                    }
                }
            }
            itemsIndexed(recentTracks, key = { _, t -> t.id }) { idx, track ->
                TrackListRow(
                    track = track,
                    isCurrentTrack = currentTrack?.id == track.id,
                    isPlaying = isPlaying,
                    onClick = { onPlayTracks(tracks, idx, false) },
                    onOptionsClick = { onTrackOptions(track) },
                    showDivider = idx < recentTracks.lastIndex,
                )
            }
        }
    }
}

@Composable
private fun LibraryTabContent(
    title: String,
    tracks: List<AudioTrack>,
    listState: LazyListState,
    searchQuery: String,
    showSearchInput: Boolean,
    onSearchQueryChange: (String) -> Unit,
    currentTrackId: Long?,
    isPlaying: Boolean,
    hasAudioPermission: Boolean,
    topInset: Dp,
    onRescan: () -> Unit,
    onTrackClick: (Int) -> Unit,
    onTrackOptions: (AudioTrack) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val searchFocus = remember { FocusRequester() }

    LaunchedEffect(showSearchInput) {
        if (showSearchInput) {
            runCatching { searchFocus.requestFocus() }
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topInset, bottom = bottomChromePadding),
    ) {
        item {
            TopTabHeader(
                title = title,
                subtitle = "${tracks.size} tracks",
                trailingAction = if (hasAudioPermission && !showSearchInput) {
                    {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.surfaceElevated)
                                .border(0.5.dp, colors.hairline, CircleShape)
                                .clickable(onClick = onRescan)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Rescan library",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Rescan",
                                style = AcoustiQTypography.DockLabel,
                                color = colors.textPrimary,
                            )
                        }
                    }
                } else {
                    null
                },
            )
        }

        item {
            AnimatedVisibility(
                visible = showSearchInput,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 6.dp)
                        .focusRequester(searchFocus),
                    placeholder = {
                        Text(
                            text = "Filter title, artist, album",
                            style = AcoustiQTypography.RowSubtitle,
                            color = colors.textSecondary,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = colors.textSecondary,
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear",
                                    tint = colors.textSecondary,
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = colors.surface,
                        unfocusedContainerColor = colors.surface,
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.hairline,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                    ),
                )
            }
        }

        if (tracks.isEmpty()) {
            item {
                EmptyLibraryState(
                    hasAudioPermission = hasAudioPermission,
                    onScanOrGrant = onRescan,
                )
            }
        } else {
            itemsIndexed(tracks, key = { _, t -> t.id }) { idx, track ->
                TrackListRow(
                    track = track,
                    isCurrentTrack = currentTrackId == track.id,
                    isPlaying = isPlaying,
                    onClick = { onTrackClick(idx) },
                    onOptionsClick = { onTrackOptions(track) },
                    showDivider = idx < tracks.lastIndex,
                )
            }
        }
    }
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
        TopTabHeader(
            title = "Inspect",
            subtitle = "$losslessCount lossless · $lossyCount lossy",
        )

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

@Composable
private fun EmptyLibraryState(
    hasAudioPermission: Boolean,
    onScanOrGrant: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = if (hasAudioPermission) "No matching tracks" else "Audio storage permission required",
            style = AcoustiQTypography.RowTitle,
            color = colors.textPrimary,
        )
        Button(
            onClick = onScanOrGrant,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.accent,
                contentColor = colors.onAccent,
            ),
        ) {
            Text(
                text = if (hasAudioPermission) "Scan Library" else "Grant Permission",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
