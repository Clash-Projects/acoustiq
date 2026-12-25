package com.clashprojects.acoustiq.ui.chrome

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.compose.animation.core.EaseInCubic
import androidx.compose.animation.core.EaseInOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.clashprojects.acoustiq.ui.theme.GlassMode
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow

fun isLiquidGlassSupported(sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
    sdkInt >= Build.VERSION_CODES.S

/**
 * Floating chrome material selector with GPU shader budgeting:
 * 1. [GlassMode.OPTICAL]: Crisp blur + vibrancy + single-pass edge refraction lens (API 33+).
 *    Heavy depth & chromatic dispersion are reserved for the active dragged tab lens and gated
 *    further when [LocalGlassPerformanceMode] is enabled.
 * 2. [GlassMode.OFF]: Solid neutral matte surface + crisp hairline border (zero GPU blur).
 */
@Composable
fun Modifier.chromeSurface(
    shape: CornerBasedShape,
    glassMode: GlassMode = LocalGlassMode.current,
    betterPerformance: Boolean = LocalGlassPerformanceMode.current,
    exportedBackdrop: LayerBackdrop? = null,
): Modifier {
    val colors = LocalAcoustiQColors.current
    val backdrop = LocalAppBackdrop.current

    if (glassMode == GlassMode.OFF || !isLiquidGlassSupported() || backdrop == null) {
        return this
            .clip(shape)
            .background(colors.chromeFlat, shape)
            .border(0.5.dp, colors.hairline, shape)
    }

    val density = LocalDensity.current
    val isOptical = glassMode == GlassMode.OPTICAL && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val blurPx = with(density) {
        when {
            isOptical && betterPerformance -> 8.dp
            isOptical -> 9.dp
            betterPerformance -> 12.dp
            else -> 16.dp
        }.toPx()
    }
    val lensHeightPx = with(density) { (if (betterPerformance) 14.dp else 22.dp).toPx() }
    val lensAmountPx = with(density) { (if (betterPerformance) 16.dp else 24.dp).toPx() }
    val tintColor = colors.glassTint
    val isDark = colors.isDark

    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            vibrancy()
            blur(blurPx)
            if (isOptical) {
                lens(
                    refractionHeight = lensHeightPx,
                    refractionAmount = lensAmountPx,
                    depthEffect = !betterPerformance,
                    chromaticAberration = !betterPerformance,
                )
            }
        },
        highlight = {
            Highlight.Default.copy(alpha = if (isDark) 0.94f else 0.88f)
        },
        shadow = {
            if (isDark) {
                Shadow(
                    radius = 16.dp,
                    offset = DpOffset(0.dp, 4.dp),
                    color = Color.Black.copy(alpha = 0.28f),
                )
            } else {
                Shadow(
                    radius = 8.dp,
                    offset = DpOffset(0.dp, 2.dp),
                    color = Color.Black.copy(alpha = 0.06f),
                )
            }
        },
        exportedBackdrop = exportedBackdrop,
        onDrawSurface = {
            drawRect(color = tintColor, size = size)
            if (isDark) drawRect(brush = DarkGlassGrain.brush, size = size)
        },
    )
        .border(
            width = 0.5.dp,
            color = if (isDark) Color.White.copy(alpha = 0.15f) else Color.Black.copy(alpha = 0.10f),
            shape = shape,
        )
}

/**
 * Over-artwork luminous surface specifically calibrated for expanded Now Playing controls:
 * - [GlassMode.OPTICAL]: Refractions & blur over live artwork mesh with luminous
 *   clear rim highlight, avoiding dark muddy smudges.
 * - [GlassMode.OFF]: Clean translucent dark-tonal matte surface with fine specular hairline.
 */
@Composable
fun Modifier.playerGlassSurface(
    shape: CornerBasedShape,
    glassMode: GlassMode = LocalGlassMode.current,
    tintColor: Color = Color.White.copy(alpha = 0.13f),
    flatColor: Color = Color(0xFF151518).copy(alpha = 0.72f),
    borderColor: Color = Color.White.copy(alpha = 0.18f),
): Modifier {
    val backdrop = LocalAppBackdrop.current

    if (glassMode == GlassMode.OFF || !isLiquidGlassSupported() || backdrop == null) {
        return this
            .clip(shape)
            .background(flatColor, shape)
            .border(0.6.dp, borderColor.copy(alpha = 0.16f), shape)
    }

    val density = LocalDensity.current
    val blurPx = with(density) { 16.dp.toPx() }

    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            vibrancy()
            blur(blurPx)
        },
        highlight = {
            Highlight.Default.copy(alpha = 0.78f)
        },
        shadow = {
            Shadow(
                radius = 10.dp,
                offset = DpOffset(0.dp, 3.dp),
                color = Color.Black.copy(alpha = 0.22f),
            )
        },
        onDrawSurface = {
            drawRect(color = tintColor, size = size)
            drawRect(brush = DarkGlassGrain.brush, size = size)
        },
    )
        .border(0.6.dp, borderColor, shape)
}

/**
 * Heavy frosted charcoal/alabaster glass surface for floating popup menus, sort popovers,
 * and audio pipeline overlays (high blur + vibrancy, zero edge lens distortion for legibility).
 */
