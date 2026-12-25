package com.clashprojects.acoustiq.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.colorResource
import androidx.core.view.WindowCompat

/** Accent Android derives from the wallpaper, or null before Android 12. */
@Composable
@ReadOnlyComposable
fun wallpaperAccent(isDark: Boolean): Color? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    return colorResource(if (isDark) android.R.color.system_accent1_200 else android.R.color.system_accent1_600)
}

@Composable
fun AcoustiQTheme(
    appearanceState: AppearanceState,
    coverSeedColor: Color? = null,
    content: @Composable () -> Unit,
) {
    val systemIsDark = isSystemInDarkTheme()
    AcoustiQTypography.applyAppFont(appearanceState.appFont)
    val colors = AcoustiQPaletteResolver.resolve(
        state = appearanceState,
        coverSeedColor = coverSeedColor,
        systemIsDark = systemIsDark,
        wallpaperAccent = wallpaperAccent(
            isDark = when (appearanceState.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> systemIsDark
            },
        ),
    )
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
