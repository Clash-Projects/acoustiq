package com.clashprojects.acoustiq.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.activity.compose.BackHandler
import com.clashprojects.acoustiq.R
import com.clashprojects.acoustiq.ui.chrome.frostedPopupSurface
import com.clashprojects.acoustiq.ui.components.LocalOverlayActive
import com.clashprojects.acoustiq.ui.components.rememberOverlayProgress
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import com.clashprojects.acoustiq.updater.ReleaseInfo
import com.clashprojects.acoustiq.updater.ReleaseNoteLine
import com.clashprojects.acoustiq.updater.UpdateChannel
import com.clashprojects.acoustiq.updater.UpdateHelpers
import com.clashprojects.acoustiq.updater.UpdateStatus
import kotlin.math.roundToInt

@Composable
fun UpdatesSettingsPage(
    channel: UpdateChannel,
    currentVersionName: String,
    status: UpdateStatus,
    canInstallPackages: Boolean,
    showBack: Boolean,
    onBack: () -> Unit,
    onSelectChannel: (UpdateChannel) -> Unit,
    onCheckUpdates: () -> Unit,
    onDownload: (ReleaseInfo) -> Unit,
    onCancelDownload: (ReleaseInfo) -> Unit,
    onInstall: (String, ReleaseInfo) -> Unit,
    onSkip: (ReleaseInfo) -> Unit,
    onOpenReleasePage: (String) -> Unit,
    onOpenInstallPermission: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        SettingsHeaderBar(title = "Updates", showBack = showBack, onBack = onBack)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 14.dp)
                .clip(CircleShape)
                .background(colors.surfaceElevated)
                .border(0.5.dp, colors.hairline, CircleShape)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            UpdateChannel.entries.forEach { ch ->
                val active = ch == channel
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(if (active) colors.accent else Color.Transparent)
                        .clickable { onSelectChannel(ch) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = ch.label,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (active) colors.onAccent else colors.textSecondary,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.surface)
                .border(0.5.dp, colors.hairline, RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (status) {
                is UpdateStatus.Available -> {
                    val release = status.release
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "AcoustiQ ${release.version}",
                                style = AcoustiQTypography.RowTitle.copy(fontSize = 16.sp),
                                color = colors.textPrimary,
                            )
                            Text(
                                text = "Current: v$currentVersionName · ${UpdateHelpers.formatBytes(release.apkSizeBytes)}",
                                style = AcoustiQTypography.MonoTelemetry.copy(fontSize = 11.5.sp),
                                color = colors.textSecondary,
                            )
                        }
                        SmallStatusPill("New", colors.genuineEmerald)
                    }

                    val noteLines = UpdateHelpers.parseReleaseNotes(release.body)
                    if (noteLines.isNotEmpty()) {
                        ReleaseNotesBlock(
                            lines = noteLines,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(11.dp))
                                .background(colors.surfaceElevated)
                                .padding(12.dp),
                        )
                    }

                    SettingsPrimaryButton(label = "Download Update", onClick = { onDownload(release) })
                    Text(
                        text = "Skip this version",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.textSecondary,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSkip(release) }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }

                is UpdateStatus.Downloading -> {
                    val pct = (status.fraction * 100f).roundToInt().coerceIn(0, 100)
                    Text(
                        text = "Downloading ${status.release.version}",
                        style = AcoustiQTypography.RowTitle.copy(fontSize = 15.5.sp),
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "SHA-256 check runs automatically after download",
                        style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                        color = colors.textSecondary,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(colors.textSecondary.copy(alpha = 0.18f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(status.fraction.coerceIn(0.02f, 1f))
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(colors.accent),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "$pct%",
                            style = AcoustiQTypography.MonoTelemetry,
                            color = colors.textSecondary,
                        )
                        Text(
                            text = UpdateHelpers.formatBytes(status.totalBytes),
                            style = AcoustiQTypography.MonoTelemetry,
                            color = colors.textSecondary,
                        )
                    }
                    SettingsSecondaryButton(label = "Cancel", onClick = { onCancelDownload(status.release) })
                }

                is UpdateStatus.Ready -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Ready to install",
                            style = AcoustiQTypography.RowTitle.copy(fontSize = 16.sp),
                            color = colors.textPrimary,
                        )
                        SmallStatusPill("Verified", colors.genuineEmerald)
                    }
                    Text(
                        text = "Checksum passed. Android will confirm before updating.",
                        style = AcoustiQTypography.RowSubtitle,
                        color = colors.textSecondary,
                    )
                    SettingsPrimaryButton(
                        label = if (canInstallPackages) "Install Now" else "Allow Installs",
                        onClick = { onInstall(status.filePath, status.release) },
                    )
                }

                is UpdateStatus.Failed -> {
                    Text(
                        text = "Update check failed",
                        style = AcoustiQTypography.RowTitle.copy(fontSize = 15.5.sp),
                        color = colors.textPrimary,
                    )
                    Text(
                        text = status.message,
                        style = AcoustiQTypography.RowSubtitle,
                        color = colors.fakeCoral,
                    )
                    SettingsPrimaryButton(
                        label = "Try Again",
                        onClick = {
                            if (status.release != null) onDownload(status.release) else onCheckUpdates()
                        },
                    )
                    if (status.release != null) {
                        SettingsSecondaryButton(
                            label = "Open GitHub Release",
                            onClick = { onOpenReleasePage(status.release.htmlUrl) },
                        )
                    }
                }

                UpdateStatus.Checking -> {
                    Text(
                        text = "Checking for updates...",
                        style = AcoustiQTypography.RowTitle.copy(fontSize = 15.sp),
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "Reading Clash-Projects/acoustiq (${channel.label})",
                        style = AcoustiQTypography.RowSubtitle,
                        color = colors.textSecondary,
                    )
                }

                UpdateStatus.Idle, UpdateStatus.UpToDate -> {
                    Text(
                        text = "Up to date",
                        style = AcoustiQTypography.RowTitle.copy(fontSize = 15.5.sp),
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "You are on v$currentVersionName (${channel.label} channel).",
                        style = AcoustiQTypography.RowSubtitle,
                        color = colors.textSecondary,
                    )
                    SettingsSecondaryButton(label = "Check for Updates", onClick = onCheckUpdates)
                }
            }
        }

        if (!canInstallPackages) {
            SettingsGroupLabel("PERMISSION")
            SettingsGroupCard {
                SettingsLinkRow(
                    title = "Allow unknown app installs",
                    subtitle = "Needed once so AcoustiQ can update itself",
                    onClick = onOpenInstallPermission,
                )
            }
        }

        Text(
            text = "Checks Clash-Projects/acoustiq on GitHub Releases once on launch. No background polling.",
            style = AcoustiQTypography.RowSubtitle.copy(fontSize = 11.5.sp),
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
        )
    }
}

