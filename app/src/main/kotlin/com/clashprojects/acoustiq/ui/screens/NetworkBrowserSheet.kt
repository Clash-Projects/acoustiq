package com.clashprojects.acoustiq.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.network.NetworkEntry
import com.clashprojects.acoustiq.network.NetworkShareConfig
import com.clashprojects.acoustiq.network.NetworkShareManager
import com.clashprojects.acoustiq.network.NetworkSharePaths
import com.clashprojects.acoustiq.storage.StorageUsageScanner
import com.clashprojects.acoustiq.ui.components.LocalOverlayActive
import com.clashprojects.acoustiq.ui.components.rememberOverlayProgress
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Shared flat, zero-blur folder browser for local network shares.
 * Step 1 drives it with WebDAV; Step 2 (SMB2/3) reuses the exact same view.
 */
@Composable
fun NetworkBrowserSheet(
    share: NetworkShareConfig,
    manager: NetworkShareManager,
    onPlayEntry: suspend (NetworkEntry, (Long, Long) -> Unit) -> Result<Unit>,
    onInspectEntry: suspend (NetworkEntry, (Long, Long) -> Unit) -> Result<Unit>,
    onMessage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val overlayActive = LocalOverlayActive.current
    val progress = rememberOverlayProgress()
    val alpha = progress.coerceIn(0f, 1f)
    val scope = rememberCoroutineScope()

    val stack = remember(share.id) { mutableStateListOf(share.basePath) }
    var entries by remember(share.id) { mutableStateOf<List<NetworkEntry>>(emptyList()) }
    var loading by remember(share.id) { mutableStateOf(false) }
    var errorText by remember(share.id) { mutableStateOf<String?>(null) }
    var activeDownloadPath by remember(share.id) { mutableStateOf<String?>(null) }
    var downloadLabel by remember(share.id) { mutableStateOf("") }
    var downloadJob by remember(share.id) { mutableStateOf<Job?>(null) }
    var refreshTick by remember(share.id) { mutableStateOf(0) }

    val currentPath = stack.lastOrNull().orEmpty()

    BackHandler(enabled = overlayActive) {
        if (stack.size > 1) {
            stack.removeAt(stack.lastIndex)
        } else {
            downloadJob?.cancel()
            onDismiss()
        }
    }

    LaunchedEffect(share.id, currentPath, refreshTick) {
        loading = true
        errorText = null
        val result = manager.listFolder(share, currentPath)
        loading = false
        result.onSuccess { listing ->
            entries = listing.entries
        }.onFailure { err ->
            entries = emptyList()
            errorText = err.message ?: "Could not load folder"
        }
    }

    fun startFetch(
        entry: NetworkEntry,
        action: suspend (NetworkEntry, (Long, Long) -> Unit) -> Result<Unit>,
    ) {
        if (activeDownloadPath != null) return
        activeDownloadPath = entry.path
        downloadLabel = "Caching..."
        downloadJob = scope.launch {
            val result = action(entry) { read, total ->
                downloadLabel = if (total > 0L) {
                    val pct = ((read.toDouble() / total.toDouble()) * 100.0).toInt().coerceIn(0, 100)
                    "$pct%"
                } else {
                    StorageUsageScanner.formatBytes(read)
                }
            }
            activeDownloadPath = null
            downloadLabel = ""
            result.onFailure { err ->
                onMessage(err.message ?: "Could not load track")
            }
        }
    }

    val subtitleText = buildString {
        append(share.type.label)
        val clean = currentPath
            .removePrefix(share.endpoint)
            .trim('/')
        if (clean.isNotEmpty()) {
            append(" · /")
            append(clean)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { this.alpha = alpha }
            .background(colors.canvas)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                Text(
                    text = share.name,
                    style = AcoustiQTypography.ScreenTitle.copy(fontSize = 22.sp, lineHeight = 26.sp),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(colors.textPrimary.copy(alpha = if (colors.isDark) 0.10f else 0.06f))
                        .clickable(enabled = !loading) { refreshTick++ },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            Text(
                text = subtitleText,
                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.5.sp),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp),
            )

            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)

            when {
                loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(26.dp),
                            strokeWidth = 2.5.dp,
                            color = colors.accent,
                        )
                    }
                }

                errorText != null -> {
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

                entries.isEmpty() -> {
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
                        contentPadding = PaddingValues(bottom = 24.dp),
                    ) {
                        itemsIndexed(entries, key = { _, item -> item.path }) { idx, entry ->
                            if (idx > 0) {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = colors.hairline,
                                    modifier = Modifier.padding(start = 64.dp),
                                )
                            }
                            NetworkEntryRow(
                                entry = entry,
                                isDownloading = activeDownloadPath == entry.path,
                                downloadLabel = if (activeDownloadPath == entry.path) downloadLabel else "",
                                onClick = {
                                    if (entry.isFolder) {
                                        stack.add(entry.path)
                                    } else {
                                        startFetch(entry, onPlayEntry)
                                    }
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

@Composable
private fun NetworkEntryRow(
    entry: NetworkEntry,
    isDownloading: Boolean,
    downloadLabel: String,
    onClick: () -> Unit,
    onInspect: (() -> Unit)?,
) {
    val colors = LocalAcoustiQColors.current
    val formatToken = remember(entry.displayName, entry.path, entry.isFolder) {
        if (entry.isFolder) {
            ""
        } else {
            NetworkSharePaths.extensionOf(entry.displayName.ifBlank { entry.path })
                .uppercase(Locale.ROOT)
        }
    }
    val subtitle = when {
        isDownloading -> "Downloading to temporary cache · $downloadLabel"
        entry.isFolder -> "Folder"
        entry.sizeBytes > 0L -> StorageUsageScanner.formatBytes(entry.sizeBytes)
        else -> "Audio file"
    }

    // Flat zero-blur row with uniform height and max 4 visual elements.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    if (entry.isFolder) colors.accent.copy(alpha = 0.14f)
                    else colors.textPrimary.copy(alpha = if (colors.isDark) 0.08f else 0.06f),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (entry.isFolder) Icons.Rounded.Folder else Icons.Rounded.AudioFile,
                contentDescription = null,
                tint = if (entry.isFolder) colors.accent else colors.textSecondary,
                modifier = Modifier.size(19.dp),
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = entry.displayName,
                style = AcoustiQTypography.RowTitle.copy(fontSize = 14.5.sp),
                color = colors.textPrimary,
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
        } else {
            if (isDownloading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = colors.accent,
                )
            } else {
                Text(
                    text = formatToken,
                    style = AcoustiQTypography.MonoBadge.copy(fontSize = 11.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                )
            }
            if (onInspect != null && !isDownloading) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onInspect),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Inspect",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
    }
}
