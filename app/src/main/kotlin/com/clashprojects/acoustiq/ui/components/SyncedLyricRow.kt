package com.clashprojects.acoustiq.ui.components

import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.lyrics.LyricLine
import com.clashprojects.acoustiq.lyrics.LyricSpeakerRole
import com.clashprojects.acoustiq.lyrics.LyricWord
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import kotlin.math.abs
import kotlin.math.pow

/** Wraps background vocals in subtle parentheses unless already parenthesized. */
internal fun formatBackgroundVocalText(rawText: String): String {
    val trimmed = rawText.trim()
    if (trimmed.isEmpty()) return trimmed
    val alreadyWrapped = (trimmed.startsWith('(') && trimmed.endsWith(')')) ||
        (trimmed.startsWith('（') && trimmed.endsWith('）'))
    return if (alreadyWrapped) trimmed else "($trimmed)"
}

/** Returns exact character ranges of inline balanced `(...)` / `（...）` backing vocal spans. */
internal fun findInlineParenthesizedRanges(text: String): List<IntRange> {
    val ranges = mutableListOf<IntRange>()
    var start = -1
    var depth = 0
    for (i in text.indices) {
        when (text[i]) {
            '(', '（' -> {
                if (depth == 0) start = i
                depth++
            }
            ')', '）' -> {
                if (depth > 0) {
                    depth--
                    if (depth == 0 && start >= 0 && i - start >= 2) {
                        ranges += start..i
                        start = -1
                    }
                }
            }
        }
    }
    return ranges
}

private fun buildStyledLyricAnnotatedText(
    displayText: String,
    isBackgroundLine: Boolean,
    baseFontSizeSp: Float,
    inlineBgColor: Color? = null,
): AnnotatedString {
    if (isBackgroundLine) return AnnotatedString(displayText)
    val ranges = findInlineParenthesizedRanges(displayText)
    if (ranges.isEmpty()) return AnnotatedString(displayText)
    val inlineStyle = SpanStyle(
        fontSize = (baseFontSizeSp * 0.72f).sp,
        fontWeight = FontWeight.Medium,
        color = inlineBgColor ?: Color.Unspecified,
    )
    return buildAnnotatedString {
        append(displayText)
        for (range in ranges) {
            addStyle(inlineStyle, range.first, range.last + 1)
        }
    }
}

