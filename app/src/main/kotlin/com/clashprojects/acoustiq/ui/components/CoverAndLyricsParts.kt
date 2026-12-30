package com.clashprojects.acoustiq.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.online.LyricsSyncKind
import com.clashprojects.acoustiq.online.OnlineLyricsMatch
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun CoverSheetHeading(text: String) {
    val colors = LocalAcoustiQColors.current
    Text(
        text = text,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = colors.textSecondary,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
    )
}

@Composable
internal fun CoverSheetCard(bg: Color, border: Color, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .border(0.5.dp, border, RoundedCornerShape(18.dp)),
    ) {
        content()
    }
}

@Composable
internal fun CoverStatusChip(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(text = text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1)
    }
}

@Composable
internal fun CoverPreviewThumb(bytes: ByteArray?, size: Dp) {
    val colors = LocalAcoustiQColors.current
    val bitmap = remember(bytes) {
        bytes?.let {
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            runCatching { BitmapFactory.decodeByteArray(it, 0, it.size, opts)?.asImageBitmap() }.getOrNull()
        }
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceElevated)
            .border(0.5.dp, colors.hairline, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = colors.textSecondary.copy(alpha = 0.65f),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
internal fun CoverCompareBox(label: String, meta: String, bytes: ByteArray?, modifier: Modifier = Modifier) {
    val colors = LocalAcoustiQColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceElevated)
            .border(0.5.dp, colors.hairline, RoundedCornerShape(12.dp))
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        CoverPreviewThumb(bytes = bytes, size = 68.dp)
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
        Text(
            text = meta,
            style = AcoustiQTypography.RowSubtitle.copy(fontSize = 11.sp, fontFeatureSettings = "tnum"),
            color = colors.textSecondary,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun CoverSheetPillButton(
    text: String,
    primary: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    val bg = if (primary) colors.textPrimary else colors.textPrimary.copy(alpha = if (colors.isDark) 0.08f else 0.06f)
    val fg = if (primary) colors.canvas else colors.textPrimary
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(if (enabled) bg else bg.copy(alpha = 0.45f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) fg else fg.copy(alpha = 0.5f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun LyricsMatchResultRow(
    match: OnlineLyricsMatch,
    isBestMatch: Boolean = false,
    onPreview: () -> Unit,
    onUse: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val title = match.trackName.ifBlank { match.syncKind.label }
    val detailParts = buildList {
        if (match.artistName.isNotBlank()) add(match.artistName)
        if (match.albumName.isNotBlank()) add(match.albumName)
        match.durationSec?.let { add(formatSecondsMmSs(it)) }
    }
    val deltaText = match.deltaSeconds?.let { String.format(Locale.US, "±%.1fs", it) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = AcoustiQTypography.RowTitle.copy(fontSize = 13.5.sp),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (isBestMatch) {
                    Text(
                        text = "Best match",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.genuineEmerald,
                        maxLines = 1,
                    )
                }
                if (detailParts.isNotEmpty() || deltaText != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (detailParts.isNotEmpty()) {
                            Text(
                                text = detailParts.joinToString(" · "),
                                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 11.5.sp, fontFeatureSettings = "tnum"),
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                        if (deltaText != null) {
                            Text(
                                text = deltaText,
                                style = AcoustiQTypography.RowSubtitle.copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = colors.textSecondary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            CoverStatusChip(
                text = match.syncKind.label,
                color = when (match.syncKind) {
                    LyricsSyncKind.WORD -> colors.genuineEmerald
                    LyricsSyncKind.LINE -> colors.accent
                    LyricsSyncKind.PLAIN -> colors.textSecondary
                },
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CoverSheetPillButton(text = "Preview", primary = false, onClick = onPreview, modifier = Modifier.weight(1f))
            CoverSheetPillButton(text = "Use", primary = true, onClick = onUse, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
internal fun LyricsPreviewDialog(
    match: OnlineLyricsMatch,
    onUse: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val previewTitle = match.trackName.ifBlank { match.syncKind.label }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = RoundedCornerShape(22.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = previewTitle,
                    style = AcoustiQTypography.RowTitle.copy(fontSize = 16.sp),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${match.syncKind.label} preview",
                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                    color = colors.textSecondary,
                )
            }
        },
        text = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = match.text,
                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.5.sp, lineHeight = 19.sp),
                    color = colors.textPrimary,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = colors.textSecondary)
            }
        },
        confirmButton = {
            TextButton(onClick = onUse) {
                Text("Use these lyrics", color = colors.accent, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}

@Composable
internal fun CoverGuessLine(label: String, value: String) {
    val colors = LocalAcoustiQColors.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = "$label:", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary)
        Text(text = value, fontSize = 12.5.sp, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun formatSecondsMmSs(seconds: Double): String {
    val total = seconds.roundToInt().coerceAtLeast(0)
    return String.format(Locale.US, "%d:%02d", total / 60, total % 60)
}
