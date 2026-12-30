package com.clashprojects.acoustiq.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.clashprojects.acoustiq.network.NetworkEntry
import com.clashprojects.acoustiq.network.NetworkListing
import com.clashprojects.acoustiq.network.NetworkShareConfig
import com.clashprojects.acoustiq.network.NetworkShareManager
import com.clashprojects.acoustiq.network.NetworkSharePaths
import com.clashprojects.acoustiq.network.OfflineSaver
import com.clashprojects.acoustiq.playback.PlaybackController
import com.clashprojects.acoustiq.storage.StorageUsageScanner
import com.clashprojects.acoustiq.ui.chrome.AcoustiQMiniPlayer
import com.clashprojects.acoustiq.ui.chrome.LocalAppBackdrop
import com.clashprojects.acoustiq.ui.chrome.LocalGlassMode
import com.clashprojects.acoustiq.ui.chrome.isLiquidGlassSupported
import com.clashprojects.acoustiq.ui.components.ActivePlayingBars
import com.clashprojects.acoustiq.ui.components.LocalOverlayActive
import com.clashprojects.acoustiq.ui.components.acoustiQPageTransition
import com.clashprojects.acoustiq.ui.components.rememberOverlayProgress
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.GlassMode
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Locale

private data class BatchSaveProgress(
    val done: Int,
    val total: Int,
    val currentFileFraction: Float,
)

/**
 * Shared flat, zero-blur folder browser for local network shares.
 * Supports WebDAV and SMB2/3 with smooth page glides, batch Save all, and frosted Mini-Player.
 */