@Composable
fun AboutSettingsPage(
    versionName: String,
    versionCode: Long,
    showBack: Boolean,
    onBack: () -> Unit,
    onOpenSource: () -> Unit,
    onOpenChangelog: () -> Unit,
    onOpenBugReport: () -> Unit,
    onOpenLicense: () -> Unit,
    onOpenCredits: () -> Unit,
    diagnosticsHeader: String = "",
) {
    val colors = LocalAcoustiQColors.current
    val context = LocalContext.current
    var showDebugLogs by remember { mutableStateOf(false) }
    var logRefreshTick by remember { mutableIntStateOf(0) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        SettingsHeaderBar(title = "About", showBack = showBack, onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                modifier = Modifier
                    .padding(bottom = 6.dp)
                    .size(64.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.Black)
                    .border(0.5.dp, colors.hairline, RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center,
            ) {
                // Uses PNG foreground layer because adaptive-icon XML crashes Compose painterResource on API 26+.
                Image(
                    painter = painterResource(id = R.mipmap.ic_launcher_foreground),
                    contentDescription = "AcoustiQ icon",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.18f
                            scaleY = 1.18f
                        },
                )
            }
            Text(
                text = "AcoustiQ",
                style = AcoustiQTypography.PlayerTitle.copy(fontSize = 19.sp),
                color = colors.textPrimary,
            )
            Text(
                text = "v$versionName ($versionCode)",
                style = AcoustiQTypography.MonoTelemetry,
                color = colors.textSecondary,
            )
        }

        SettingsGroupCard {
            SettingsLinkRow(title = "Changelog", trailingText = "Releases", onClick = onOpenChangelog)
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            SettingsLinkRow(title = "Report a Bug", trailingText = "Issues", onClick = onOpenBugReport)
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            SettingsLinkRow(title = "Credits & Libraries", trailingText = "View", onClick = onOpenCredits)
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            SettingsLinkRow(title = "Source Code", trailingText = "GitHub", onClick = onOpenSource)
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            SettingsLinkRow(title = "License", trailingText = "GPL-3.0", onClick = onOpenLicense)
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            SettingsLinkRow(
                title = "Debug Logs",
                subtitle = "View, copy, share, or clear diagnostics and last crash",
                trailingText = "View",
                onClick = { showDebugLogs = true },
            )
        }
    }

    if (showDebugLogs) {
        val logText = remember(logRefreshTick, diagnosticsHeader) {
            val section = com.clashprojects.acoustiq.DebugLogBuffer.formatSection().trim()
            buildString {
                if (diagnosticsHeader.isNotBlank()) {
                    appendLine(diagnosticsHeader.trim())
                }
                if (section.isNotBlank()) {
                    if (isNotEmpty()) appendLine()
                    append(section)
                } else {
                    appendLine()
                    append("No recent events or crashes recorded yet.")
                }
            }
        }
        AlertDialog(
            onDismissRequest = { showDebugLogs = false },
            containerColor = colors.surfaceElevated,
            title = {
                Text(
                    text = "Debug Logs",
                    style = AcoustiQTypography.RowTitle.copy(fontSize = 16.sp),
                    color = colors.textPrimary,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surface)
                            .border(0.5.dp, colors.hairline, RoundedCornerShape(10.dp))
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp),
                    ) {
                        SelectionContainer {
                            Text(
                                text = logText,
                                style = AcoustiQTypography.MonoTelemetry.copy(fontSize = 10.5.sp, lineHeight = 15.sp),
                                color = colors.textPrimary,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        TextButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("AcoustiQ Debug Logs", logText))
                                Toast.makeText(context, "Copied debug logs", Toast.LENGTH_SHORT).show()
                            },
                        ) {
                            Text("Copy", color = colors.accent, fontWeight = FontWeight.SemiBold)
                        }
                        TextButton(
                            onClick = {
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "AcoustiQ Debug Logs")
                                    putExtra(Intent.EXTRA_TEXT, logText)
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(share, "Share Debug Logs"))
                                }
                            },
                        ) {
                            Text("Share", color = colors.accent, fontWeight = FontWeight.SemiBold)
                        }
                        TextButton(
                            onClick = {
                                com.clashprojects.acoustiq.DebugLogBuffer.clear()
                                logRefreshTick++
                            },
                        ) {
                            Text("Clear", color = colors.textSecondary)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDebugLogs = false }) {
                    Text("Close", color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }
}

