package com.clashprojects.acoustiq.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatAlignLeft
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.lyrics.LyricsDocument
import com.clashprojects.acoustiq.ui.chrome.LocalGlassMode
import com.clashprojects.acoustiq.ui.chrome.frostedPopupSurface
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.GlassMode
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import androidx.compose.ui.util.lerp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/**
 * Offline frosted Lyrics Options popup matching legacy acoustiq's strictly local feature set:
 * local source badge, text scale, alignment, Default/Flow/Halo render style, sync offset, and copy/export.
 */
@Composable
fun LyricsOptionsDialog(
    document: LyricsDocument,
    fontScale: Float,
    centered: Boolean,
    lyricsStyle: String,
    lyricsOffsetMs: Long,
    onChangeFontScale: (Float) -> Unit,
    onChangeCentered: (Boolean) -> Unit,
    onChangeStyle: (String) -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onResetOffset: () -> Unit,
    onExportLrc: (() -> Unit)? = null,
    onChangeLyrics: (() -> Unit)? = null,
    onUseFileLyrics: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val glassMode = LocalGlassMode.current
    val baseColors = LocalAcoustiQColors.current
    val clipboard = LocalClipboardManager.current
    val isSynced = document is LyricsDocument.Synced

    val darkPopupColors = remember(baseColors) {
        baseColors.copy(
            isDark = true,
            textPrimary = Color.White,
            textSecondary = Color.White.copy(alpha = 0.64f),
            hairline = Color.White.copy(alpha = 0.14f),
        )
    }
    val cardBorder = Color.White.copy(alpha = if (glassMode != GlassMode.OFF) 0.16f else 0.12f)
    val inkPrimary = Color.White
    val inkSecondary = Color.White.copy(alpha = 0.64f)
    val surfaceTile = Color.White.copy(alpha = 0.08f)

    var copiedRecently by remember { mutableStateOf(false) }
    var exportedRecently by remember { mutableStateOf(false) }
    LaunchedEffect(copiedRecently) {
        if (copiedRecently) {
            delay(1600L)
            copiedRecently = false
        }
    }
    LaunchedEffect(exportedRecently) {
        if (exportedRecently) {
            delay(1600L)
            exportedRecently = false
        }
    }

    val overlayActive = LocalOverlayActive.current
    val progress = rememberOverlayProgress()
    val scale = lerp(0.94f, 1f, progress)
    val alpha = progress.coerceIn(0f, 1f)
    BackHandler(enabled = overlayActive, onBack = onDismiss)

    val exportableText = remember(document) {
        when (document) {
            is LyricsDocument.Empty -> ""
            is LyricsDocument.Unsynced -> document.lines.joinToString("\n")
            is LyricsDocument.Synced -> document.lines.joinToString("\n") { line ->
                val totalSec = (line.startMs / 1000L).coerceAtLeast(0L)
                val mm = totalSec / 60L
                val ss = totalSec % 60L
                val cs = (line.startMs % 1000L) / 10L
                "[%02d:%02d.%02d]%s".format(mm, ss, cs, line.text)
            }
        }
    }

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
            .padding(horizontal = 24.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalAcoustiQColors provides darkPopupColors) {
            Column(
                modifier = Modifier
                    .widthIn(max = 350.dp)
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
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "Lyrics Options",
                            style = AcoustiQTypography.RowTitle.copy(fontSize = 18.sp),
                            color = inkPrimary,
                            maxLines = 1,
                        )
                        val syncKind = if (isSynced) "Synced" else "Unsynced"
                        Text(
                            text = "${document.sourceLabel} · $syncKind",
                            style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                            color = inkSecondary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(surfaceTile)
                            .border(0.5.dp, cardBorder, CircleShape)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = inkPrimary,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }

            // Text Size
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Text size",
                        style = AcoustiQTypography.SectionHeader.copy(fontSize = 11.5.sp),
                        color = inkSecondary,
                    )
                    Text(
                        text = "${(fontScale * 100).roundToInt()}%",
                        style = AcoustiQTypography.RowTitle.copy(
                            fontSize = 12.5.sp,
                            fontFeatureSettings = "tnum",
                        ),
                        color = inkPrimary,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "A",
                        style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                        color = inkSecondary,
                    )
                    TactileFontSizeSlider(
                        value = fontScale,
                        onValueChange = onChangeFontScale,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "A",
                        style = AcoustiQTypography.RowTitle.copy(fontSize = 18.sp),
                        color = inkPrimary,
                    )
                }
            }

            // Alignment
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Alignment",
                    style = AcoustiQTypography.SectionHeader.copy(fontSize = 11.5.sp),
                    color = inkSecondary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OptionChipButton(
                        icon = Icons.Rounded.FormatAlignLeft,
                        label = "Auto",
                        selected = !centered,
                        onClick = { onChangeCentered(false) },
                        modifier = Modifier.weight(1f),
                    )
                    OptionChipButton(
                        icon = Icons.Rounded.FormatAlignCenter,
                        label = "Center",
                        selected = centered,
                        onClick = { onChangeCentered(true) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Style (Default | Flow | Halo) — strictly synced lyrics only
            if (isSynced) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Style",
                        style = AcoustiQTypography.SectionHeader.copy(fontSize = 11.5.sp),
                        color = inkSecondary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf("default" to "Default", "flow" to "Flow", "halo" to "Halo").forEach { (key, label) ->
                            val active = lyricsStyle == key
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) Color.White else surfaceTile)
                                    .border(
                                        width = 0.5.dp,
                                        color = if (active) Color.White else cardBorder,
                                        shape = RoundedCornerShape(10.dp),
                                    )
                                    .clickable { onChangeStyle(key) }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    style = AcoustiQTypography.DockLabel,
                                    color = if (active) Color(0xFF101114) else inkPrimary,
                                )
                            }
                        }
                    }
                }
            }

            // Sync Offset (shown for synced lyrics)
            if (isSynced) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(surfaceTile)
                        .border(0.5.dp, cardBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Sync Offset",
                        style = AcoustiQTypography.RowTitle.copy(fontSize = 13.5.sp),
                        color = inkPrimary,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StepIconButton(icon = Icons.Rounded.Remove) { onAdjustOffset(-100L) }
                        Text(
                            text = if (lyricsOffsetMs == 0L) "0 ms" else "${if (lyricsOffsetMs > 0) "+" else ""}$lyricsOffsetMs ms",
                            style = AcoustiQTypography.RowTitle.copy(
                                fontSize = 12.5.sp,
                                fontFeatureSettings = "tnum",
                            ),
                            color = if (lyricsOffsetMs == 0L) inkSecondary else inkPrimary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onResetOffset)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                        StepIconButton(icon = Icons.Rounded.Add) { onAdjustOffset(100L) }
                    }
                }
            }

            // Offline Copy / Export Actions (stay open with inline check confirmation)
            if (exportableText.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OptionChipButton(
                        icon = if (copiedRecently) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        label = if (copiedRecently) "Copied" else "Copy",
                        selected = copiedRecently,
                        onClick = {
                            clipboard.setText(AnnotatedString(exportableText))
                            copiedRecently = true
                        },
                        modifier = Modifier.weight(1f),
                    )
                    if (isSynced && onExportLrc != null) {
                        OptionChipButton(
                            icon = if (exportedRecently) Icons.Rounded.Check else Icons.Rounded.Download,
                            label = if (exportedRecently) "Saved .lrc" else "Export .lrc",
                            selected = exportedRecently,
                            onClick = {
                                onExportLrc()
                                exportedRecently = true
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            if (onChangeLyrics != null || onUseFileLyrics != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (onChangeLyrics != null) {
                        OptionChipButton(
                            icon = Icons.Rounded.Lyrics,
                            label = "Change lyrics",
                            selected = false,
                            onClick = {
                                onDismiss()
                                onChangeLyrics()
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (onUseFileLyrics != null) {
                        OptionChipButton(
                            icon = Icons.Rounded.Close,
                            label = "Use file",
                            selected = false,
                            onClick = {
                                onDismiss()
                                onUseFileLyrics()
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

        }
        }
    }
}

@Composable
private fun TactileFontSizeSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val min = 0.8f
    val max = 1.45f
    var isDragging by remember { mutableStateOf(false) }
    var currentFraction by remember { mutableFloatStateOf(((value - min) / (max - min)).coerceIn(0f, 1f)) }
    if (!isDragging) {
        currentFraction = ((value - min) / (max - min)).coerceIn(0f, 1f)
    }
    val trackHeightDp by animateFloatAsState(
        targetValue = if (isDragging) 9f else 5.5f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
        label = "fontSliderH",
    )

    Box(
        modifier = modifier
            .height(28.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    onValueChange(min + frac * (max - min))
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        val frac = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        currentFraction = frac
                        onValueChange(min + frac * (max - min))
                    },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val frac = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        currentFraction = frac
                        onValueChange(min + frac * (max - min))
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val trackH = trackHeightDp.dp.toPx()
            val top = (size.height - trackH) / 2f
            val corner = CornerRadius(trackH / 2f, trackH / 2f)
            drawRoundRect(
                color = Color.White.copy(alpha = 0.18f),
                topLeft = Offset(0f, top),
                size = Size(size.width, trackH),
                cornerRadius = corner,
            )
            val fillW = (size.width * currentFraction).coerceIn(0f, size.width)
            if (fillW > 0f) {
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.92f),
                    topLeft = Offset(0f, top),
                    size = Size(fillW, trackH),
                    cornerRadius = corner,
                )
            }
            val thumbW = 3.5.dp.toPx()
            val thumbH = 16.dp.toPx()
            val thumbX = fillW.coerceIn(thumbW / 2f, (size.width - thumbW / 2f).coerceAtLeast(thumbW / 2f))
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(thumbX - thumbW / 2f, (size.height - thumbH) / 2f),
                size = Size(thumbW, thumbH),
                cornerRadius = CornerRadius(thumbW / 2f, thumbW / 2f),
            )
        }
    }
}

@Composable
private fun OptionChipButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val chipBg = if (selected) Color.White else Color.White.copy(alpha = 0.08f)
    val chipBorder = if (selected) Color.White else Color.White.copy(alpha = 0.14f)
    val contentTint = if (selected) Color(0xFF101114) else Color.White
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(chipBg)
            .border(
                width = 0.5.dp,
                color = chipBorder,
                shape = RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentTint,
            modifier = Modifier.size(15.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = AcoustiQTypography.DockLabel,
            color = contentTint,
        )
    }
}

@Composable
private fun StepIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White.copy(alpha = 0.10f))
            .border(0.5.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(15.dp),
        )
    }
}
