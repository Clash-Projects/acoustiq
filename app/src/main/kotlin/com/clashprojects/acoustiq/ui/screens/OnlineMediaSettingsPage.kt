package com.clashprojects.acoustiq.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.online.OnlineMediaCoordinator
import com.clashprojects.acoustiq.settings.AppSettingsState
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors

/**
 * Calm, flat settings page for optional online cover and lyrics lookups.
 * Offline by default; never displays source names or priority order.
 */
@Composable
fun OnlineMediaSettingsPage(
    settings: AppSettingsState,
    tracks: List<AudioTrack> = emptyList(),
    showBack: Boolean,
    onBack: () -> Unit,
    onToggleOnlineEnabled: (Boolean) -> Unit,
    onToggleAutoCovers: (Boolean) -> Unit,
    onToggleAutoLyrics: (Boolean) -> Unit,
    onToggleWifiOnly: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalAcoustiQColors.current
    var showEnableNotice by remember { mutableStateOf(false) }
    val batchState by OnlineMediaCoordinator.batchCoverState.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        if (settings.onlineMediaEnabled) {
            SettingsGroupLabel("Library helper")
            SettingsGroupCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (batchState.isRunning) {
                                "Fetching covers · ${batchState.done} of ${batchState.total}"
                            } else {
                                "Fetch missing covers"
                            },
                            style = AcoustiQTypography.RowTitle.copy(fontSize = 14.5.sp, fontFeatureSettings = "tnum"),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = when {
                                batchState.isRunning -> "${batchState.found} found so far"
                                batchState.summary != null -> batchState.summary.orEmpty()
                                else -> "Checks albums with no cover art once"
                            },
                            style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp, fontFeatureSettings = "tnum"),
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.textPrimary.copy(alpha = if (colors.isDark) 0.10f else 0.07f))
                            .clickable {
                                if (batchState.isRunning) {
                                    OnlineMediaCoordinator.stopBatchFetchMissingCovers()
                                } else {
                                    OnlineMediaCoordinator.startBatchFetchMissingCovers(context, tracks, settings)
                                }
                            }
                            .padding(horizontal = 13.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (batchState.isRunning) "Stop" else "Fetch",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (batchState.isRunning) colors.fakeCoral else colors.textPrimary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showBack) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(colors.textPrimary.copy(alpha = if (colors.isDark) 0.10f else 0.06f))
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Text(
                text = "Covers & Lyrics",
                style = AcoustiQTypography.ScreenTitle.copy(fontSize = 23.sp, lineHeight = 28.sp),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.weight(1f))
            OnlineStatusPill(online = settings.onlineMediaEnabled)
        }

        SettingsGroupLabel("Online lookup")
        SettingsGroupCard {
            SettingsToggleRow(
                title = "Online artwork & lyrics",
                subtitle = "Off keeps AcoustiQ 100% offline.",
                checked = settings.onlineMediaEnabled,
                onCheckedChange = { enable ->
                    if (enable) {
                        showEnableNotice = true
                    } else {
                        OnlineMediaCoordinator.stopBatchFetchMissingCovers()
                        onToggleOnlineEnabled(false)
                    }
                },
            )
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            Box(modifier = Modifier.alpha(if (settings.onlineMediaEnabled) 1f else 0.44f)) {
                SettingsToggleRow(
                    title = "Auto-fetch missing covers",
                    subtitle = "Fills albums with no cover art.",
                    checked = settings.autoFetchCovers,
                    onCheckedChange = { if (settings.onlineMediaEnabled) onToggleAutoCovers(it) },
                )
            }
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            Box(modifier = Modifier.alpha(if (settings.onlineMediaEnabled) 1f else 0.44f)) {
                SettingsToggleRow(
                    title = "Auto-fetch missing lyrics",
                    subtitle = "Checks when playing a track without lyrics.",
                    checked = settings.autoFetchLyrics,
                    onCheckedChange = { if (settings.onlineMediaEnabled) onToggleAutoLyrics(it) },
                )
            }
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            Box(modifier = Modifier.alpha(if (settings.onlineMediaEnabled) 1f else 0.44f)) {
                SettingsToggleRow(
                    title = "Wi-Fi only",
                    subtitle = "Skip lookups on mobile data.",
                    checked = settings.onlineWifiOnly,
                    onCheckedChange = { if (settings.onlineMediaEnabled) onToggleWifiOnly(it) },
                )
            }
        }

        if (settings.onlineMediaEnabled) {
            SettingsGroupLabel("Library helper")
            SettingsGroupCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (batchState.isRunning) {
                                "Fetching covers · ${batchState.done} of ${batchState.total}"
                            } else {
                                "Fetch missing covers"
                            },
                            style = AcoustiQTypography.RowTitle.copy(fontSize = 14.5.sp, fontFeatureSettings = "tnum"),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = when {
                                batchState.isRunning -> "${batchState.found} found so far"
                                batchState.summary != null -> batchState.summary.orEmpty()
                                else -> "Checks albums with no cover art once"
                            },
                            style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp, fontFeatureSettings = "tnum"),
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.textPrimary.copy(alpha = if (colors.isDark) 0.10f else 0.07f))
                            .clickable {
                                if (batchState.isRunning) {
                                    OnlineMediaCoordinator.stopBatchFetchMissingCovers()
                                } else {
                                    OnlineMediaCoordinator.startBatchFetchMissingCovers(context, tracks, settings)
                                }
                            }
                            .padding(horizontal = 13.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (batchState.isRunning) "Stop" else "Fetch",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (batchState.isRunning) colors.fakeCoral else colors.textPrimary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = colors.textSecondary.copy(alpha = 0.72f),
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(15.dp),
            )
            Text(
                text = "Fetched covers and lyrics are saved permanently in AcoustiQ storage. Your original audio files are never modified.",
                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.5.sp, lineHeight = 18.sp),
                color = colors.textSecondary,
            )
        }
    }

    if (showEnableNotice) {
        AlertDialog(
            onDismissRequest = { showEnableNotice = false },
            containerColor = colors.surface,
            shape = RoundedCornerShape(22.dp),
            title = {
                Text(
                    text = "Turn on online lookup?",
                    style = AcoustiQTypography.RowTitle.copy(fontSize = 17.sp),
                    color = colors.textPrimary,
                )
            },
            text = {
                Text(
                    text = "Fetching artwork and lyrics uses the internet and temporarily steps outside offline mode.",
                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 13.5.sp, lineHeight = 20.sp),
                    color = colors.textSecondary,
                )
            },
            dismissButton = {
                TextButton(onClick = { showEnableNotice = false }) {
                    Text("Stay offline", color = colors.textSecondary)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showEnableNotice = false
                        onToggleOnlineEnabled(true)
                    },
                ) {
                    Text("Enable", color = colors.accent, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }
}

@Composable
private fun OnlineStatusPill(online: Boolean) {
    val colors = LocalAcoustiQColors.current
    val dotColor = if (online) colors.accent else colors.genuineEmerald
    val labelColor = if (online) colors.accent else colors.textSecondary
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(colors.textPrimary.copy(alpha = if (colors.isDark) 0.08f else 0.05f))
            .border(0.5.dp, colors.hairline, CircleShape)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Text(
            text = if (online) "Online" else "Offline",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = labelColor,
            maxLines = 1,
        )
    }
}
