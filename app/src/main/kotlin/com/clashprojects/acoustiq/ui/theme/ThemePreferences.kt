package com.clashprojects.acoustiq.ui.theme

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.appearanceDataStore by preferencesDataStore(name = "acoustiq_appearance")

/**
 * Persists visual mode (Theme polarity, Accent preset, Glass quality, Progressive blur,
 * Auto-fold dock, Dynamic cover tint) and offline lyrics display settings.
 */
class ThemePreferences(context: Context) {
    private val appContext = context.applicationContext

    val appearanceFlow: Flow<AppearanceState> = appContext.appearanceDataStore.data.map { prefs ->
        val mode = when (prefs[KEY_THEME_MODE]) {
            "LIGHT", "BRAUN" -> ThemeMode.LIGHT
            "SYSTEM" -> ThemeMode.SYSTEM
            else -> ThemeMode.DARK
        }
        val migratedMono = prefs[KEY_ACCENT_MIGRATED_MONO_V1] == true
        val rawAccent = prefs[KEY_ACCENT_PRESET]
        val accent = when {
            rawAccent == null -> AccentPreset.MONOCHROME
            !migratedMono && rawAccent == AccentPreset.CYAN.name -> AccentPreset.MONOCHROME
            else -> AccentPreset.entries.firstOrNull { it.name == rawAccent } ?: AccentPreset.MONOCHROME
        }
        val glassMode = when (prefs[KEY_GLASS_MODE]) {
            GlassMode.OFF.name -> GlassMode.OFF
            GlassMode.OPTICAL.name, "FROST" -> GlassMode.OPTICAL
            else -> if (prefs[KEY_LIQUID_GLASS] == false) GlassMode.OFF else GlassMode.OPTICAL
        }
        val appFont = prefs[KEY_APP_FONT]
            ?.let { raw -> AppFontOption.entries.firstOrNull { it.name == raw } }
            ?: AppFontOption.GOOGLE_SANS_FLEX
        val betterGlassPerf = prefs[KEY_BETTER_GLASS_PERF] ?: true
        val progressiveBlur = prefs[KEY_PROGRESSIVE_BLUR] ?: true
        val autoFoldDock = prefs[KEY_AUTO_FOLD_DOCK] ?: true
        val dynamicTint = prefs[KEY_DYNAMIC_TINT] ?: false
        val playerBgMode = prefs[KEY_PLAYER_BG_MODE]
            ?.let { raw -> PlayerBackgroundMode.entries.firstOrNull { it.name == raw } }
            ?: PlayerBackgroundMode.ARTWORK
        val lyricsFontScale = (prefs[KEY_LYRICS_FONT_SCALE] ?: 1.0f).coerceIn(0.8f, 1.5f)
        val lyricsCentered = prefs[KEY_LYRICS_CENTERED] ?: false
        val lyricsStyle = prefs[KEY_LYRICS_STYLE]?.takeIf { it in setOf("default", "flow", "halo") } ?: "flow"
        AppearanceState(
            themeMode = mode,
            accentPreset = accent,
            glassMode = glassMode,
            appFont = appFont,
            betterGlassPerformance = betterGlassPerf,
            progressiveBlurEnabled = progressiveBlur,
            autoFoldDock = autoFoldDock,
            dynamicTintEnabled = dynamicTint,
            playerBackgroundMode = playerBgMode,
            lyricsFontScale = lyricsFontScale,
            lyricsCentered = lyricsCentered,
            lyricsStyle = lyricsStyle,
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        appContext.appearanceDataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun setAccentPreset(preset: AccentPreset) {
        appContext.appearanceDataStore.edit { prefs ->
            prefs[KEY_ACCENT_PRESET] = preset.name
            prefs[KEY_ACCENT_MIGRATED_MONO_V1] = true
        }
    }

    /** One-time upgrade moving previous default-blue users onto Monochrome while allowing Cyan later. */
    suspend fun migrateDefaultAccentToMonochrome() {
        appContext.appearanceDataStore.edit { prefs ->
            if (prefs[KEY_ACCENT_MIGRATED_MONO_V1] == true) return@edit
            if (prefs[KEY_ACCENT_PRESET] == null || prefs[KEY_ACCENT_PRESET] == AccentPreset.CYAN.name) {
                prefs[KEY_ACCENT_PRESET] = AccentPreset.MONOCHROME.name
            }
            prefs[KEY_ACCENT_MIGRATED_MONO_V1] = true
        }
    }

    suspend fun setGlassMode(mode: GlassMode) {
        appContext.appearanceDataStore.edit { prefs ->
            prefs[KEY_GLASS_MODE] = mode.name
            prefs[KEY_LIQUID_GLASS] = mode != GlassMode.OFF
        }
    }

    suspend fun setAppFont(font: AppFontOption) {
        appContext.appearanceDataStore.edit { it[KEY_APP_FONT] = font.name }
    }

    suspend fun setProgressiveBlurEnabled(enabled: Boolean) {
        appContext.appearanceDataStore.edit { it[KEY_PROGRESSIVE_BLUR] = enabled }
    }

    suspend fun setAutoFoldDock(enabled: Boolean) {
        appContext.appearanceDataStore.edit { it[KEY_AUTO_FOLD_DOCK] = enabled }
    }

    suspend fun setDynamicTintEnabled(enabled: Boolean) {
        appContext.appearanceDataStore.edit { it[KEY_DYNAMIC_TINT] = enabled }
    }

    suspend fun setPlayerBackgroundMode(mode: PlayerBackgroundMode) {
        appContext.appearanceDataStore.edit { it[KEY_PLAYER_BG_MODE] = mode.name }
    }

    suspend fun setLyricsFontScale(scale: Float) {
        appContext.appearanceDataStore.edit { it[KEY_LYRICS_FONT_SCALE] = scale.coerceIn(0.8f, 1.5f) }
    }

    suspend fun setLyricsCentered(centered: Boolean) {
        appContext.appearanceDataStore.edit { it[KEY_LYRICS_CENTERED] = centered }
    }

    suspend fun setLyricsStyle(style: String) {
        appContext.appearanceDataStore.edit { it[KEY_LYRICS_STYLE] = style }
    }

    suspend fun exportSnapshot(): Map<String, Any> {
        val prefs = appContext.appearanceDataStore.data.first()
        return buildMap {
            prefs.asMap().forEach { (key, value) ->
                when (value) {
                    is Boolean, is Int, is Long, is Float, is String -> put(key.name, value)
                }
            }
        }
    }

    suspend fun importSnapshot(values: Map<String, Any>) {
        if (values.isEmpty()) return
        appContext.appearanceDataStore.edit { prefs ->
            val stringKeys = mapOf(
                KEY_THEME_MODE.name to KEY_THEME_MODE,
                KEY_ACCENT_PRESET.name to KEY_ACCENT_PRESET,
                KEY_GLASS_MODE.name to KEY_GLASS_MODE,
                KEY_APP_FONT.name to KEY_APP_FONT,
                KEY_PLAYER_BG_MODE.name to KEY_PLAYER_BG_MODE,
                KEY_LYRICS_STYLE.name to KEY_LYRICS_STYLE,
            )
            val boolKeys = mapOf(
                KEY_LIQUID_GLASS.name to KEY_LIQUID_GLASS,
                KEY_BETTER_GLASS_PERF.name to KEY_BETTER_GLASS_PERF,
                KEY_PROGRESSIVE_BLUR.name to KEY_PROGRESSIVE_BLUR,
                KEY_AUTO_FOLD_DOCK.name to KEY_AUTO_FOLD_DOCK,
                KEY_DYNAMIC_TINT.name to KEY_DYNAMIC_TINT,
                KEY_LYRICS_CENTERED.name to KEY_LYRICS_CENTERED,
                KEY_ACCENT_MIGRATED_MONO_V1.name to KEY_ACCENT_MIGRATED_MONO_V1,
            )
            val floatKeys = mapOf(
                KEY_LYRICS_FONT_SCALE.name to KEY_LYRICS_FONT_SCALE,
            )
            for ((name, value) in values) {
                stringKeys[name]?.let { key -> if (value is String) prefs[key] = value }
                boolKeys[name]?.let { key -> if (value is Boolean) prefs[key] = value }
                floatKeys[name]?.let { key -> if (value is Float) prefs[key] = value }
            }
        }
    }

    companion object {
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_ACCENT_PRESET = stringPreferencesKey("accent_preset")
        private val KEY_ACCENT_MIGRATED_MONO_V1 = booleanPreferencesKey("accent_migrated_mono_v1")
        private val KEY_GLASS_MODE = stringPreferencesKey("glass_mode")
        private val KEY_APP_FONT = stringPreferencesKey("app_font")
        private val KEY_LIQUID_GLASS = booleanPreferencesKey("liquid_glass")
        private val KEY_BETTER_GLASS_PERF = booleanPreferencesKey("better_glass_performance")
        private val KEY_PROGRESSIVE_BLUR = booleanPreferencesKey("progressive_blur")
        private val KEY_AUTO_FOLD_DOCK = booleanPreferencesKey("auto_fold_dock")
        private val KEY_DYNAMIC_TINT = booleanPreferencesKey("dynamic_tint")
        private val KEY_PLAYER_BG_MODE = stringPreferencesKey("player_background_mode")
        private val KEY_LYRICS_FONT_SCALE = floatPreferencesKey("lyrics_font_scale")
        private val KEY_LYRICS_CENTERED = booleanPreferencesKey("lyrics_centered")
        private val KEY_LYRICS_STYLE = stringPreferencesKey("lyrics_style")
    }
}