@Composable
internal fun SyncedLyricLineRow(
    line: LyricLine,
    isActive: Boolean,
    isPast: Boolean,
    isBrowsing: Boolean,
    distanceFromActive: Int,
    currentPosMs: () -> Long,
    fontScale: Float,
    centered: Boolean,
    lyricsStyle: String,
    compactTop: Boolean = false,
    onClick: () -> Unit,
) {
    val isBackground = line.speaker == LyricSpeakerRole.BACKGROUND
    val displayText = remember(line.text, isBackground) {
        if (isBackground) formatBackgroundVocalText(line.text) else line.text
    }

    val baseAlpha by animateFloatAsState(
        targetValue = when {
            isActive -> if (isBackground) 0.84f else 1f
            isBrowsing -> if (isBackground) 0.64f else 0.82f
            isPast -> when (lyricsStyle) {
                "halo" -> 0.28f
                "flow" -> 0.36f
                else -> 0.42f
            } * (if (isBackground) 0.78f else 1f)
            else -> when (lyricsStyle) {
                "halo" -> (0.50f - (distanceFromActive.coerceAtMost(3) * 0.07f))
                "flow" -> (0.60f - (distanceFromActive.coerceAtMost(3) * 0.08f))
                else -> 0.64f
            } * (if (isBackground) 0.78f else 1f)
        },
        animationSpec = tween(durationMillis = if (isBrowsing) 200 else 440, easing = LYRIC_SCROLL_EASING),
        label = "lyricLineAlpha",
    )

    // Keep text layout metrics constant across active/inactive states so large font scales
    // never re-wrap lines or cause vertical reflow jumps; scale visually on GPU instead.
    val targetScale = when {
        isActive -> 1.0f
        isBrowsing -> 0.96f
        lyricsStyle == "halo" -> 0.90f
        lyricsStyle == "flow" -> 0.91f
        else -> 0.93f
    }
    val lineScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 360f),
        label = "lyricLineScale",
    )

    val haloBlurDp by animateDpAsState(
        targetValue = when {
            isActive || isBrowsing -> 0.dp
            lyricsStyle == "halo" -> (1.1f + distanceFromActive.coerceAtMost(3) * 0.9f).dp
            lyricsStyle == "flow" && isPast -> 0.9.dp
            else -> 0.dp
        },
        animationSpec = tween(durationMillis = if (isBrowsing) 180 else 520, easing = LYRIC_SCROLL_EASING),
        label = "lyricHaloBlur",
    )

    val align = when {
        centered -> TextAlign.Center
        line.speaker == LyricSpeakerRole.SECONDARY -> TextAlign.End
        else -> TextAlign.Start
    }

    // BlurredEdgeTreatment.Unbounded guarantees Devanagari ascenders/matras never clip into boxes.
    val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && haloBlurDp > 0.1.dp) {
        Modifier.blur(haloBlurDp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
    } else {
        Modifier
    }

    // Constant typography metrics across active/inactive prevent line-break jumps at 145% scale;
    // shadow stays null so Devanagari shirorekha never shows a leading radial glow band at sweep edge.
    val primaryTextStyle = if (isBackground) {
        TextStyle(
            fontFamily = AcoustiQTypography.MediumFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = (16f * fontScale).sp,
            lineHeight = (22.5f * fontScale).sp,
            shadow = null,
            textMotion = TextMotion.Animated,
            platformStyle = PlatformTextStyle(includeFontPadding = true),
        )
    } else {
        TextStyle(
            fontFamily = AcoustiQTypography.DisplayFont,
            fontWeight = FontWeight.Bold,
            fontSize = (22.5f * fontScale).sp,
            lineHeight = (31.5f * fontScale).sp,
            shadow = null,
            textMotion = TextMotion.Animated,
            platformStyle = PlatformTextStyle(includeFontPadding = true),
        )
    }

    val primaryFontSizeSp = if (isBackground) 16f * fontScale else 22.5f * fontScale
    val activeStyledText = remember(displayText, isBackground, primaryFontSizeSp) {
        buildStyledLyricAnnotatedText(
            displayText = displayText,
            isBackgroundLine = isBackground,
            baseFontSizeSp = primaryFontSizeSp,
            inlineBgColor = Color.White.copy(alpha = 0.76f),
        )
    }
    val inactiveStyledText = remember(displayText, isBackground, primaryFontSizeSp) {
        buildStyledLyricAnnotatedText(
            displayText = displayText,
            isBackgroundLine = isBackground,
            baseFontSizeSp = primaryFontSizeSp,
            inlineBgColor = Color.White.copy(alpha = 0.76f),
        )
    }
    val dimStyledText = remember(displayText, isBackground, primaryFontSizeSp) {
        buildStyledLyricAnnotatedText(
            displayText = displayText,
            isBackgroundLine = isBackground,
            baseFontSizeSp = primaryFontSizeSp,
        )
    }

    val topGap = if (compactTop) 2.dp else 16.dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = topGap)
            .then(blurModifier)
            .graphicsLayer {
                scaleX = lineScale
                scaleY = lineScale
                transformOrigin = when (align) {
                    TextAlign.Center -> TransformOrigin(0.5f, 0.5f)
                    TextAlign.End -> TransformOrigin(1f, 0.5f)
                    else -> TransformOrigin(0f, 0.5f)
                }
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = if (isBackground) 1.dp else 4.dp),
    ) {
        if (isActive) {
            KaraokeSweepText(
                displayText = displayText,
                litText = activeStyledText,
                dimText = dimStyledText,
                line = line,
                currentPosMs = currentPosMs,
                textStyle = primaryTextStyle,
                textAlign = align,
                litColor = Color.White.copy(alpha = if (isBackground) 0.84f else 1f),
                dimAlpha = if (isBackground) 0.28f else 0.38f,
            )
        } else {
            // Render opaque white into an offscreen alpha layer so Devanagari matras/conjuncts never show joint seams.
            Text(
                text = inactiveStyledText,
                style = primaryTextStyle,
                color = Color.White,
                textAlign = align,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = baseAlpha
                        compositingStrategy = CompositingStrategy.Offscreen
                    },
            )
        }

        if (!line.translation.isNullOrBlank()) {
            val transAlpha = if (isActive) 0.86f else if (isBrowsing) 0.66f else 0.46f
            Text(
                text = line.translation,
                style = TextStyle(
                    fontFamily = AcoustiQTypography.MediumFont,
                    fontWeight = FontWeight.Medium,
                    fontSize = (13.5f * fontScale).sp,
                    lineHeight = (19.5f * fontScale).sp,
                    platformStyle = PlatformTextStyle(includeFontPadding = true),
                ),
                color = Color.White,
                textAlign = align,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .graphicsLayer {
                        alpha = transAlpha
                        compositingStrategy = CompositingStrategy.Offscreen
                    },
            )
        }
    }
}

