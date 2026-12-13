package com.clashprojects.acoustiq.ui.theme

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
}

enum class AccentPreset(val label: String) {
    CYAN("Cyan"),
    AMBER("Amber"),
    MONOCHROME("Monochrome"),
}

enum class GlassMode(val label: String) {
    OPTICAL("On"),
    OFF("Off"),
}

data class AppearanceState(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentPreset: AccentPreset = AccentPreset.CYAN,
    val glassMode: GlassMode = GlassMode.OPTICAL,
    val betterGlassPerformance: Boolean = true,
    val progressiveBlurEnabled: Boolean = true,
    val autoFoldDock: Boolean = true,
    val dynamicTintEnabled: Boolean = false,
    val lyricsFontScale: Float = 1.0f,
    val lyricsCentered: Boolean = false,
    val lyricsStyle: String = "flow",
) {
    val isLiquidGlass: Boolean
        get() = glassMode != GlassMode.OFF
}