@Composable
fun CreditsOverlay(onDismiss: () -> Unit) {
    val colors = LocalAcoustiQColors.current
    val overlayActive = LocalOverlayActive.current
    val progress = rememberOverlayProgress()
    val scale = lerp(0.95f, 1f, progress)
    val alpha = progress.coerceIn(0f, 1f)
    BackHandler(enabled = overlayActive, onBack = onDismiss)

    val items = listOf(
        "Oboe 1.11.2" to "Low-latency native audio engine",
        "Jetpack Compose & Material 3" to "Android UI toolkit",
        "Coil" to "Album cover loading",
        "Room" to "Local library and audit cache",
        "Google Sans Flex" to "App interface typeface",
        "JetBrains Mono" to "Numeric readouts and specs",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f * alpha))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { if (overlayActive) onDismiss() },
            )
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .widthIn(max = 380.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    this.alpha = alpha
                }
                .frostedPopupSurface(shape = RoundedCornerShape(22.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Credits & Libraries",
                style = AcoustiQTypography.RowTitle.copy(fontSize = 16.5.sp),
                color = colors.textPrimary,
            )

            Column {
                items.forEachIndexed { index, (name, role) ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = name,
                            style = AcoustiQTypography.RowTitle.copy(fontSize = 13.5.sp),
                            color = colors.textPrimary,
                        )
                        Text(
                            text = role,
                            style = AcoustiQTypography.RowSubtitle.copy(fontSize = 11.5.sp),
                            color = colors.textSecondary,
                        )
                    }
                    if (index < items.lastIndex) {
                        HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                    }
                }
            }

            Box(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .fillMaxWidth()
                    .height(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.accent)
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Done",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onAccent,
                )
            }
        }
    }
}

