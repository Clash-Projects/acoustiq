package com.clashprojects.acoustiq.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.forensics.SpectrogramData
import com.clashprojects.acoustiq.forensics.SpectrogramScale
import com.clashprojects.acoustiq.forensics.WholeTrackAnalyzer
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

private val PlotBackground = Color(0xFF0A0A0D)
private val AxisLabelStyle = TextStyle(color = Color.White.copy(alpha = 0.65f), fontSize = 10.sp)
private val AxisLeftDp = 34.dp
private val AxisBottomDp = 18.dp
private const val LOG_LOW_HZ = 20f

data class SpectrogramProbeReading(
    val timeMs: Long,
    val freqHz: Float,
    val db: Float,
)

private val InfernoLut: IntArray by lazy {
    val stops = arrayOf(
        intArrayOf(10, 10, 16),
        intArrayOf(45, 14, 92),
        intArrayOf(135, 32, 108),
        intArrayOf(216, 75, 56),
        intArrayOf(248, 158, 32),
        intArrayOf(252, 244, 168),
    )
    IntArray(256) { idx ->
        val t = (idx / 255f) * (stops.size - 1)
        val i = t.toInt().coerceAtMost(stops.size - 2)
        val f = t - i
        val r = (stops[i][0] + (stops[i + 1][0] - stops[i][0]) * f).roundToInt().coerceIn(0, 255)
        val g = (stops[i][1] + (stops[i + 1][1] - stops[i][1]) * f).roundToInt().coerceIn(0, 255)
        val b = (stops[i][2] + (stops[i + 1][2] - stops[i][2]) * f).roundToInt().coerceIn(0, 255)
        (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
}

private suspend fun buildSpectrogramBitmap(
    grid: ByteArray,
    columns: Int,
    rows: Int,
): ImageBitmap = withContext(Dispatchers.Default) {
    val pixels = IntArray(columns * rows)
    for (r in 0 until rows) {
        val imgRow = rows - 1 - r // row 0 is lowest frequency at bottom
        val dstOffset = imgRow * columns
        for (c in 0 until columns) {
            val idx = c * rows + r
            val byteVal = if (idx < grid.size) grid[idx].toInt() and 0xFF else 0
            pixels[dstOffset + c] = InfernoLut[byteVal]
        }
    }
    Bitmap.createBitmap(pixels, columns, rows, Bitmap.Config.ARGB_8888).asImageBitmap()
}

/**
 * Custom Canvas spectrogram plot with Inferno colormap, optional axis/cutoff overlays,
 * and touch-and-drag frequency/dB probing.
 */
@Composable
fun SpectrogramCanvas(
    grid: ByteArray?,
    columns: Int = WholeTrackAnalyzer.COLUMNS,
    rows: Int = WholeTrackAnalyzer.ROWS,
    nyquistHz: Float = 24_000f,
    durationMs: Long = 0L,
    scale: SpectrogramScale = SpectrogramScale.LOG,
    cutoffHz: Float? = null,
    accentColor: Color = Color(0xFF00D2FF),
    showAxes: Boolean = true,
    height: Dp = 196.dp,
    onProbeChanged: ((SpectrogramProbeReading?) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var bitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(grid, columns, rows) {
        if (grid != null && grid.isNotEmpty()) {
            bitmap = buildSpectrogramBitmap(grid, columns, rows)
        } else {
            bitmap = null
        }
    }

    var probePoint by remember(grid) { mutableStateOf<Offset?>(null) }
    var plotRect by remember { mutableStateOf(Rect.Zero) }
    val plotClipPath = remember { Path() }
    val measurer = rememberTextMeasurer()

    val freqTicks = remember(scale, nyquistHz) {
        if (scale == SpectrogramScale.LOG) {
            listOf(100f, 1_000f, 10_000f, nyquistHz).filter { it <= nyquistHz * 1.01f }
        } else {
            val step = nyquistHz / 3f
            listOf(0f, step, step * 2f, nyquistHz)
        }
    }
    val freqLabels = remember(freqTicks) {
        freqTicks.map { hz -> hz to measurer.measure(shortHzLabel(hz), AxisLabelStyle) }
    }
    val timeLabels = remember(durationMs) {
        if (durationMs <= 0L) emptyList()
        else (0..4).map { idx -> measurer.measure(formatClock(durationMs * idx / 4L), AxisLabelStyle) }
    }

    fun emitProbe(offset: Offset) {
        if (!showAxes || grid == null || plotRect.width <= 0f || plotRect.height <= 0f) return
        val xNorm = ((offset.x - plotRect.left) / plotRect.width).coerceIn(0f, 0.9999f)
        val yNorm = ((plotRect.bottom - offset.y) / plotRect.height).coerceIn(0f, 0.9999f)
        probePoint = Offset(
            x = offset.x.coerceIn(plotRect.left, plotRect.right),
            y = offset.y.coerceIn(plotRect.top, plotRect.bottom),
        )
        val col = (xNorm * columns).toInt().coerceIn(0, columns - 1)
        val row = (yNorm * rows).toInt().coerceIn(0, rows - 1)
        val idx = col * rows + row
        val db = if (idx < grid.size) SpectrogramData.byteToDb(grid[idx]) else SpectrogramData.MIN_DB
        val freq = if (scale == SpectrogramScale.LOG) {
            LOG_LOW_HZ * (nyquistHz / LOG_LOW_HZ).pow(yNorm)
        } else {
            yNorm * nyquistHz
        }
        onProbeChanged?.invoke(
            SpectrogramProbeReading(
                timeMs = (xNorm * durationMs).roundToInt().toLong(),
                freqHz = freq,
                db = db,
            )
        )
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(12.dp))
            .background(PlotBackground)
            .then(
                if (showAxes && onProbeChanged != null) {
                    Modifier
                        .pointerInput(grid, scale, nyquistHz, durationMs) {
                            detectTapGestures { offset -> emitProbe(offset) }
                        }
                        .pointerInput(grid, scale, nyquistHz, durationMs) {
                            detectDragGestures(
                                onDragStart = { offset -> emitProbe(offset) },
                                onDrag = { change, _ ->
                                    change.consume()
                                    emitProbe(change.position)
                                },
                            )
                        }
                } else {
                    Modifier
                }
            ),
    ) {
        val leftPad = if (showAxes) AxisLeftDp.toPx() else 0f
        val topPad = if (showAxes) 2.dp.toPx() else 0f
        val rightPad = if (showAxes) 2.dp.toPx() else 0f
        val bottomPad = if (showAxes) AxisBottomDp.toPx() else 0f

        val area = Rect(
            left = leftPad,
            top = topPad,
            right = (size.width - rightPad).coerceAtLeast(leftPad + 1f),
            bottom = (size.height - bottomPad).coerceAtLeast(topPad + 1f),
        )
        plotRect = area

        plotClipPath.reset()
        val innerCorner = if (showAxes) 8.dp.toPx() else 12.dp.toPx()
        plotClipPath.addRoundRect(RoundRect(area, CornerRadius(innerCorner)))

        clipPath(plotClipPath) {
            bitmap?.let { bmp ->
                drawImage(
                    image = bmp,
                    dstOffset = IntOffset(area.left.roundToInt(), area.top.roundToInt()),
                    dstSize = IntSize(area.width.roundToInt().coerceAtLeast(1), area.height.roundToInt().coerceAtLeast(1)),
                    filterQuality = FilterQuality.Low,
                )
            }

            if (showAxes) {
                // Cutoff marker line
                if (cutoffHz != null && cutoffHz > 0f && cutoffHz <= nyquistHz) {
                    val yNorm = freqToNorm(cutoffHz, scale, nyquistHz)
                    val yPx = area.bottom - yNorm * area.height
                    drawLine(
                        color = Color.White.copy(alpha = 0.8f),
                        start = Offset(area.left, yPx),
                        end = Offset(area.right, yPx),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
                    )
                }

                // Active touch probe crosshair
                probePoint?.let { p ->
                    drawLine(
                        color = accentColor.copy(alpha = 0.9f),
                        start = Offset(p.x, area.top),
                        end = Offset(p.x, area.bottom),
                        strokeWidth = 1.dp.toPx(),
                    )
                    drawLine(
                        color = accentColor.copy(alpha = 0.9f),
                        start = Offset(area.left, p.y),
                        end = Offset(area.right, p.y),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
            }
        }

        if (!showAxes) return@Canvas

        // Frequency axis labels
        for ((hz, textResult) in freqLabels) {
            val yNorm = freqToNorm(hz, scale, nyquistHz)
            val rawY = area.bottom - yNorm * area.height - textResult.size.height / 2f
            val clampedY = rawY.coerceIn(area.top, (area.bottom - textResult.size.height).coerceAtLeast(area.top))
            drawText(
                textLayoutResult = textResult,
                topLeft = Offset(4.dp.toPx(), clampedY),
            )
        }

        // Time axis labels
        if (timeLabels.isNotEmpty()) {
            val lastIdx = timeLabels.lastIndex
            timeLabels.forEachIndexed { idx, textResult ->
                val frac = idx.toFloat() / lastIdx.toFloat()
                val rawX = area.left + frac * area.width - (textResult.size.width * frac)
                val clampedX = rawX.coerceIn(area.left, (area.right - textResult.size.width).coerceAtLeast(area.left))
                drawText(
                    textLayoutResult = textResult,
                    topLeft = Offset(clampedX, area.bottom + 2.dp.toPx()),
                )
            }
        }
    }
}

private fun freqToNorm(hz: Float, scale: SpectrogramScale, nyquistHz: Float): Float {
    if (nyquistHz <= LOG_LOW_HZ) return 0f
    return if (scale == SpectrogramScale.LOG) {
        (ln(hz.coerceIn(LOG_LOW_HZ, nyquistHz) / LOG_LOW_HZ) / ln(nyquistHz / LOG_LOW_HZ)).coerceIn(0f, 1f)
    } else {
        (hz / nyquistHz).coerceIn(0f, 1f)
    }
}

private fun shortHzLabel(hz: Float): String = when {
    hz >= 1_000f -> {
        val k = hz / 1_000f
        if (k >= 10f || k % 1f < 0.05f) "${k.roundToInt()}k" else String.format("%.1fk", k)
    }
    else -> "${hz.roundToInt()}"
}

private fun formatClock(ms: Long): String {
    val totalSec = (ms / 1_000L).coerceAtLeast(0L)
    return "%d:%02d".format(totalSec / 60L, totalSec % 60L)
}

/**
 * Shared underline tab switcher used in spectrogram footers (`Log / Linear` and `Mix L R`).
 */
@Composable
fun <T> SpectrogramFooterTabs(
    options: List<Pair<String, T>>,
    selected: T,
    separator: String?,
    onSelect: (T) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { index, (label, value) ->
            if (index > 0 && separator != null) {
                Text(
                    text = separator,
                    fontSize = 12.sp,
                    color = colors.textSecondary.copy(alpha = 0.45f),
                )
            }
            val active = value == selected
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable { onSelect(value) }
                    .padding(horizontal = 2.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = label,
                    fontSize = 12.5.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    color = if (active) colors.textPrimary else colors.textSecondary.copy(alpha = 0.65f),
                )
                Box(
                    modifier = Modifier
                        .width(18.dp)
                        .height(1.5.dp)
                        .background(if (active) colors.accent else Color.Transparent, CircleShape),
                )
            }
        }
    }
}

fun formatHzReadable(hz: Float): String = if (hz >= 1_000f) {
    val tenths = (hz / 100f).roundToInt()
    "${tenths / 10}.${tenths % 10} kHz"
} else {
    "${hz.roundToInt()} Hz"
}
