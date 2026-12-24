package com.clashprojects.acoustiq.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.clashprojects.acoustiq.forensics.ExportPreviewState
import com.clashprojects.acoustiq.forensics.IntegrityCheckResult
import com.clashprojects.acoustiq.ui.chrome.frostedPopupSurface
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import java.text.NumberFormat
import java.util.Locale

/**
 * Clean bottom sheet for whole-stream decode and checksum verification results.
 */
@Composable
fun IntegrityResultSheet(
    result: IntegrityCheckResult,
    onDismiss: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val context = LocalContext.current
    val statusColor = if (result.isReadable) colors.genuineEmerald else colors.fakeCoral
    val framesLabel = remember(result.decodedFrames) {
        NumberFormat.getIntegerInstance(Locale.US).format(result.decodedFrames)
    }
    var detailPair by remember { mutableStateOf<Pair<String, String>?>(null) }

    AcoustiQModalSheet(onDismiss = onDismiss, maxWidth = 520.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Audio Integrity",
                    style = AcoustiQTypography.RowTitle.copy(fontSize = 17.sp),
                    color = colors.textPrimary,
                )
                Text(
                    text = if (result.isReadable) "Passed" else "Failed",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = statusColor,
                )
            }

            Text(
                text = result.summary,
                style = AcoustiQTypography.RowSubtitle,
                color = colors.textSecondary,
            )

            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                SheetKeyValueRow(
                    label = "Frames Read",
                    value = "$framesLabel · ${result.decodeErrors} errors",
                )
                HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                SheetKeyValueRow(
                    label = "Audio MD5",
                    value = compactHex(result.storedAudioMd5) ?: "Not stored",
                    mono = result.storedAudioMd5 != null,
                    onClick = result.storedAudioMd5?.let { full -> { detailPair = "Audio MD5" to full } },
                )
                if (result.computedAudioMd5 != null) {
                    HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                    val md5State = when (result.md5Verified) {
                        true -> "Verified"
                        false -> "Mismatch"
                        null -> compactHex(result.computedAudioMd5) ?: "Checked"
                    }
                    SheetKeyValueRow(
                        label = "Decoded MD5",
                        value = md5State,
                        onClick = { detailPair = "Decoded MD5" to result.computedAudioMd5 },
                    )
                }
                HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                SheetKeyValueRow(
                    label = "File SHA-256",
                    value = compactHex(result.fileSha256) ?: "Unavailable",
                    mono = result.fileSha256 != null,
                    onClick = result.fileSha256?.let { full -> { detailPair = "File SHA-256" to full } },
                )
                HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            }

            SheetPrimaryButton(
                label = "Done",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    detailPair?.let { (label, fullValue) ->
        AlertDialog(
            onDismissRequest = { detailPair = null },
            containerColor = colors.surfaceElevated,
            title = {
                Text(
                    text = label,
                    style = AcoustiQTypography.RowTitle.copy(fontSize = 16.sp),
                    color = colors.textPrimary,
                )
            },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surface)
                        .border(0.5.dp, colors.hairline, RoundedCornerShape(10.dp))
                        .padding(12.dp),
                ) {
                    SelectionContainer {
                        Text(
                            text = fullValue,
                            style = AcoustiQTypography.MonoTelemetry.copy(fontSize = 12.sp, lineHeight = 18.sp),
                            color = colors.textPrimary,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText(label, fullValue))
                        Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
                        detailPair = null
                    },
                ) {
                    Text("Copy", color = colors.accent, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { detailPair = null }) {
                    Text("Close", color = colors.textSecondary)
                }
            },
        )
    }
}

/**
 * Bottom sheet previewing embedded artwork before saving directly to Pictures.
 */
@Composable
fun CoverExportPreviewSheet(
    preview: ExportPreviewState.Cover,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val bitmap = remember(preview.bytes) {
        BitmapFactory.decodeByteArray(preview.bytes, 0, preview.bytes.size)?.asImageBitmap()
    }
    val sizeKb = (preview.bytes.size / 1024.0).coerceAtLeast(1.0)
    val metaText = buildString {
        append(preview.trackTitle)
        if (preview.widthPx > 0 && preview.heightPx > 0) {
            append(" · ${preview.widthPx} x ${preview.heightPx}")
        }
        append(" ${preview.ext.uppercase(Locale.US)}")
        append(String.format(Locale.US, " · %.0f KB", sizeKb))
    }

    AcoustiQModalSheet(onDismiss = onDismiss, maxWidth = 520.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Cover Preview",
                    style = AcoustiQTypography.RowTitle.copy(fontSize = 17.sp),
                    color = colors.textPrimary,
                )
                Text(
                    text = metaText,
                    style = AcoustiQTypography.RowSubtitle,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .heightIn(max = 260.dp)
                        .aspectRatio(1f, matchHeightConstraintsFirst = true)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surface)
                        .border(0.5.dp, colors.hairline, RoundedCornerShape(14.dp)),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SheetSecondaryButton(
                    label = "Cancel",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                SheetPrimaryButton(
                    label = "Save Cover",
                    onClick = onSave,
                    modifier = Modifier.weight(2f),
                )
            }
        }
    }
}

/**
 * Bottom sheet previewing embedded or sidecar lyrics before saving directly to Downloads.
 */
