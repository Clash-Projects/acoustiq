package com.clashprojects.acoustiq.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.clashprojects.acoustiq.forensics.TrackInspectState
import com.clashprojects.acoustiq.forensics.WholeTrackAnalyzer
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.ui.theme.AcoustiQTheme
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.AppearanceState
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import com.clashprojects.acoustiq.ui.theme.ThemeMode
import kotlin.math.roundToInt

/**
 * Rounded track artwork box with a centered MusicNote fallback when no cover is embedded.
 */
@Composable
fun InspectTrackThumbnail(
    track: AudioTrack,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    val context = LocalContext.current
    val imageLoader = remember(context) { TrackArtworkLoader.get(context) }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surfaceElevated),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size((size.value * 0.44f).dp),
        )
        AsyncImage(
            model = track.toArtworkModel(),
            imageLoader = imageLoader,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * Idle track picker card for `Inspect -> Track` with an integrated bottom tip.
 */
@Composable
fun InspectPickerCard(
    onOpenSearchPicker: () -> Unit,
    onOpenFolderPicker: () -> Unit,
    onOpenSystemFiles: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(0.5.dp, colors.hairline, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Inspect a track",
                style = AcoustiQTypography.RowTitle.copy(fontSize = 16.sp),
                color = colors.textPrimary,
            )
            Text(
                text = "Reads the whole audio stream to check frequency range, dynamics, and file integrity.",
                style = AcoustiQTypography.RowSubtitle,
                color = colors.textSecondary,
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.accent)
                .clickable(onClick = onOpenSearchPicker)
                .padding(vertical = 11.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Search Library",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.onAccent,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            InspectActionButton(
                label = "Browse Folders",
                onClick = onOpenFolderPicker,
                modifier = Modifier.weight(1f),
            )
            InspectActionButton(
                label = "System Files",
                onClick = onOpenSystemFiles,
                modifier = Modifier.weight(1f),
            )
        }

        HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)

        Text(
            text = "You can also tap Inspect from any song menu or the Signal Path dialog.",
            style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
            color = colors.textSecondary,
        )
    }
}

/**
 * Clean AcoustiQ scan card with artwork, sweeping spectrogram, thin progress edge, and plain status.
 */
@Composable
fun InspectScanningCard(
    state: TrackInspectState.Scanning,
    onCancel: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val smoothProgress by animateFloatAsState(
        targetValue = state.progress,
        animationSpec = tween(durationMillis = 220),
        label = "inspectProgress",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(0.5.dp, colors.hairline, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InspectTrackThumbnail(track = state.track, size = 42.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = state.track.title,
                    style = AcoustiQTypography.RowTitle,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${state.track.artist} · ${state.track.format.label}",
                    style = AcoustiQTypography.RowSubtitle,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            InspectPillButton(label = "Cancel", onClick = onCancel)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp)),
        ) {
            SpectrogramCanvas(
                grid = state.previewGrid,
                columns = WholeTrackAnalyzer.COLUMNS,
                rows = WholeTrackAnalyzer.ROWS,
                showAxes = false,
                height = 140.dp,
                accentColor = colors.accent,
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(colors.textPrimary.copy(alpha = 0.10f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(smoothProgress.coerceIn(0.02f, 1f))
                        .height(3.dp)
                        .background(colors.accent),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Analyzing audio ·",
                    style = AcoustiQTypography.RowSubtitle.copy(fontWeight = FontWeight.Medium),
                    color = colors.textPrimary,
                )
                Text(
                    text = "${(state.progress * 100f).roundToInt()}%",
                    style = AcoustiQTypography.MonoTelemetry,
                    color = colors.textPrimary,
                )
            }
            Text(
                text = "${formatInspectDuration(state.decodedMs)} of ${formatInspectDuration(state.totalMs)}",
                style = AcoustiQTypography.MonoTelemetry,
                color = colors.textSecondary,
            )
        }
    }
}

/**
 * Error recovery card shown when a selected audio file fails to decode.
 */
@Composable
fun InspectFailedCard(
    track: AudioTrack,
    message: String,
    onRetry: () -> Unit,
    onChangeTrack: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(0.5.dp, colors.hairline, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = track.title,
            style = AcoustiQTypography.RowTitle,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = message,
            style = AcoustiQTypography.RowSubtitle,
            color = colors.fakeCoral,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.accent)
                    .clickable(onClick = onRetry)
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Try Again",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onAccent,
                )
            }
            InspectActionButton(
                label = "Choose Track",
                onClick = onChangeTrack,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
fun InspectPillButton(label: String, onClick: () -> Unit) {
    val colors = LocalAcoustiQColors.current
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(colors.surfaceElevated)
            .border(0.5.dp, colors.hairline, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = colors.textPrimary,
            maxLines = 1,
        )
    }
}

@Composable
fun InspectActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceElevated)
            .border(0.5.dp, colors.hairline, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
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

fun formatInspectDuration(ms: Long): String {
    val totalSec = (ms / 1_000L).coerceAtLeast(0L)
    return "%02d:%02d".format(totalSec / 60L, totalSec % 60L)
}

@Preview(name = "Inspect Picker - Dark", widthDp = 390, showBackground = true)
@Composable
private fun InspectPickerCardDarkPreview() {
    AcoustiQTheme(appearanceState = AppearanceState(themeMode = ThemeMode.DARK)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(LocalAcoustiQColors.current.canvas)
                .padding(16.dp),
        ) {
            InspectPickerCard(
                onOpenSearchPicker = {},
                onOpenFolderPicker = {},
                onOpenSystemFiles = {},
            )
        }
    }
}

@Preview(name = "Inspect Picker - Light", widthDp = 390, showBackground = true)
@Composable
private fun InspectPickerCardLightPreview() {
    AcoustiQTheme(appearanceState = AppearanceState(themeMode = ThemeMode.LIGHT)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(LocalAcoustiQColors.current.canvas)
                .padding(16.dp),
        ) {
            InspectPickerCard(
                onOpenSearchPicker = {},
                onOpenFolderPicker = {},
                onOpenSystemFiles = {},
            )
        }
    }
}
