package com.clashprojects.acoustiq.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.AppInstallerBridge
import com.clashprojects.acoustiq.online.MediaOverrideStore
import com.clashprojects.acoustiq.playback.PlaybackController
import com.clashprojects.acoustiq.storage.StorageUsageScanner
import com.clashprojects.acoustiq.storage.StorageUsageSnapshot
import com.clashprojects.acoustiq.ui.components.TrackArtworkLoader
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Flat, zero-blur disk usage screen with a thin segmented meter, tabular sizes,
 * targeted one-tap cleanup, confirmation on custom files, and Backup / Restore.
 */
@Composable
fun StorageSettingsPage(
    showBack: Boolean,
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalAcoustiQColors.current
    val scope = rememberCoroutineScope()

    var snapshot by remember { mutableStateOf(StorageUsageSnapshot()) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var confirmClearCustom by remember { mutableStateOf(false) }

    LaunchedEffect(refreshTick) {
        snapshot = withContext(Dispatchers.IO) { StorageUsageScanner.scan(context) }
    }

    val violetColor = if (colors.isDark) Color(0xFFA78BFA) else Color(0xFF6D28D9)
    val networkCacheColor = if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
    val slateColor = Color(0xFF64748B)

    fun clearAction(toastPrefix: String, work: () -> Long) {
        scope.launch {
            val freed = withContext(Dispatchers.IO) { work() }
            refreshTick++
            onMessage("$toastPrefix ${StorageUsageScanner.formatBytes(freed)}")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        SettingsHeaderBar(title = "Storage", showBack = showBack, onBack = onBack)

        // Hero summary card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(colors.surface)
                .border(0.5.dp, colors.hairline, RoundedCornerShape(18.dp))
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    text = StorageUsageScanner.formatBytes(snapshot.totalAppBytes),
                    style = AcoustiQTypography.ScreenTitle.copy(
                        fontSize = 28.sp,
                        lineHeight = 32.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = colors.textPrimary,
                )
                Text(
                    text = "${StorageUsageScanner.formatBytes(snapshot.deviceFreeBytes)} free",
                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp, fontFeatureSettings = "tnum"),
                    color = colors.textSecondary,
                )
            }
            Text(
                text = "AcoustiQ uses ${snapshot.devicePercentLabel} of device storage.",
                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp, fontFeatureSettings = "tnum"),
                color = colors.textSecondary,
                modifier = Modifier.padding(top = 4.dp),
            )
            StorageMeterBar(
                snapshot = snapshot,
                fetchedColor = colors.accent,
                cacheColor = colors.suspiciousAmber,
                networkCacheColor = networkCacheColor,
                customColor = violetColor,
                updatesColor = colors.genuineEmerald,
                dbColor = slateColor,
                modifier = Modifier.padding(top = 14.dp, bottom = 7.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Stored only on your device",
                    fontSize = 11.sp,
                    color = colors.textSecondary.copy(alpha = 0.78f),
                )
                Text(
                    text = "Audio files untouched",
                    fontSize = 11.sp,
                    color = colors.textSecondary.copy(alpha = 0.78f),
                )
            }
        }

        SettingsGroupLabel("Breakdown")
        SettingsGroupCard {
            StorageBreakdownRow(colors.accent, "Fetched covers & lyrics", "Saved permanently for offline play", snapshot.fetchedBytes)
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            StorageBreakdownRow(colors.suspiciousAmber, "Thumbnail cache", "Rebuilds automatically when scrolling", snapshot.cacheBytes)
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            StorageBreakdownRow(networkCacheColor, "Network playback cache", "Temporary copies of songs played from network shares", snapshot.networkCacheBytes)
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            StorageBreakdownRow(violetColor, "Custom covers & lyrics", "Images and .lrc files you selected", snapshot.customTotalBytes)
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            StorageBreakdownRow(colors.genuineEmerald, "Update downloads", "Temporary APK installer files", snapshot.updatesBytes)
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            StorageBreakdownRow(slateColor, "Library & audit data", "Playlists, likes, scan history, crash log", snapshot.dbAndAuditBytes)
        }

        SettingsGroupLabel("Safe to clear")
        SettingsGroupCard {
            StorageClearRow(
                title = "Thumbnail cache",
                subtitle = "Keeps all covers, lyrics, and playlists",
                bytes = snapshot.cacheBytes,
                actionLabel = "Clear",
                destructive = false,
                onClick = {
                    clearAction("Freed") {
                        val size = snapshot.cacheBytes
                        TrackArtworkLoader.clearThumbnailCache(context)
                        size
                    }
                },
            )
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            StorageClearRow(
                title = "Network playback cache",
                subtitle = "Removes temporary network audio files",
                bytes = snapshot.networkCacheBytes,
                actionLabel = "Clear",
                destructive = false,
                onClick = {
                    clearAction("Freed") {
                        PlaybackController.getInstance(context).clearNetworkPlaybackCache()
                    }
                },
            )
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            StorageClearRow(
                title = "Update downloads",
                subtitle = "Removes leftover installer APK files",
                bytes = snapshot.updatesBytes,
                actionLabel = "Clear",
                destructive = false,
                onClick = {
                    clearAction("Freed") {
                        val dir = AppInstallerBridge(context).getUpdatesCacheDir()
                        val size = StorageUsageScanner.directoryBytes(dir)
                        runCatching { dir.deleteRecursively() }
                        size
                    }
                },
            )
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            StorageClearRow(
                title = "Fetched covers & lyrics",
                subtitle = "Removes online copies only",
                bytes = snapshot.fetchedBytes,
                actionLabel = "Clear",
                destructive = false,
                onClick = {
                    clearAction("Removed") {
                        MediaOverrideStore.clearAllOnlineMedia(context)
                    }
                },
            )
        }

        SettingsGroupLabel("Protected data")
        SettingsGroupCard {
            StorageClearRow(
                title = "Custom covers & lyrics",
                subtitle = "Asks before removing track files you picked",
                bytes = snapshot.customTrackBytes,
                actionLabel = "Remove",
                destructive = true,
                onClick = { confirmClearCustom = true },
            )
        }

        // Reuse the existing Backup / Restore group so everything stays in one place.
        BackupSettingsGroup(onMessage = onMessage)
    }

    if (confirmClearCustom) {
        AlertDialog(
            onDismissRequest = { confirmClearCustom = false },
            containerColor = colors.surface,
            shape = RoundedCornerShape(22.dp),
            title = {
                Text(
                    text = "Remove custom covers & lyrics?",
                    style = AcoustiQTypography.RowTitle.copy(fontSize = 17.sp),
                    color = colors.textPrimary,
                )
            },
            text = {
                Text(
                    text = "This deletes ${StorageUsageScanner.formatBytes(snapshot.customTrackBytes)} of track covers and lyrics you picked yourself. Playlist/artist crops and original music files are not touched.",
                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 13.5.sp, lineHeight = 20.sp),
                    color = colors.textSecondary,
                )
            },
            dismissButton = {
                TextButton(onClick = { confirmClearCustom = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClearCustom = false
                        clearAction("Removed") {
                            MediaOverrideStore.clearCustomTrackMedia(context)
                        }
                    },
                ) {
                    Text("Remove", color = colors.fakeCoral, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }
}

@Composable
private fun StorageMeterBar(
    snapshot: StorageUsageSnapshot,
    fetchedColor: Color,
    cacheColor: Color,
    networkCacheColor: Color,
    customColor: Color,
    updatesColor: Color,
    dbColor: Color,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    val total = snapshot.totalAppBytes.coerceAtLeast(1L).toFloat()
    val segments = listOf(
        snapshot.fetchedBytes to fetchedColor,
        snapshot.cacheBytes to cacheColor,
        snapshot.networkCacheBytes to networkCacheColor,
        snapshot.customTotalBytes to customColor,
        snapshot.updatesBytes to updatesColor,
        snapshot.dbAndAuditBytes to dbColor,
    ).filter { it.first > 0L }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(CircleShape)
            .background(colors.textPrimary.copy(alpha = if (colors.isDark) 0.10f else 0.08f)),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        for ((bytes, color) in segments) {
            val weight = (bytes.toFloat() / total).coerceAtLeast(0.02f)
            Box(
                modifier = Modifier
                    .weight(weight)
                    .fillMaxHeight()
                    .background(color),
            )
        }
    }
}

@Composable
private fun StorageBreakdownRow(
    dotColor: Color,
    title: String,
    subtitle: String,
    bytes: Long,
) {
    val colors = LocalAcoustiQColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(dotColor),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = AcoustiQTypography.RowTitle.copy(fontSize = 14.5.sp),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = StorageUsageScanner.formatBytes(bytes),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            style = AcoustiQTypography.RowSubtitle.copy(fontFeatureSettings = "tnum"),
            color = if (bytes > 0L) colors.textPrimary else colors.textSecondary.copy(alpha = 0.55f),
            maxLines = 1,
        )
    }
}

@Composable
private fun StorageClearRow(
    title: String,
    subtitle: String,
    bytes: Long,
    actionLabel: String,
    destructive: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val enabled = bytes > 0L
    val btnTextColor = if (destructive) colors.fakeCoral else colors.textPrimary
    val btnBg = if (destructive) {
        colors.fakeCoral.copy(alpha = if (colors.isDark) 0.14f else 0.10f)
    } else {
        colors.textPrimary.copy(alpha = if (colors.isDark) 0.08f else 0.06f)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = AcoustiQTypography.RowTitle.copy(fontSize = 14.5.sp),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .alpha(if (enabled) 1f else 0.45f)
                .clip(CircleShape)
                .background(btnBg)
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            val text = when {
                !enabled -> "Empty"
                destructive -> actionLabel
                else -> "$actionLabel · ${StorageUsageScanner.formatBytes(bytes)}"
            }
            Text(
                text = text,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                style = AcoustiQTypography.RowSubtitle.copy(fontFeatureSettings = "tnum"),
                color = btnTextColor,
                maxLines = 1,
            )
        }
    }
}