@Composable
fun NetworkBrowserSheet(
    share: NetworkShareConfig,
    controller: PlaybackController,
    browserBackdrop: LayerBackdrop?,
    currentTrackPath: String?,
    isPlaying: Boolean,
    allowOnlineCovers: Boolean,
    wifiOnlyCovers: Boolean,
    onPlayEntry: suspend (NetworkEntry, (Long, Long) -> Unit) -> Result<Unit>,
    onQueueEntry: suspend (NetworkEntry, Boolean, (Long, Long) -> Unit) -> Result<Unit>,
    onSaveEntry: suspend (NetworkEntry, (Long, Long) -> Unit) -> Result<Unit>,
    onInspectEntry: suspend (NetworkEntry, (Long, Long) -> Unit) -> Result<Unit>,
    onOpenNowPlaying: () -> Unit,
    onMessage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val manager = controller.networkShares
    val context = LocalContext.current
    val colors = LocalAcoustiQColors.current
    val overlayActive = LocalOverlayActive.current
    val progress = rememberOverlayProgress()
    val alpha = progress.coerceIn(0f, 1f)
    val scope = rememberCoroutineScope()

    val stack = remember(share.id) { mutableStateListOf(share.basePath) }
    // Keep fetched folders in memory for the open session so back-slide transitions stay instant.
    var folderListings by remember(share.id) { mutableStateOf<Map<String, NetworkListing>>(emptyMap()) }
    var loading by remember(share.id) { mutableStateOf(false) }
    var errorText by remember(share.id) { mutableStateOf<String?>(null) }
    var activeDownloadPath by remember(share.id) { mutableStateOf<String?>(null) }
    var downloadLabel by remember(share.id) { mutableStateOf("") }
    var downloadJob by remember(share.id) { mutableStateOf<Job?>(null) }
    var batchProgress by remember(share.id) { mutableStateOf<BatchSaveProgress?>(null) }
    var batchJob by remember(share.id) { mutableStateOf<Job?>(null) }
    var refreshTick by remember(share.id) { mutableIntStateOf(0) }
    var cacheTick by remember(share.id) { mutableIntStateOf(0) }
    var savedNames by remember(share.id) { mutableStateOf<Set<String>>(emptySet()) }
    val savedFilesRevision by controller.savedFilesRevision.collectAsStateWithLifecycle()

    LaunchedEffect(share.id, cacheTick, savedFilesRevision) {
        savedNames = OfflineSaver.listSavedFileNames(context)
    }

    val currentPath = stack.lastOrNull().orEmpty()
    val currentListing = folderListings[currentPath]
    val entries = currentListing?.entries.orEmpty()
    val unsavedAudio = remember(entries, savedNames) {
        entries.filter {
            !it.isFolder && OfflineSaver.sanitizeFileName(it.displayName).lowercase(Locale.ROOT) !in savedNames
        }
    }
    val hasMiniPlayer = currentTrackPath != null
    val glassActive = LocalGlassMode.current != GlassMode.OFF && isLiquidGlassSupported() && browserBackdrop != null

    val refreshRotation = if (loading) {
        rememberInfiniteTransition(label = "netRefreshSpin").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "refreshDeg",
        )
    } else {
        null
    }

    BackHandler(enabled = overlayActive) {
        if (stack.size > 1) {
            stack.removeAt(stack.lastIndex)
        } else {
            downloadJob?.cancel()
            batchJob?.cancel()
            onDismiss()
        }
    }

    LaunchedEffect(share.id, currentPath, refreshTick) {
        val forceRefresh = refreshTick > 0
        if (!forceRefresh && folderListings.containsKey(currentPath)) {
            loading = false
            errorText = null
            return@LaunchedEffect
        }
        loading = true
        errorText = null
        val result = manager.listFolder(share, currentPath)
        loading = false
        result.onSuccess { listing ->
            folderListings = folderListings + (currentPath to listing)
            refreshTick = 0
        }.onFailure { err ->
            errorText = err.message ?: "Could not load folder"
            refreshTick = 0
        }
    }

    fun cancelActiveDownload() {
        downloadJob?.cancel()
        downloadJob = null
        activeDownloadPath = null
        downloadLabel = ""
    }

    fun cancelBatchSave() {
        batchJob?.cancel()
        batchJob = null
        batchProgress = null
        activeDownloadPath = null
        downloadLabel = ""
    }

    fun startFetch(
        entry: NetworkEntry,
        action: suspend (NetworkEntry, (Long, Long) -> Unit) -> Result<Unit>,
    ) {
        if (batchJob != null) return
        if (activeDownloadPath == entry.path) {
            cancelActiveDownload()
            return
        }
        if (activeDownloadPath != null) return
        activeDownloadPath = entry.path
        downloadLabel = "Caching..."
        downloadJob = scope.launch {
            try {
                val result = action(entry) { read, total ->
                    downloadLabel = if (total > 0L) {
                        val pct = ((read.toDouble() / total.toDouble()) * 100.0).toInt().coerceIn(0, 100)
                        "$pct%"
                    } else {
                        StorageUsageScanner.formatBytes(read)
                    }
                }
                cacheTick++
                result.onFailure { err ->
                    if (err !is CancellationException) {
                        onMessage(err.message ?: "Could not load track")
                    }
                }
            } catch (_: CancellationException) {
                // User cancelled download; partial temp file is cleaned up by the cache writer.
            } finally {
                if (activeDownloadPath == entry.path) {
                    activeDownloadPath = null
                    downloadLabel = ""
                    downloadJob = null
                }
            }
        }
    }

    fun startBatchSave(targets: List<NetworkEntry>) {
        if (targets.isEmpty() || batchJob != null) return
        cancelActiveDownload()
        batchProgress = BatchSaveProgress(done = 0, total = targets.size, currentFileFraction = 0f)
        batchJob = scope.launch {
            var savedCount = 0
            try {
                targets.forEachIndexed { idx, entry ->
                    activeDownloadPath = entry.path
                    downloadLabel = "0%"
                    batchProgress = BatchSaveProgress(done = idx, total = targets.size, currentFileFraction = 0f)
                    val result = controller.saveNetworkTrackOffline(
                        config = share,
                        entry = entry,
                        rescanAfter = false,
                    ) { read, total ->
                        val frac = if (total > 0L) (read.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                        downloadLabel = if (total > 0L) "${(frac * 100f).toInt()}%" else StorageUsageScanner.formatBytes(read)
                        batchProgress = BatchSaveProgress(done = idx, total = targets.size, currentFileFraction = frac)
                    }
                    result.onSuccess { res ->
                        if (res is OfflineSaver.SaveResult.Saved) savedCount++
                        val key = OfflineSaver.sanitizeFileName(entry.displayName).lowercase(Locale.ROOT)
                        savedNames = savedNames + key
                    }
                }
            } catch (_: CancellationException) {
                // Keep all songs saved so far; rescan runs in finally.
            } finally {
                activeDownloadPath = null
                downloadLabel = ""
                batchProgress = null
                batchJob = null
                if (savedCount > 0) {
                    controller.libraryRepository.scanNow()
                    controller.notifySavedFilesChanged()
                    cacheTick++
                    onMessage("Saved $savedCount ${if (savedCount == 1) "track" else "tracks"} to Music/${OfflineSaver.SUBFOLDER_NAME}")
                }
            }
        }
    }

    val folderCount = remember(entries) { entries.count { it.isFolder } }
    val trackCount = remember(entries) { entries.count { !it.isFolder } }
    val subtitleText = buildString {
        append(share.type.label)
        val clean = currentPath
            .removePrefix(share.endpoint)
            .trim('/')
        if (clean.isNotEmpty()) {
            append(" · /")
            append(clean)
        } else if (!loading && errorText == null && entries.isNotEmpty()) {
            if (folderCount > 0) append(" · $folderCount ${if (folderCount == 1) "folder" else "folders"}")
            if (trackCount > 0) append(" · $trackCount ${if (trackCount == 1) "track" else "tracks"}")
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                this.alpha = alpha
                translationX = (1f - alpha) * 28.dp.toPx()
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
    ) {
        // Record opaque canvas + list rows inside layerBackdrop so glass blur matches Home/Library.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (glassActive) Modifier.layerBackdrop(browserBackdrop) else Modifier)
                .background(colors.canvas),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(colors.textPrimary.copy(alpha = if (colors.isDark) 0.10f else 0.06f))
                            .clickable {
                                if (stack.size > 1) {
                                    stack.removeAt(stack.lastIndex)
                                } else {
                                    downloadJob?.cancel()
                                    batchJob?.cancel()
                                    onDismiss()
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Text(
                            text = share.name,
                            style = AcoustiQTypography.ScreenTitle.copy(fontSize = 21.sp, lineHeight = 25.sp),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = subtitleText,
                            style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp, fontFeatureSettings = "tnum"),
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(colors.textPrimary.copy(alpha = if (colors.isDark) 0.10f else 0.06f))
                            .clickable(enabled = !loading && batchJob == null) { refreshTick++ },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh",
                            tint = colors.textPrimary,
                            modifier = Modifier
                                .size(19.dp)
                                .graphicsLayer {
                                    rotationZ = refreshRotation?.value ?: 0f
                                },
                        )
                    }
                }

                HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)

                val activeBatch = batchProgress
                if (activeBatch != null || (!loading && unsavedAudio.isNotEmpty())) {
                    BatchSaveStrip(
                        unsavedCount = unsavedAudio.size,
                        progress = activeBatch,
                        onSaveAll = { startBatchSave(unsavedAudio) },
                        onCancel = { cancelBatchSave() },
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                }

                AnimatedContent(
                    targetState = stack.size to currentPath,
                    transitionSpec = { acoustiQPageTransition(forward = targetState.first >= initialState.first) },
                    label = "networkFolderPage",
                ) { (_, pagePath) ->
                    val pageListing = folderListings[pagePath]
                    val pageEntries = pageListing?.entries.orEmpty()
                    val pageCover = pageListing?.folderCover
                    val showPageLoading = loading && pageListing == null
                    when {
                        showPageLoading -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(26.dp),
                                    strokeWidth = 2.5.dp,
                                    color = colors.accent,
                                )
                            }
                        }

                        errorText != null && pageListing == null -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = errorText.orEmpty(),
                                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 14.sp),
                                    color = colors.textSecondary,
                                )
                                Text(
                                    text = "Retry",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.accent,
                                    modifier = Modifier
                                        .padding(top = 14.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { refreshTick++ }
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                )
                            }
                        }

                        pageEntries.isEmpty() -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = "No folders or audio files here",
                                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 14.sp),
                                    color = colors.textSecondary,
                                )
                            }
                        }

                        else -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = if (hasMiniPlayer) 96.dp else 28.dp),
                            ) {
                                itemsIndexed(pageEntries, key = { _, item -> item.path }) { idx, entry ->
                                    if (idx > 0) {
                                        HorizontalDivider(
                                            thickness = 0.5.dp,
                                            color = colors.hairline,
                                            modifier = Modifier.padding(start = 70.dp),
                                        )
                                    }
                                    val cachedFile = remember(share.id, entry.path, cacheTick) {
                                        if (entry.isFolder) null
                                        else manager.cache.cacheFileFor(share.id, entry.path, entry.displayName)
                                    }
                                    val safeFileName = remember(entry.displayName) {
                                        OfflineSaver.sanitizeFileName(entry.displayName).lowercase(Locale.ROOT)
                                    }
                                    val isSaved = !entry.isFolder && safeFileName in savedNames
                                    val isCached = cachedFile != null && manager.cache.isCached(share.id, entry.path, entry.displayName)
                                    val playingSavedMatch = !entry.isFolder && currentTrackPath != null &&
                                        currentTrackPath.replace('\\', '/').lowercase(Locale.ROOT)
                                            .endsWith("/${OfflineSaver.SUBFOLDER_NAME.lowercase(Locale.ROOT)}/$safeFileName")
                                    val isCurrent = playingSavedMatch ||
                                        (cachedFile != null && currentTrackPath == cachedFile.absolutePath)
                                    NetworkEntryRow(
                                        share = share,
                                        entry = entry,
                                        folderCover = pageCover,
                                        manager = manager,
                                        allowOnlineCovers = allowOnlineCovers,
                                        wifiOnlyCovers = wifiOnlyCovers,
                                        isCached = isCached,
                                        isSaved = isSaved,
                                        isCurrent = isCurrent,
                                        isPlaying = isCurrent && isPlaying,
                                        isDownloading = activeDownloadPath == entry.path,
                                        downloadLabel = if (activeDownloadPath == entry.path) downloadLabel else "",
                                        onClick = {
                                            if (entry.isFolder) {
                                                stack.add(entry.path)
                                            } else {
                                                startFetch(entry, onPlayEntry)
                                            }
                                        },
                                        onPlayNext = if (!entry.isFolder) {
                                            { startFetch(entry) { e, p -> onQueueEntry(e, true, p) } }
                                        } else null,
                                        onAddToQueue = if (!entry.isFolder) {
                                            { startFetch(entry) { e, p -> onQueueEntry(e, false, p) } }
                                        } else null,
                                        onSave = if (!entry.isFolder) {
                                            { startFetch(entry, onSaveEntry) }
                                        } else {
                                            null
                                        },
                                        onCancel = {
                                            if (batchJob != null) cancelBatchSave() else cancelActiveDownload()
                                        },
                                        onInspect = if (!entry.isFolder) {
                                            { startFetch(entry, onInspectEntry) }
                                        } else {
                                            null
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (hasMiniPlayer) {
            CompositionLocalProvider(
                LocalAppBackdrop provides if (glassActive) browserBackdrop else null,
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AcoustiQMiniPlayer(
                        controller = controller,
                        isCompactInline = false,
                        onOpenNowPlaying = onOpenNowPlaying,
                    )
                }
            }
        }
    }
}

@Composable
private fun BatchSaveStrip(
    unsavedCount: Int,
    progress: BatchSaveProgress?,
    onSaveAll: () -> Unit,
    onCancel: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val label = if (progress != null) {
                val pct = (((progress.done + progress.currentFileFraction) / progress.total.coerceAtLeast(1)) * 100f)
                    .toInt().coerceIn(0, 100)
                "Saving ${progress.done + 1} of ${progress.total} · $pct%"
            } else {
                "$unsavedCount unsaved ${if (unsavedCount == 1) "track" else "tracks"}"
            }
            Text(
                text = label,
                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.5.sp, fontFeatureSettings = "tnum"),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 10.dp),
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        if (progress != null) colors.fakeCoral.copy(alpha = if (colors.isDark) 0.16f else 0.11f)
                        else colors.textPrimary.copy(alpha = if (colors.isDark) 0.09f else 0.06f),
                    )
                    .clickable(onClick = if (progress != null) onCancel else onSaveAll)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = if (progress != null) "Cancel" else "Save all",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (progress != null) colors.fakeCoral else colors.textPrimary,
                )
            }
        }
        if (progress != null) {
            val overall = ((progress.done + progress.currentFileFraction) / progress.total.coerceAtLeast(1))
                .coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(colors.textPrimary.copy(alpha = if (colors.isDark) 0.10f else 0.08f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(overall)
                        .fillMaxHeight()
                        .background(colors.accent),
                )
            }
        }
    }
}

