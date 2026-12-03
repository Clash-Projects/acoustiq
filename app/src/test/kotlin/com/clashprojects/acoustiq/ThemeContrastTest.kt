package com.clashprojects.acoustiq

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.clashprojects.acoustiq.ui.theme.AccentPreset
import com.clashprojects.acoustiq.ui.theme.AcoustiQPaletteResolver
import com.clashprojects.acoustiq.ui.theme.AcoustiQWidthClass
import com.clashprojects.acoustiq.ui.theme.AppearanceState
import com.clashprojects.acoustiq.ui.theme.GlassMode
import com.clashprojects.acoustiq.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

class ThemeContrastTest {

    @Test
    fun monochromeWhiteAccentComputesDarkInk() {
        val colors = AcoustiQPaletteResolver.resolve(
            AppearanceState(
                themeMode = ThemeMode.AMOLED,
                accentPreset = AccentPreset.MONOCHROME,
            )
        )
        assertEquals(Color(0xFFFFFFFF), colors.accent)
        assertTrue("Monochrome dark ink must have low luminance", colors.onAccent.luminance() < 0.1f)
    }

    @Test
    fun allThemeAndAccentCombinationsMeetWcagContrast() {
        for (mode in ThemeMode.entries) {
            for (accent in AccentPreset.entries) {
                val c = AcoustiQPaletteResolver.resolve(
                    AppearanceState(themeMode = mode, accentPreset = accent)
                )
                val accentContrast = contrastRatio(c.accent, c.onAccent)
                assertTrue(
                    "Contrast failed for $mode / $accent: $accentContrast",
                    accentContrast >= 4.5,
                )
                val bodyContrast = contrastRatio(c.canvas, c.textPrimary)
                assertTrue(
                    "Body text contrast failed for $mode: $bodyContrast",
                    bodyContrast >= 7.0,
                )
            }
        }
    }

    @Test
    fun dynamicTintClampsAtTwentyFivePercent() {
        val pureBlack = Color(0xFF000000)
        val pureWhite = Color(0xFFFFFFFF)
        val clamped = AcoustiQPaletteResolver.blendCanvasWithCover(
            baseCanvas = pureBlack,
            coverSeed = pureWhite,
            fraction = 0.90f,
        )
        // Clamped at 25% -> luminance stays well below 0.10 (polarity stays dark)
        assertTrue(clamped.red <= 0.26f)
        assertTrue(clamped.luminance() < 0.10f)
    }

    @Test
    fun windowWidthClassBreakpointsMatchConstitution() {
        assertEquals(AcoustiQWidthClass.COMPACT, AcoustiQWidthClass.fromWidthDp(390))
        assertFalse(AcoustiQWidthClass.COMPACT.isTabletOrWide)
        assertEquals(AcoustiQWidthClass.MEDIUM, AcoustiQWidthClass.fromWidthDp(600))
        assertEquals(AcoustiQWidthClass.MEDIUM, AcoustiQWidthClass.fromWidthDp(800))
        assertEquals(AcoustiQWidthClass.EXPANDED, AcoustiQWidthClass.fromWidthDp(840))
        assertTrue(AcoustiQWidthClass.EXPANDED.isTabletOrWide)
    }

    @Test
    fun flatAndGlassIndicatorTokensHaveClearVisibility() {
        for (mode in ThemeMode.entries) {
            val c = AcoustiQPaletteResolver.resolve(AppearanceState(themeMode = mode))
            assertTrue("flatIndicator too faint for $mode", c.flatIndicator.alpha >= 0.08f)
            assertTrue("glassIndicator too faint for $mode", c.glassIndicator.alpha >= 0.14f)
        }
        val defaultAppearance = AppearanceState()
        assertEquals(GlassMode.OPTICAL, defaultAppearance.glassMode)
        assertTrue(defaultAppearance.progressiveBlurEnabled)
        assertTrue(defaultAppearance.autoFoldDock)
    }

    private fun contrastRatio(a: Color, b: Color): Double {
        val la = a.luminance().toDouble()
        val lb = b.luminance().toDouble()
        val lighter = max(la, lb) + 0.05
        val darker = min(la, lb) + 0.05
        return lighter / darker
    }
}