@Composable
fun LyricsExportPreviewSheet(
    preview: ExportPreviewState.Lyrics,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val parsedLines = remember(preview.content, preview.isSynced) {
        parsePreviewLyricsLines(preview.content, preview.isSynced)
    }
    val lineCount = parsedLines.size
    val scrollState = rememberScrollState()

    AcoustiQModalSheet(onDismiss = onDismiss, maxWidth = 540.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Lyrics Preview",
                        style = AcoustiQTypography.RowTitle.copy(fontSize = 17.sp),
                        color = colors.textPrimary,
                    )
                    Text(
                        text = preview.trackTitle,
                        style = AcoustiQTypography.RowSubtitle,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = "${if (preview.isSynced) "Synced .lrc" else "Plain .txt"} · $lineCount lines",
                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                    color = colors.textSecondary,
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 140.dp, max = 300.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surface)
                    .border(0.5.dp, colors.hairline, RoundedCornerShape(14.dp))
                    .verticalScroll(scrollState)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                parsedLines.forEach { (time, text) ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        if (time != null) {
                            Text(
                                text = time,
                                style = AcoustiQTypography.MonoTelemetry.copy(fontSize = 11.sp),
                                color = colors.textSecondary.copy(alpha = 0.65f),
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        Text(
                            text = text,
                            style = AcoustiQTypography.RowSubtitle.copy(lineHeight = 19.sp),
                            color = colors.textPrimary,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SheetSecondaryButton(
                    label = "Cancel",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                SheetPrimaryButton(
                    label = "Save Lyrics",
                    onClick = onSave,
                    modifier = Modifier.weight(2f),
                )
            }
        }
    }
}

/**
 * Centered dimmed frosted dialog explaining how AcoustiQ measures each audio check.
 */
@Composable
fun MeasurementGuideOverlay(onDismiss: () -> Unit) {
    val colors = LocalAcoustiQColors.current
    val overlayActive = LocalOverlayActive.current
    val progress = rememberOverlayProgress()
    val scale = lerp(0.94f, 1f, progress)
    val alpha = progress.coerceIn(0f, 1f)
    val scrollState = rememberScrollState()
    BackHandler(enabled = overlayActive, onBack = onDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.52f * alpha))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { if (overlayActive) onDismiss() },
            )
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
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
                text = "How It Is Measured",
                style = AcoustiQTypography.RowTitle.copy(fontSize = 17.sp),
                color = colors.textPrimary,
            )

            Column(
                modifier = Modifier
                    .heightIn(max = 320.dp)
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GuideItem(
                    title = "Sound Range & Cutoffs",
                    body = "Decodes the full song and checks average high-frequency energy with a Blackman-Harris FFT. Lossy transcodes leave a sharp cliff below 20.5 kHz.",
                )
                GuideItem(
                    title = "Bit Depth",
                    body = "When 24-bit integer audio is available, AcoustiQ checks the lowest 8 bits of every sample. Empty lower bits show 16-bit audio saved inside a 24-bit file.",
                )
                GuideItem(
                    title = "Loudness & True Peak",
                    body = "Follows the EBU R128 broadcast standard for LUFS loudness and 4x oversampling to spot peaks clipping above 0 dBTP.",
                )
                GuideItem(
                    title = "Dynamic Range (DR)",
                    body = "Uses the Pleasurize 3-second block meter per channel, comparing the second-loudest peak against the loudest 20% of the song.",
                )
                GuideItem(
                    title = "Audio Integrity",
                    body = "Plays through every encoded frame silently to catch broken frames, checks the FLAC checksum header, and computes the file SHA-256 hash.",
                )
            }

            SheetPrimaryButton(
                label = "Got It",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun GuideItem(title: String, body: String) {
    val colors = LocalAcoustiQColors.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            style = AcoustiQTypography.RowTitle.copy(fontSize = 13.sp),
            color = colors.textPrimary,
        )
        Text(
            text = body,
            style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.5.sp, lineHeight = 17.sp),
            color = colors.textSecondary,
        )
    }
}

@Composable
private fun SheetKeyValueRow(
    label: String,
    value: String,
    mono: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val colors = LocalAcoustiQColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = AcoustiQTypography.RowSubtitle,
            color = colors.textSecondary,
        )
        Text(
            text = value,
            style = if (mono) AcoustiQTypography.MonoTelemetry else AcoustiQTypography.RowSubtitle,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SheetPrimaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.accent)
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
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
private fun SheetSecondaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surface)
            .border(0.5.dp, colors.hairline, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = colors.textPrimary,
        )
    }
}

private fun compactHex(raw: String?): String? {
    val clean = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return if (clean.length > 18) "${clean.take(8)}...${clean.takeLast(8)}" else clean
}

private val LrcLineRegex = Regex("""^\[(\d{2}:\d{2})(?:\.\d{2,3})?\]\s*(.*)$""")

private fun parsePreviewLyricsLines(raw: String, isSynced: Boolean): List<Pair<String?, String>> {
    val nonEmpty = raw.lines().filter { it.isNotBlank() }
    if (!isSynced) return nonEmpty.map { null to it.trim() }
    return nonEmpty.map { line ->
        val match = LrcLineRegex.matchEntire(line.trim())
        if (match != null) {
            val time = match.groupValues[1]
            val text = match.groupValues[2].ifBlank { "..." }
            time to text
        } else {
            null to line.trim()
        }
    }
}
