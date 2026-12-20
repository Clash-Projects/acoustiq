package com.clashprojects.acoustiq.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.clashprojects.acoustiq.dsp.DspConfig
import com.clashprojects.acoustiq.dsp.DspCurveMath
import com.clashprojects.acoustiq.dsp.EqBand
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

private const val EQ_MIN_FREQ = 20f
private const val EQ_MAX_FREQ = 20000f
private const val EQ_DB_SPAN = 12f
private val LOG_FREQ_RANGE = log10(EQ_MAX_FREQ / EQ_MIN_FREQ)

/**
 * Borderless, calm 10-band logarithmic frequency-response curve backed by [DspCurveMath].
 * Uses a single quiet zero line and subtle dots when flat so handles only stand out when adjusted.
 */
@Composable
fun EqCurveCanvas(
    config: DspConfig,
    isActive: Boolean,
    onBandGainChange: (index: Int, gainDb: Float) -> Unit,
    onDragStateChange: (activeBandIndex: Int) -> Unit,
    onBlockedInteraction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    val latestConfig by rememberUpdatedState(config)
    val latestActive by rememberUpdatedState(isActive)
    val latestOnChange by rememberUpdatedState(onBandGainChange)
    val latestOnDragState by rememberUpdatedState(onDragStateChange)
    val latestOnBlocked by rememberUpdatedState(onBlockedInteraction)

    var draggingIndex by remember { mutableIntStateOf(-1) }
    val curveSteps = 96
    val sampleFreqs = remember {
        FloatArray(curveSteps + 1) { s ->
            EQ_MIN_FREQ * (EQ_MAX_FREQ / EQ_MIN_FREQ).pow(s.toFloat() / curveSteps)
        }
    }
    val responseDb = remember(config.bands, config.eqEnabled, isActive) {
        if (!isActive || !config.eqEnabled) {
            FloatArray(sampleFreqs.size)
        } else {
            DspCurveMath.computeResponseDb(
                config = config.copy(autoPreamp = false, manualPreampDb = 0f),
                sampleRateHz = 48000.0,
                freqsHz = sampleFreqs,
            )
        }
    }
    val eqShown = isActive && config.eqEnabled
    val curveColor = if (eqShown) colors.accent else colors.textSecondary.copy(alpha = 0.55f)
    val fillColor = if (eqShown) colors.accent.copy(alpha = if (colors.isDark) 0.13f else 0.10f) else Color.Transparent
    val zeroLineColor = colors.hairline
    val mutedDot = colors.textSecondary.copy(alpha = 0.5f)

    val padXFraction = 0.04f
    val padYFraction = 0.10f

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    val padX = w * padXFraction
                    val padY = h * padYFraction
                    val bands = latestConfig.bands.take(DspConfig.MAX_EQ_BANDS)
                    val nearest = findNearestBand(pos, bands, latestActive && latestConfig.eqEnabled, w, h, padX, padY)
                    if (nearest < 0) return@detectTapGestures
                    if (!latestActive) {
                        latestOnBlocked()
                        return@detectTapGestures
                    }
                    latestOnChange(nearest, snapHalfDb(yToDb(pos.y, h, padY)))
                }
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { startPos ->
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        val padX = w * padXFraction
                        val padY = h * padYFraction
                        val bands = latestConfig.bands.take(DspConfig.MAX_EQ_BANDS)
                        val nearest = findNearestBand(
                            startPos,
                            bands,
                            latestActive && latestConfig.eqEnabled,
                            w,
                            h,
                            padX,
                            padY,
                        )
                        if (nearest >= 0) {
                            if (!latestActive) {
                                latestOnBlocked()
                                draggingIndex = -1
                            } else {
                                draggingIndex = nearest
                                latestOnDragState(nearest)
                                latestOnChange(nearest, snapHalfDb(yToDb(startPos.y, h, padY)))
                            }
                        }
                    },
                    onDrag = { change, _ ->
                        if (draggingIndex >= 0) {
                            change.consume()
                            val h = size.height.toFloat()
                            val padY = h * padYFraction
                            latestOnChange(draggingIndex, snapHalfDb(yToDb(change.position.y, h, padY)))
                        }
                    },
                    onDragEnd = {
                        draggingIndex = -1
                        latestOnDragState(-1)
                    },
                    onDragCancel = {
                        draggingIndex = -1
                        latestOnDragState(-1)
                    },
                )
            },
    ) {
        val w = size.width
        val h = size.height
        val padX = w * padXFraction
        val padY = h * padYFraction
        val zeroY = dbToY(0f, h, padY)

        // Single calm zero reference line
        drawLine(
            color = zeroLineColor,
            start = Offset(padX, zeroY),
            end = Offset(w - padX, zeroY),
            strokeWidth = 1f,
        )

        // Smooth response curve + subtle wash
        val strokePath = Path()
        val fillPath = Path()
        for (i in sampleFreqs.indices) {
            val x = freqToX(sampleFreqs[i], w, padX)
            val y = dbToY(responseDb[i].coerceIn(-EQ_DB_SPAN, EQ_DB_SPAN), h, padY)
            if (i == 0) {
                strokePath.moveTo(x, y)
                fillPath.moveTo(x, zeroY)
                fillPath.lineTo(x, y)
            } else {
                strokePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(freqToX(sampleFreqs.last(), w, padX), zeroY)
        fillPath.close()

        drawPath(path = fillPath, color = fillColor)
        drawPath(
            path = strokePath,
            color = curveColor,
            style = Stroke(
                width = (if (eqShown) 2.2.dp else 1.5.dp).toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )

        // Slight halo around each dot keeps points distinct from the line even in Monochrome
        val haloColor = if (colors.isDark) Color(0xFF0E0E12) else Color.White
        val bands = config.bands.take(DspConfig.MAX_EQ_BANDS)
        bands.forEachIndexed { idx, band ->
            val adjusted = eqShown && abs(band.gainDb) >= 0.05f
            val cx = freqToX(band.freqHz, w, padX)
            val cy = dbToY(if (eqShown) band.gainDb.coerceIn(-EQ_DB_SPAN, EQ_DB_SPAN) else 0f, h, padY)
            val radius = when {
                draggingIndex == idx -> 6.2.dp
                adjusted -> 4.3.dp
                else -> 3.2.dp
            }.toPx()
            drawCircle(
                color = haloColor.copy(alpha = 0.92f),
                radius = radius + 1.5.dp.toPx(),
                center = Offset(cx, cy),
            )
            drawCircle(
                color = if (draggingIndex == idx || adjusted) curveColor else mutedDot,
                radius = radius,
                center = Offset(cx, cy),
            )
        }
    }
}

/**
 * Tiny curve preview sparkline shown inside Settings -> Audio & Playback.
 */
@Composable
fun MiniEqSketch(
    config: DspConfig,
    isActive: Boolean,
    accentColor: Color,
    mutedColor: Color,
    modifier: Modifier = Modifier,
) {
    val steps = 20
    val freqs = remember {
        FloatArray(steps + 1) { s -> EQ_MIN_FREQ * (EQ_MAX_FREQ / EQ_MIN_FREQ).pow(s.toFloat() / steps) }
    }
    val values = remember(config.bands, config.eqEnabled, isActive) {
        if (!isActive || !config.eqEnabled) {
            FloatArray(freqs.size)
        } else {
            DspCurveMath.computeResponseDb(
                config = config.copy(autoPreamp = false, manualPreampDb = 0f),
                sampleRateHz = 48000.0,
                freqsHz = freqs,
            )
        }
    }
    val lineColor = if (isActive && config.eqEnabled) accentColor else mutedColor

    Canvas(modifier = modifier.width(56.dp).height(20.dp)) {
        val path = Path()
        val midY = size.height * 0.5f
        val scaleY = size.height * 0.36f / EQ_DB_SPAN
        for (i in freqs.indices) {
            val x = (i.toFloat() / steps) * size.width
            val y = midY - values[i].coerceIn(-EQ_DB_SPAN, EQ_DB_SPAN) * scaleY
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = lineColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

private fun freqToX(freqHz: Float, width: Float, padX: Float): Float {
    val clamped = freqHz.coerceIn(EQ_MIN_FREQ, EQ_MAX_FREQ)
    val frac = log10(clamped / EQ_MIN_FREQ) / LOG_FREQ_RANGE
    return padX + frac * (width - padX * 2f)
}

private fun dbToY(db: Float, height: Float, padY: Float): Float {
    val frac = (EQ_DB_SPAN - db.coerceIn(-EQ_DB_SPAN, EQ_DB_SPAN)) / (EQ_DB_SPAN * 2f)
    return padY + frac * (height - padY * 2f)
}

private fun yToDb(y: Float, height: Float, padY: Float): Float {
    val frac = ((y - padY) / (height - padY * 2f).coerceAtLeast(1f)).coerceIn(0f, 1f)
    return EQ_DB_SPAN - frac * (EQ_DB_SPAN * 2f)
}

private fun snapHalfDb(db: Float): Float = ((db * 2f).roundToInt() / 2f).coerceIn(-EQ_DB_SPAN, EQ_DB_SPAN)

private fun findNearestBand(
    point: Offset,
    bands: List<EqBand>,
    showActiveGains: Boolean,
    width: Float,
    height: Float,
    padX: Float,
    padY: Float,
): Int {
    var bestIdx = -1
    var bestDist = 72f
    bands.forEachIndexed { idx, band ->
        val bx = freqToX(band.freqHz, width, padX)
        val by = dbToY(if (showActiveGains) band.gainDb else 0f, height, padY)
        val d = hypot(point.x - bx, point.y - by)
        if (d < bestDist) {
            bestDist = d
            bestIdx = idx
        }
    }
    return bestIdx
}
