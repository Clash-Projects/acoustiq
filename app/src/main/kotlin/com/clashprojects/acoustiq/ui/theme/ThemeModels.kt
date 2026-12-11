package com.clashprojects.acoustiq.ui.theme

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    AMOLED("AMOLED"),
    LIGHT("Light"),
    BRAUN("Braun Studio"),
}

enum class AccentPreset(val label: String) {
    CYAN("Cyan"),
    AMBER("Amber"),
    MONOCHROME("Monochrome"),
}

enum class GlassMode(val label: String) {
    OPTICAL("Optical Lens"),
    FROST("Frost (Fast)"),
    OFF("Off (Matte)"),
}

data class AppearanceState(
    val themeMode: ThemeMode = ThemeMode.AMOLED,
    val accentPreset: AccentPreset = AccentPreset.CYAN,
    val glassMode: GlassMode = GlassMode.OPTICAL,
    val betterGlassPerformance: Boolean = false,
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