/**
 * Automatic release prompt shown once per session when a newer GitHub release is found.
 */
@Composable
fun UpdateAvailableOverlay(
    release: ReleaseInfo,
    currentVersionName: String,
    onDownload: () -> Unit,
    onLater: () -> Unit,
    onSkip: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val overlayActive = LocalOverlayActive.current
    val progress = rememberOverlayProgress()
    val scale = lerp(0.95f, 1f, progress)
    val alpha = progress.coerceIn(0f, 1f)
    BackHandler(enabled = overlayActive, onBack = onLater)

    val noteLines = UpdateHelpers.parseReleaseNotes(release.body)
    val sizeText = UpdateHelpers.formatBytes(release.apkSizeBytes)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f * alpha))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { if (overlayActive) onLater() },
            )
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .widthIn(max = 390.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    this.alpha = alpha
                }
                .frostedPopupSurface(shape = RoundedCornerShape(22.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Update Available",
                        style = AcoustiQTypography.RowTitle.copy(fontSize = 17.sp),
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "v$currentVersionName -> v${release.version} · $sizeText",
                        style = AcoustiQTypography.MonoTelemetry.copy(fontSize = 11.5.sp),
                        color = colors.textSecondary,
                    )
                }
                SmallStatusPill("New", colors.genuineEmerald)
            }

            if (noteLines.isNotEmpty()) {
                ReleaseNotesBlock(
                    lines = noteLines,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceElevated)
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsPrimaryButton(label = "Download Update", onClick = onDownload)
                SettingsSecondaryButton(label = "Later", onClick = onLater)
                Text(
                    text = "Skip this version",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.textSecondary,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onSkip)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun SmallStatusPill(label: String, tint: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(tint.copy(alpha = 0.16f))
            .padding(horizontal = 7.dp, vertical = 3.dp),
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = tint,
        )
    }
}

@Composable
private fun ReleaseNotesBlock(
    lines: List<ReleaseNoteLine>,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        lines.forEach { line ->
            when (line) {
                is ReleaseNoteLine.Heading -> Text(
                    text = line.text,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(top = 4.dp),
                )
                is ReleaseNoteLine.Bullet -> Text(
                    text = buildFormattedMarkdownText("- ${line.text}"),
                    fontSize = 12.sp,
                    color = colors.textSecondary,
                )
                is ReleaseNoteLine.Paragraph -> Text(
                    text = buildFormattedMarkdownText(line.text),
                    fontSize = 12.sp,
                    color = colors.textSecondary,
                )
            }
        }
    }
}

private fun buildFormattedMarkdownText(input: String) = buildAnnotatedString {
    var cursor = 0
    while (cursor < input.length) {
        val startBold = input.indexOf("**", cursor)
        if (startBold == -1) {
            append(input.substring(cursor))
            break
        }
        val endBold = input.indexOf("**", startBold + 2)
        if (endBold == -1) {
            append(input.substring(cursor))
            break
        }
        append(input.substring(cursor, startBold))
        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
            append(input.substring(startBold + 2, endBold))
        }
        cursor = endBold + 2
    }
}

@Composable
private fun SettingsPrimaryButton(label: String, onClick: () -> Unit) {
    val colors = LocalAcoustiQColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.accent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.onAccent,
        )
    }
}

@Composable
private fun SettingsSecondaryButton(label: String, onClick: () -> Unit) {
    val colors = LocalAcoustiQColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceElevated)
            .border(0.5.dp, colors.hairline, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary,
        )
    }
}