/**
 * Dual-pass 60fps L-to-R feathered sweep across BOTH word-synced and line-synced `.lrc` lines.
 * Reads [currentPosMs] strictly inside [drawWithContent] using a reusable native [LinearGradient]
 * matrix so zero GC churn and zero composable recomposition occur during playback.
 */
@Composable
internal fun KaraokeSweepText(
    displayText: String,
    litText: AnnotatedString = AnnotatedString(displayText),
    dimText: AnnotatedString = AnnotatedString(displayText),
    line: LyricLine,
    currentPosMs: () -> Long,
    textStyle: TextStyle,
    textAlign: TextAlign,
    litColor: Color,
    dimAlpha: Float,
) {
    var layoutResult by remember(displayText) { mutableStateOf<TextLayoutResult?>(null) }
    val density = LocalDensity.current
    val baseFeatherPx = remember(density) { with(density) { 26.dp.toPx() } }
    val minWordFeatherPx = remember(density) { with(density) { 14.dp.toPx() } }
    val maxLineFeatherPx = remember(density) { with(density) { 34.dp.toPx() } }

    val wordCharSpans = remember(displayText, line.words) {
        buildList {
            var cursor = 0
            for (word in line.words) {
                val trimmed = word.text.trim()
                if (trimmed.isEmpty()) continue
                val found = displayText.indexOf(trimmed, startIndex = cursor)
                if (found >= 0) {
                    val end = (found + trimmed.length).coerceAtMost(displayText.length)
                    add(Triple(word, found, end))
                    cursor = end
                }
            }
        }
    }

    val maskGradients = remember { KaraokeMaskGradients() }
    // Cover full layer width with CLAMP shader (no clearPaint split) to avoid 1px AA subpixel seams.
    val maskPaint = remember {
        Paint().apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
    }
    val gradientBounds = remember { FloatArray(2) { Float.NaN } }
    val gradientRtlState = remember { BooleanArray(2) }

    Box(modifier = Modifier.fillMaxWidth()) {
        // Dim base pass drawn opaque into an offscreen alpha layer to prevent Devanagari joint overdraw seams.
        Text(
            text = dimText,
            style = textStyle.copy(shadow = null),
            color = Color.White,
            textAlign = textAlign,
            onTextLayout = { layoutResult = it },
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = dimAlpha
                    compositingStrategy = CompositingStrategy.Offscreen
                },
        )

        // Bright lit overlay clipped smoothly at 60fps inside drawWithContent
        Text(
            text = litText,
            style = textStyle,
            color = litColor,
            textAlign = textAlign,
            modifier = Modifier
                .fillMaxWidth()
                .drawWithContent {
                    val layout = layoutResult ?: return@drawWithContent
                    val textLen = layout.layoutInput.text.length
                    if (textLen == 0 || layout.lineCount == 0) return@drawWithContent

                    val pos = currentPosMs()
                    val sweepTarget = computeSweepTarget(
                        layout = layout,
                        fullText = displayText,
                        line = line,
                        wordCharSpans = wordCharSpans,
                        posMs = pos,
                        baseFeatherPx = baseFeatherPx,
                        minWordFeatherPx = minWordFeatherPx,
                        maxLineFeatherPx = maxLineFeatherPx,
                    ) ?: return@drawWithContent

                    if (sweepTarget.fullyLit) {
                        drawContent()
                        return@drawWithContent
                    }

                    val lineIdx = sweepTarget.visualLine.coerceIn(0, layout.lineCount - 1)
                    val isRtl = layout.getParagraphDirection(lineIdx) == ResolvedTextDirection.Rtl
                    val sweepX = sweepTarget.sweepX
                    val feather = sweepTarget.featherPx
                    val canvas = drawContext.canvas.nativeCanvas

                    if (layout.lineCount <= 1) {
                        val top = -size.height
                        val bottom = size.height * 2f
                        val checkpoint = canvas.saveLayer(0f, top, size.width, bottom, null)
                        drawContent()
                        val gradStart = sweepX - feather
                        val gradEnd = sweepX + feather
                        if (gradientBounds[0] != gradStart || gradientBounds[1] != gradEnd ||
                            !gradientRtlState[0] || gradientRtlState[1] != isRtl
                        ) {
                            gradientBounds[0] = gradStart
                            gradientBounds[1] = gradEnd
                            gradientRtlState[0] = true
                            gradientRtlState[1] = isRtl
                            maskPaint.shader = maskGradients.place(rtl = isRtl, gradStart, gradEnd)
                        }
                        canvas.drawRect(0f, top, size.width, bottom, maskPaint)
                        canvas.restoreToCount(checkpoint)
                    } else {
                        val splitTop = if (lineIdx > 0) {
                            (layout.getLineBottom(lineIdx - 1) + layout.getLineTop(lineIdx)) * 0.5f
                        } else {
                            -size.height
                        }
                        val splitBottom = if (lineIdx + 1 < layout.lineCount) {
                            (layout.getLineBottom(lineIdx) + layout.getLineTop(lineIdx + 1)) * 0.5f
                        } else {
                            size.height * 2f
                        }

                        if (lineIdx > 0) {
                            val saved = canvas.save()
                            canvas.clipRect(-size.width, -size.height, size.width * 2f, splitTop)
                            drawContent()
                            canvas.restoreToCount(saved)
                        }

                        val checkpoint = canvas.saveLayer(0f, splitTop, size.width, splitBottom, null)
                        drawContent()
                        val gradStart = sweepX - feather
                        val gradEnd = sweepX + feather
                        if (gradientBounds[0] != gradStart || gradientBounds[1] != gradEnd ||
                            !gradientRtlState[0] || gradientRtlState[1] != isRtl
                        ) {
                            gradientBounds[0] = gradStart
                            gradientBounds[1] = gradEnd
                            gradientRtlState[0] = true
                            gradientRtlState[1] = isRtl
                            maskPaint.shader = maskGradients.place(rtl = isRtl, gradStart, gradEnd)
                        }
                        canvas.drawRect(0f, splitTop, size.width, splitBottom, maskPaint)
                        canvas.restoreToCount(checkpoint)
                    }
                },
        )
    }
}

