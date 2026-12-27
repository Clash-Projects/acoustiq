package com.clashprojects.acoustiq.ui.theme

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System"),
}

enum class AccentPreset(val label: String) {
    CYAN("Cyan"),
    AMBER("Amber"),
    MONOCHROME("Monochrome"),
    VIOLET("Violet"),
    ROSE("Rose"),
    INDIGO("Indigo"),
    WALLPAPER("Wallpaper"),
}

enum class GlassMode(val label: String) {
    OPTICAL("On"),
    OFF("Off"),
}

enum class AppFontOption(val label: String) {
    GOOGLE_SANS_FLEX("Google Sans Flex"),
    SYSTEM_DEFAULT("System Default"),
    SERIF("Serif"),
    MONOSPACE("Monospace"),
}

enum class PlayerBackgroundMode(val label: String) {
    ARTWORK("Artwork"),
    BLACK("Black"),
    WHITE("White"),
}

data class AppearanceState(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentPreset: AccentPreset = AccentPreset.MONOCHROME,
    val glassMode: GlassMode = GlassMode.OPTICAL,
    val appFont: AppFontOption = AppFontOption.GOOGLE_SANS_FLEX,
    val betterGlassPerformance: Boolean = true,
    val progressiveBlurEnabled: Boolean = true,
    val autoFoldDock: Boolean = true,
    val dynamicTintEnabled: Boolean = false,
    val playerBackgroundMode: PlayerBackgroundMode = PlayerBackgroundMode.ARTWORK,
    val lyricsFontScale: Float = 1.0f,
    val lyricsCentered: Boolean = false,
    val lyricsStyle: String = "flow",
) {
    val isLiquidGlass: Boolean
        get() = glassMode != GlassMode.OFF
}
