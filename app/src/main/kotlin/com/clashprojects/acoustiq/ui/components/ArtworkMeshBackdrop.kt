package com.clashprojects.acoustiq.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Clean bilinear artwork color mesh backdrop for Now Playing in BOTH Glass ON and Glass OFF modes.
 * Downsamples embedded cover art into a coarse calibrated 5x5 lattice scaled across the screen with
 * high-quality bilinear filtering, preventing muddy grey mid-tones and keeping over-art white text legible.
 */
@Composable
fun ArtworkMeshBackdrop(
    artworkModel: TrackArtworkModel?,
    fallbackSeedColor: Color,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var meshBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    val artworkKey = remember(artworkModel) {
        artworkModel?.let { "${it.trackId}_${it.filePath.hashCode()}_r${it.revision}" } ?: "none"
    }

    LaunchedEffect(artworkKey) {
        if (artworkModel == null) {
            meshBitmap = null
            return@LaunchedEffect
        }
        val generated = withContext(Dispatchers.IO) {
            buildMeshBitmap(context, artworkModel)
        }
        meshBitmap = generated
    }

    val baseDeep = remember(fallbackSeedColor) {
        lerp(Color(0xFF0E1014), fallbackSeedColor, 0.24f)
    }
    val baseMid = remember(fallbackSeedColor) {
        lerp(Color(0xFF171A21), fallbackSeedColor, 0.38f)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0C0D10)),
    ) {
        AnimatedContent(
            targetState = Pair(artworkKey, meshBitmap),
            transitionSpec = {
                fadeIn(tween(420)) togetherWith fadeOut(tween(420))
            },
            label = "artworkMeshCrossfade",
        ) { (_, image) ->
            if (image != null) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    // Use enclosing diagonal square so any phone/tablet aspect ratio rotated 14°
                    // covers 100% of all four screen corners with zero black wedge leaks.
                    val span = (hypot(size.width, size.height) * 1.12f).roundToInt().coerceAtLeast(1)
                    val offsetX = ((size.width - span) / 2f).roundToInt()
                    val offsetY = ((size.height - span) / 2f).roundToInt()
                    withTransform({
                        rotate(degrees = 14f, pivot = center)
                    }) {
                        drawImage(
                            image = image,
                            srcOffset = IntOffset.Zero,
                            srcSize = IntSize(image.width, image.height),
                            dstOffset = IntOffset(offsetX, offsetY),
                            dstSize = IntSize(span, span),
                            filterQuality = FilterQuality.High,
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.00f to baseMid,
                                0.55f to baseDeep,
                                1.00f to Color(0xFF090A0D),
                            ),
                        ),
                )
            }
        }

        // Top subtle vignette so top-bar white icons remain crisp on bright album art.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.00f to Color.Black.copy(alpha = 0.24f),
                        0.22f to Color.Transparent,
                        0.46f to Color.Black.copy(alpha = 0.14f),
                        0.72f to Color.Black.copy(alpha = 0.36f),
                        1.00f to Color.Black.copy(alpha = 0.56f),
                    ),
                ),
        )
    }
}

private suspend fun buildMeshBitmap(
    context: android.content.Context,
    model: TrackArtworkModel,
): ImageBitmap? {
    val bytes = TrackArtworkLoader.extractBytes(context, model) ?: return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sample = 1
    while (bounds.outWidth / sample > 96 || bounds.outHeight / sample > 96) {
        sample *= 2
    }

    val decoded = BitmapFactory.decodeByteArray(
        bytes,
        0,
        bytes.size,
        BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        },
    ) ?: return null

    val coarse = Bitmap.createScaledBitmap(decoded, 5, 5, true)
    if (coarse !== decoded) decoded.recycle()

    val pixels = IntArray(25)
    coarse.getPixels(pixels, 0, 5, 0, 0, 5, 5)
    for (i in pixels.indices) {
        pixels[i] = calibrateAtmosphericPixel(pixels[i])
    }
    val out = Bitmap.createBitmap(5, 5, Bitmap.Config.ARGB_8888)
    out.setPixels(pixels, 0, 5, 0, 0, 5, 5)
    if (coarse !== out) coarse.recycle()
    return out.asImageBitmap()
}

/**
 * Prevents glaring pure-white mesh blowout (so white over-art ink never loses contrast)
 * and prevents crushed neutral mud while preserving rich cover color identity.
 */
private fun calibrateAtmosphericPixel(argb: Int): Int {
    val r = (argb shr 16) and 0xFF
    val g = (argb shr 8) and 0xFF
    val b = argb and 0xFF

    val hsv = FloatArray(3)
    android.graphics.Color.RGBToHSV(r, g, b, hsv)

    // Gently boost low saturation slightly so grey/beige covers retain atmospheric warmth,
    // without distorting vibrant reds/purples/blues.
    if (hsv[1] > 0.04f && hsv[1] < 0.35f) {
        hsv[1] = (hsv[1] * 1.18f).coerceAtMost(0.45f)
    }
    // Clamp brightness range to keep over-art white typography high-contrast and avoid dead black.
    hsv[2] = hsv[2].coerceIn(0.11f, 0.56f)

    return android.graphics.Color.HSVToColor(0xFF, hsv)
}
