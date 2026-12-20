package com.clashprojects.acoustiq.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

@Composable
fun AcoustiQTheme(
    appearanceState: AppearanceState,
    coverSeedColor: Color? = null,
    content: @Composable () -> Unit,
) {
    val systemIsDark = isSystemInDarkTheme()
    AcoustiQTypography.applyAppFont(appearanceState.appFont)
    val colors = AcoustiQPaletteResolver.resolve(appearanceState, coverSeedColor, systemIsDark)
    val widthClass = rememberWindowWidthClass()

    val materialScheme = if (colors.isDark) {
        darkColorScheme(
            background = colors.canvas,
            surface = colors.surface,
            surfaceVariant = colors.surfaceElevated,
            primary = colors.accent,
            onPrimary = colors.onAccent,
            onBackground = colors.textPrimary,
            onSurface = colors.textPrimary,
            onSurfaceVariant = colors.textSecondary,
        )
    } else {
        lightColorScheme(
            background = colors.canvas,
            surface = colors.surface,
            surfaceVariant = colors.surfaceElevated,
            primary = colors.accent,
            onPrimary = colors.onAccent,
            onBackground = colors.textPrimary,
            onSurface = colors.textPrimary,
            onSurfaceVariant = colors.textSecondary,
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !colors.isDark
            controller.isAppearanceLightNavigationBars = !colors.isDark
        }
    }

    CompositionLocalProvider(
        LocalAcoustiQColors provides colors,
        LocalWindowWidthClass provides widthClass,
    ) {
        MaterialTheme(
            colorScheme = materialScheme,
            typography = AcoustiQTypography.toMaterialTypography(appearanceState.appFont),
            content = content,
        )
    }
}