@Composable
fun Modifier.frostedPopupSurface(
    shape: CornerBasedShape,
    glassMode: GlassMode = LocalGlassMode.current,
    opaqueOverride: Boolean = false,
): Modifier {
    val colors = LocalAcoustiQColors.current
    val backdrop = LocalAppBackdrop.current
    val isDark = colors.isDark
    val flatFill = colors.surface

    if (opaqueOverride || glassMode == GlassMode.OFF || !isLiquidGlassSupported() || backdrop == null) {
        return this
            .clip(shape)
            .background(flatFill, shape)
            .border(0.5.dp, colors.hairline, shape)
    }

    val density = LocalDensity.current
    val blurPx = with(density) { 22.dp.toPx() }
    val fill = flatFill.copy(alpha = if (isDark) 0.86f else 0.88f)

    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            vibrancy()
            blur(blurPx)
        },
        highlight = {
            Highlight.Default.copy(alpha = if (isDark) 0.35f else 0.50f)
        },
        shadow = {
            Shadow(
                radius = 22.dp,
                offset = DpOffset(0.dp, 8.dp),
                color = Color.Black.copy(alpha = if (isDark) 0.38f else 0.14f),
            )
        },
        onDrawSurface = {
            drawRect(color = fill, size = size)
            if (isDark) drawRect(brush = DarkGlassGrain.brush, size = size)
        },
    )
        .border(0.5.dp, if (isDark) Color.White.copy(alpha = 0.12f) else colors.hairline, shape)
}

/**
 * Reusable 64x64 monochrome noise brush to eliminate 8-bit gradient banding on dark OLED glass.
 */
private object DarkGlassGrain {
    val brush: ShaderBrush by lazy {
        val side = 64
        val pixels = IntArray(side * side)
        var seed = 0x13579BDF
        for (i in pixels.indices) {
            seed = seed xor (seed shl 13)
            seed = seed xor (seed ushr 17)
            seed = seed xor (seed shl 5)
            val luma = seed and 0xFF
            pixels[i] = AndroidColor.argb(10, luma, luma, luma)
        }
        val bitmap = Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888)
        ShaderBrush(ImageShader(bitmap.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
    }
}

/**
 * Circular glass/matte navigation action button (Settings, Back, Search/Close).
 */
@Composable
fun AcoustiQChromeCircleButton(
    onClick: () -> Unit,
    glassMode: GlassMode = LocalGlassMode.current,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(size)
            .chromeSurface(shape = CircleShape, glassMode = glassMode)
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

private val TopEdgeMaskBrush = Brush.verticalGradient(
    colorStops = Array(11) { idx ->
        val t = idx / 10f
        val alpha = if (t <= 0.35f) {
            1f
        } else {
            val localT = ((t - 0.35f) / 0.65f).coerceIn(0f, 1f)
            1f - EaseInOut.transform(localT)
        }
        t to Color.Black.copy(alpha = alpha)
    },
)

/**
 * Scroll-aware progressive edge treatment:
 * - Top (`isTop = true`): Driven by `topBlurFraction` (`0f` at scroll top so screen titles stay
 *   razor-sharp; smoothly ramps to `1f` once content scrolls behind status bar). Combines optical
 *   backdrop mist with a calibrated canvas fade to prevent sharp+blurred double-vision ghosting.
 * - Bottom (`isTop = false`): Zero-GPU-blur 16-stop `EaseInCubic` floor scrim behind bottom chrome.
 */
@Composable
fun ProgressiveEdgeScrim(
    enabled: Boolean,
    isTop: Boolean,
    height: Dp,
    glassMode: GlassMode = LocalGlassMode.current,
    topBlurFraction: Float = 1f,
    modifier: Modifier = Modifier,
) {
    if (!enabled) return
    val colors = LocalAcoustiQColors.current
    val backdrop = LocalAppBackdrop.current
    val betterPerformance = LocalGlassPerformanceMode.current
    val effectiveFraction = if (isTop) topBlurFraction.coerceIn(0f, 1f) else 1f

    if (isTop && effectiveFraction <= 0.01f) return

    if (isTop && glassMode != GlassMode.OFF && isLiquidGlassSupported() && backdrop != null) {
        val density = LocalDensity.current
        val blurPx = with(density) {
            ((if (betterPerformance) 12.dp else 20.dp) * effectiveFraction).toPx()
        }
        val topVeilBrush = remember(colors.canvas, effectiveFraction) {
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0.00f to colors.canvas.copy(alpha = 0.86f * effectiveFraction),
                    0.48f to colors.canvas.copy(alpha = 0.42f * effectiveFraction),
                    1.00f to colors.canvas.copy(alpha = 0f),
                ),
            )
        }

        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(height),
        ) {
            // Layer A: Masked optical blur backdrop (dissolves scrolled covers behind status bar)
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.Offscreen
                        alpha = effectiveFraction
                    }
                    .drawWithContent {
                        drawContent()
                        drawRect(brush = TopEdgeMaskBrush, blendMode = BlendMode.DstIn)
                    }
                    .drawPlainBackdrop(
                        backdrop = backdrop,
                        shape = { RectangleShape },
                        effects = { blur(blurPx) },
                        onDrawSurface = { drawRect(color = colors.canvas.copy(alpha = 0.16f), size = size) },
                    ),
            )
            // Layer B: Atmospheric veil blends sharp-to-blurred transition without ghost outlines
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(topVeilBrush),
            )
        }
        return
    }

    val scrimBrush = remember(colors.canvas, isTop, effectiveFraction) {
        val stops = 16
        Brush.verticalGradient(
            colorStops = Array(stops) { i ->
                val t = i / (stops - 1f)
                val alpha = if (isTop) {
                    EaseInCubic.transform(1f - t) * 0.92f * effectiveFraction
                } else {
                    EaseInCubic.transform(t) * 0.92f
                }
                t to colors.canvas.copy(alpha = alpha)
            },
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(scrimBrush),
    )
}
