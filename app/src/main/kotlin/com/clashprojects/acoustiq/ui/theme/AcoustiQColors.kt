package com.clashprojects.acoustiq.ui.theme

import android.graphics.Bitmap
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.palette.graphics.Palette

@Immutable
data class AcoustiQColors(
    val isDark: Boolean,
    val canvas: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val chromeFlat: Color,
    val glassTint: Color,
    val glassIndicator: Color,
    val flatIndicator: Color,
    val hairline: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val onAccent: Color,
    val genuineEmerald: Color,
    val suspiciousAmber: Color,
    val fakeCoral: Color,
)

val LocalAcoustiQColors = staticCompositionLocalOf {
    AcoustiQPaletteResolver.resolve(AppearanceState())
}

/**
 * Pure color & contrast resolver enforcing ui-invariants.md Sections 1 & 6:
 * - Four calm solid canvases: neutral Charcoal Dark, pure AMOLED, crisp White Light, Braun Studio
 * - Explicit WCAG `onAccent` ink computation (Monochrome `#FFFFFF` -> `#0F141C` dark ink)
 * - Dynamic cover wash clamped strictly at `<= 25%` outside Now Playing
 */
object AcoustiQPaletteResolver {
    const val MAX_DYNAMIC_TINT_FRACTION = 0.25f

    private val DARK_INK = Color(0xFF0F141C)
    private val LIGHT_INK = Color(0xFFFFFFFF)

    fun resolve(
        state: AppearanceState,
        coverSeedColor: Color? = null,
    ): AcoustiQColors {
        val isDark = state.themeMode != ThemeMode.LIGHT && state.themeMode != ThemeMode.BRAUN

        val baseCanvas = when (state.themeMode) {
            ThemeMode.DARK -> Color(0xFF0D0D0F)
            ThemeMode.AMOLED -> Color(0xFF000000)
            ThemeMode.LIGHT -> Color(0xFFFFFFFF)
            ThemeMode.BRAUN -> Color(0xFFECE8E1)
        }

        val tintedCanvas = if (state.dynamicTintEnabled && coverSeedColor != null) {
            blendCanvasWithCover(baseCanvas, coverSeedColor, fraction = if (isDark) 0.10f else 0.14f)
        } else {
            baseCanvas
        }

        val accent = when (state.accentPreset) {
            AccentPreset.CYAN -> if (isDark) Color(0xFF00D2FF) else Color(0xFF00739E)
            AccentPreset.AMBER -> if (isDark) Color(0xFFFFA726) else Color(0xFF9E5800)
            AccentPreset.MONOCHROME -> if (isDark) Color(0xFFFFFFFF) else Color(0xFF111317)
        }

        val onAccent = computeOnAccent(accent)

        return when (state.themeMode) {
            ThemeMode.DARK -> AcoustiQColors(
                isDark = true,
                canvas = tintedCanvas,
                surface = Color(0xFF161618),
                surfaceElevated = Color(0xFF202024),
                chromeFlat = Color(0xFF1A1A1D),
                glassTint = Color(0xFF28282E).copy(alpha = 0.42f),
                glassIndicator = Color.White.copy(alpha = 0.20f),
                flatIndicator = Color.White.copy(alpha = 0.14f),
                hairline = Color.White.copy(alpha = 0.12f),
                textPrimary = Color(0xFFF5F5F7),
                textSecondary = Color(0xFF949499),
                accent = accent,
                onAccent = onAccent,
                genuineEmerald = Color(0xFF00E676),
                suspiciousAmber = Color(0xFFFFB74D),
                fakeCoral = Color(0xFFFF5252),
            )

            ThemeMode.AMOLED -> AcoustiQColors(
                isDark = true,
                canvas = tintedCanvas,
                surface = Color(0xFF0E0E10),
                surfaceElevated = Color(0xFF18181C),
                chromeFlat = Color(0xFF17171A),
                glassTint = Color(0xFF242429).copy(alpha = 0.44f),
                glassIndicator = Color.White.copy(alpha = 0.22f),
                flatIndicator = Color.White.copy(alpha = 0.14f),
                hairline = Color.White.copy(alpha = 0.14f),
                textPrimary = Color(0xFFFFFFFF),
                textSecondary = Color(0xFF8E8E93),
                accent = accent,
                onAccent = onAccent,
                genuineEmerald = Color(0xFF00E676),
                suspiciousAmber = Color(0xFFFFB74D),
                fakeCoral = Color(0xFFFF5252),
            )

            ThemeMode.LIGHT -> AcoustiQColors(
                isDark = false,
                canvas = tintedCanvas,
                surface = Color(0xFFF6F6F8),
                surfaceElevated = Color(0xFFE9EAEE),
                chromeFlat = Color(0xFFF7F7F9),
                glassTint = Color.White.copy(alpha = 0.64f),
                glassIndicator = Color.White.copy(alpha = 0.78f),
                flatIndicator = Color.Black.copy(alpha = 0.10f),
                hairline = Color.Black.copy(alpha = 0.08f),
                textPrimary = Color(0xFF000000),
                textSecondary = Color(0xFF636366),
                accent = accent,
                onAccent = onAccent,
                genuineEmerald = Color(0xFF0A7E3E),
                suspiciousAmber = Color(0xFFB76800),
                fakeCoral = Color(0xFFC62828),
            )

            ThemeMode.BRAUN -> AcoustiQColors(
                isDark = false,
                canvas = tintedCanvas,
                surface = Color(0xFFF5F2EC),
                surfaceElevated = Color(0xFFE1DDD4),
                chromeFlat = Color(0xFFF3EFE8),
                glassTint = Color(0xFFF7F4EE).copy(alpha = 0.68f),
                glassIndicator = Color.White.copy(alpha = 0.80f),
                flatIndicator = Color.Black.copy(alpha = 0.10f),
                hairline = Color.Black.copy(alpha = 0.10f),
                textPrimary = Color(0xFF1A1917),
                textSecondary = Color(0xFF5D5A53),
                accent = accent,
                onAccent = onAccent,
                genuineEmerald = Color(0xFF0A7E3E),
                suspiciousAmber = Color(0xFFB76800),
                fakeCoral = Color(0xFFC62828),
            )
        }
    }

    fun computeOnAccent(accent: Color): Color {
        val lum = accent.luminance()
        val contrastWithDark = (lum + 0.05f) / (DARK_INK.luminance() + 0.05f)
        val contrastWithLight = (LIGHT_INK.luminance() + 0.05f) / (lum + 0.05f)
        return if (contrastWithDark >= contrastWithLight) DARK_INK else LIGHT_INK
    }

    fun blendCanvasWithCover(
        baseCanvas: Color,
        coverSeed: Color,
        fraction: Float,
    ): Color {
        val clamped = fraction.coerceIn(0f, MAX_DYNAMIC_TINT_FRACTION)
        return lerp(baseCanvas, coverSeed.copy(alpha = 1f), clamped)
    }

    fun extractCoverSeedColor(bitmap: Bitmap?): Color? {
        if (bitmap == null) return null
        val palette = Palette.from(bitmap).maximumColorCount(8).generate()
        val swatch = palette.vibrantSwatch
            ?: palette.mutedSwatch
            ?: palette.dominantSwatch
            ?: return null
        return Color(swatch.rgb)
    }
}