@Composable
private fun NetworkEntryRow(
    share: NetworkShareConfig,
    entry: NetworkEntry,
    folderCover: NetworkEntry?,
    manager: NetworkShareManager,
    allowOnlineCovers: Boolean,
    wifiOnlyCovers: Boolean,
    isCached: Boolean,
    isSaved: Boolean,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isDownloading: Boolean,
    downloadLabel: String,
    onClick: () -> Unit,
    onPlayNext: (() -> Unit)?,
    onAddToQueue: (() -> Unit)?,
    onSave: (() -> Unit)?,
    onCancel: () -> Unit,
    onInspect: (() -> Unit)?,
) {
    val colors = LocalAcoustiQColors.current
    var menuOpen by remember(entry.path) { mutableStateOf(false) }

    val displayTitle = remember(entry.displayName, entry.isFolder) {
        if (entry.isFolder) entry.displayName else NetworkSharePaths.displayTitleWithoutExtension(entry.displayName)
    }
    val formatToken = remember(entry.displayName, entry.path, entry.isFolder) {
        if (entry.isFolder) ""
        else NetworkSharePaths.extensionOf(entry.displayName.ifBlank { entry.path }).uppercase(Locale.ROOT)
    }
    val thumb by produceState<Bitmap?>(
        initialValue = null,
        key1 = entry.path,
        key2 = entry.isFolder,
        key3 = folderCover?.path,
    ) {
        if (!entry.isFolder) {
            value = manager.coverLoader.loadThumbnail(
                share = share,
                entry = entry,
                folderCover = folderCover,
                allowOnlineFallback = allowOnlineCovers,
                wifiOnly = wifiOnlyCovers,
            )
        }
    }

    val subtitle = when {
        isDownloading -> "Working $downloadLabel · Tap to cancel"
        entry.isFolder -> "Folder"
        entry.sizeBytes > 0L && isSaved -> "${StorageUsageScanner.formatBytes(entry.sizeBytes)} · Saved"
        entry.sizeBytes > 0L && isCached -> "${StorageUsageScanner.formatBytes(entry.sizeBytes)} · Cached"
        entry.sizeBytes > 0L -> StorageUsageScanner.formatBytes(entry.sizeBytes)
        isSaved -> "Saved"
        isCached -> "Cached"
        else -> "Audio file"
    }

    // Flat zero-blur row with uniform height and calm Option A trailing controls.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(62.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    if (entry.isFolder) colors.accent.copy(alpha = 0.14f)
                    else colors.textPrimary.copy(alpha = if (colors.isDark) 0.08f else 0.06f),
                ),
            contentAlignment = Alignment.Center,
        ) {
            val bmp = thumb
            if (bmp != null && !entry.isFolder) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (!isCurrent) {
                Icon(
                    imageVector = if (entry.isFolder) Icons.Rounded.Folder else Icons.Rounded.AudioFile,
                    contentDescription = null,
                    tint = if (entry.isFolder) colors.accent else colors.textSecondary,
                    modifier = Modifier.size(19.dp),
                )
            }
            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(if (bmp != null) Color.Black.copy(alpha = 0.48f) else colors.accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    ActivePlayingBars(
                        color = if (bmp != null) Color.White else colors.accent,
                        isAnimating = isPlaying,
                    )
                }
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = displayTitle,
                style = AcoustiQTypography.RowTitle.copy(fontSize = 14.5.sp),
                color = if (isCurrent) colors.accent else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp, fontFeatureSettings = "tnum"),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (entry.isFolder) {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = colors.textSecondary.copy(alpha = 0.55f),
                modifier = Modifier.size(18.dp),
            )
        } else if (isDownloading) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = colors.accent,
            )
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onCancel),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Cancel download",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(17.dp),
                )
            }
        } else {
            Text(
                text = formatToken,
                style = AcoustiQTypography.MonoBadge.copy(fontSize = 11.sp),
                color = colors.textSecondary,
                maxLines = 1,
            )
            if (onSave != null) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onSave),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isSaved) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                        contentDescription = if (isSaved) "Saved to device" else "Save to device",
                        tint = if (isSaved) colors.genuineEmerald else colors.textSecondary,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
            Box {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { menuOpen = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Track options",
                        tint = colors.textSecondary.copy(alpha = 0.78f),
                        modifier = Modifier.size(18.dp),
                    )
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    containerColor = colors.surface,
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = if (isSaved) "Play saved copy" else "Play",
                                color = colors.textPrimary,
                            )
                        },
                        onClick = {
                            menuOpen = false
                            onClick()
                        },
                    )
                    if (onPlayNext != null) {
                        DropdownMenuItem(
                            text = { Text("Play next", color = colors.textPrimary) },
                            onClick = { menuOpen = false; onPlayNext() },
                        )
                    }
                    if (onAddToQueue != null) {
                        DropdownMenuItem(
                            text = { Text("Add to queue", color = colors.textPrimary) },
                            onClick = { menuOpen = false; onAddToQueue() },
                        )
                    }
                    if (!isSaved && onSave != null) {
                        DropdownMenuItem(
                            text = { Text("Save to device", color = colors.textPrimary) },
                            onClick = {
                                menuOpen = false
                                onSave()
                            },
                        )
                    }
                    if (onInspect != null) {
                        DropdownMenuItem(
                            text = { Text("Inspect track", color = colors.textPrimary) },
                            onClick = {
                                menuOpen = false
                                onInspect()
                            },
                        )
                    }
                }
            }
        }
    }
}