private data class SweepTarget(
    val fullyLit: Boolean,
    val visualLine: Int,
    val sweepX: Float,
    val featherPx: Float,
)

private fun computeSweepTarget(
    layout: TextLayoutResult,
    fullText: String,
    line: LyricLine,
    wordCharSpans: List<Triple<LyricWord, Int, Int>>,
    posMs: Long,
    baseFeatherPx: Float,
    minWordFeatherPx: Float,
    maxLineFeatherPx: Float,
): SweepTarget? {
    val textLen = fullText.length
    if (textLen == 0) return null

    if (wordCharSpans.isNotEmpty()) {
        val first = wordCharSpans.first().first
        val last = wordCharSpans.last().first
        if (posMs <= first.startMs) return null
        if (posMs >= last.endMs) return SweepTarget(fullyLit = true, visualLine = layout.lineCount - 1, sweepX = 0f, featherPx = 0f)

        var activeWordIdx = -1
        var wordEase = 0f
        for (i in wordCharSpans.indices) {
            val w = wordCharSpans[i].first
            if (posMs < w.startMs) break
            val dur = (w.endMs - w.startMs).coerceAtLeast(80L)
            val linear = ((posMs - w.startMs).toFloat() / dur.toFloat()).coerceIn(0f, 1f)
            val eased = 1f - (1f - linear).pow(1.4f)
            activeWordIdx = i
            wordEase = eased
            if (eased < 1f) break
        }
        if (activeWordIdx < 0) return null

        val (_, sCs, sCe) = wordCharSpans[activeWordIdx]
        val startIdx = sCs.coerceIn(0, textLen - 1)
        val lastIdx = (sCe - 1).coerceIn(startIdx, textLen - 1)
        val startLine = layout.getLineForOffset(startIdx)
        val endLine = layout.getLineForOffset(lastIdx)
        if (startLine == endLine) {
            var glyphStart = startIdx
            while (glyphStart < lastIdx && fullText[glyphStart] == ' ') glyphStart++
            val isRtl = layout.getParagraphDirection(startLine) == ResolvedTextDirection.Rtl
            val xs = layout.getHorizontalPosition(glyphStart, true)
            val xe = if (sCe < textLen && layout.getLineForOffset(sCe) == startLine) {
                layout.getHorizontalPosition(sCe, true)
            } else if (isRtl) {
                layout.getLineLeft(startLine)
            } else {
                layout.getLineRight(startLine)
            }
            val feather = (abs(xe - xs) * 0.65f).coerceIn(minWordFeatherPx, baseFeatherPx)
            val startPad = if (activeWordIdx == 0) (if (isRtl) feather * 0.6f else -feather * 0.6f) else 0f
            val endPad = if (activeWordIdx == wordCharSpans.lastIndex) (if (isRtl) -feather * 0.6f else feather * 0.6f) else 0f
            val adjXs = xs + startPad
            val adjXe = xe + endPad
            val sweepX = adjXs + (adjXe - adjXs) * wordEase
            return SweepTarget(fullyLit = false, visualLine = startLine, sweepX = sweepX, featherPx = feather)
        } else {
            val fill = sCs + (sCe - sCs) * wordEase
            val charIdx = fill.toInt().coerceIn(0, textLen - 1)
            val frac = fill - charIdx
            val vLine = layout.getLineForOffset(charIdx)
            val isRtl = layout.getParagraphDirection(vLine) == ResolvedTextDirection.Rtl
            val x0 = layout.getHorizontalPosition(charIdx, true)
            val x1 = if (charIdx + 1 < textLen && layout.getLineForOffset(charIdx + 1) == vLine) {
                layout.getHorizontalPosition(charIdx + 1, true)
            } else if (isRtl) {
                layout.getLineLeft(vLine)
            } else {
                layout.getLineRight(vLine)
            }
            return SweepTarget(fullyLit = false, visualLine = vLine, sweepX = x0 + (x1 - x0) * frac, featherPx = minWordFeatherPx)
        }
    }

    // Line-synced LRC: smooth proportional L-to-R feathered sweep across all visual lines from startMs..endMs.
    val lineSpanMs = (line.endMs - line.startMs).coerceAtLeast(180L)
    if (posMs <= line.startMs) return null
    val linearP = ((posMs - line.startMs).toFloat() / lineSpanMs.toFloat()).coerceIn(0f, 1f)
    if (linearP >= 1f) {
        return SweepTarget(fullyLit = true, visualLine = layout.lineCount - 1, sweepX = 0f, featherPx = 0f)
    }
    val p = 1f - (1f - linearP).pow(1.18f)

    var totalVisualWidth = 0f
    for (v in 0 until layout.lineCount) {
        totalVisualWidth += (layout.getLineRight(v) - layout.getLineLeft(v)).coerceAtLeast(1f)
    }
    val targetTravel = totalVisualWidth * p
    var accum = 0f
    for (v in 0 until layout.lineCount) {
        val left = layout.getLineLeft(v)
        val right = layout.getLineRight(v)
        val width = (right - left).coerceAtLeast(1f)
        if (accum + width >= targetTravel || v == layout.lineCount - 1) {
            val localFrac = ((targetTravel - accum) / width).coerceIn(0f, 1f)
            val isRtl = layout.getParagraphDirection(v) == ResolvedTextDirection.Rtl
            val feather = (width * 0.20f).coerceIn(minWordFeatherPx, maxLineFeatherPx)
            val sweepX = if (isRtl) {
                (right + feather) - (width + 2f * feather) * localFrac
            } else {
                (left - feather) + (width + 2f * feather) * localFrac
            }
            return SweepTarget(fullyLit = false, visualLine = v, sweepX = sweepX, featherPx = feather)
        }
        accum += width
    }
    return null
}

private class KaraokeMaskGradients {
    private val ltr = LinearGradient(
        0f, 0f, 1f, 0f,
        android.graphics.Color.WHITE,
        android.graphics.Color.TRANSPARENT,
        Shader.TileMode.CLAMP,
    )
    private val rtl = LinearGradient(
        0f, 0f, 1f, 0f,
        android.graphics.Color.TRANSPARENT,
        android.graphics.Color.WHITE,
        Shader.TileMode.CLAMP,
    )
    private val matrix = Matrix()

    fun place(rtl: Boolean, xStart: Float, xEnd: Float): Shader {
        val shader = if (rtl) this.rtl else ltr
        matrix.setScale((xEnd - xStart).coerceAtLeast(0.001f), 1f)
        matrix.postTranslate(xStart, 0f)
        shader.setLocalMatrix(matrix)
        return shader
    }
}
