package com.clashprojects.acoustiq.ui.theme

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.appearanceDataStore by preferencesDataStore(name = "acoustiq_appearance")

/**
 * Persists visual mode (Theme polarity, Accent preset, Glass quality, Progressive blur,
 * Auto-fold dock, Dynamic cover tint).
 */
class ThemePreferences(context: Context) {
    private val appContext = context.applicationContext

    val appearanceFlow: Flow<AppearanceState> = appContext.appearanceDataStore.data.map { prefs ->
        val mode = prefs[KEY_THEME_MODE]
            ?.let { raw -> ThemeMode.entries.firstOrNull { it.name == raw } }
            ?: ThemeMode.AMOLED
        val accent = prefs[KEY_ACCENT_PRESET]
            ?.let { raw -> AccentPreset.entries.firstOrNull { it.name == raw } }
            ?: AccentPreset.CYAN
        val glassMode = prefs[KEY_GLASS_MODE]
            ?.let { raw -> GlassMode.entries.firstOrNull { it.name == raw } }
            ?: if (prefs[KEY_LIQUID_GLASS] == false) GlassMode.OFF else GlassMode.OPTICAL
        val betterGlassPerf = prefs[KEY_BETTER_GLASS_PERF] ?: false
        val progressiveBlur = prefs[KEY_PROGRESSIVE_BLUR] ?: true
        val autoFoldDock = prefs[KEY_AUTO_FOLD_DOCK] ?: true
        val dynamicTint = prefs[KEY_DYNAMIC_TINT] ?: false
        AppearanceState(
            themeMode = mode,
            accentPreset = accent,
            glassMode = glassMode,
            betterGlassPerformance = betterGlassPerf,
            progressiveBlurEnabled = progressiveBlur,
            autoFoldDock = autoFoldDock,
            dynamicTintEnabled = dynamicTint,
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        appContext.appearanceDataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun setAccentPreset(preset: AccentPreset) {
        appContext.appearanceDataStore.edit { it[KEY_ACCENT_PRESET] = preset.name }
    }

    suspend fun setGlassMode(mode: GlassMode) {
        appContext.appearanceDataStore.edit { prefs ->
            prefs[KEY_GLASS_MODE] = mode.name
            prefs[KEY_LIQUID_GLASS] = mode != GlassMode.OFF
        }
    }

    suspend fun setBetterGlassPerformance(enabled: Boolean) {
        appContext.appearanceDataStore.edit { it[KEY_BETTER_GLASS_PERF] = enabled }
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

    companion object {
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_ACCENT_PRESET = stringPreferencesKey("accent_preset")
        private val KEY_GLASS_MODE = stringPreferencesKey("glass_mode")
        private val KEY_LIQUID_GLASS = booleanPreferencesKey("liquid_glass")
        private val KEY_BETTER_GLASS_PERF = booleanPreferencesKey("better_glass_performance")
        private val KEY_PROGRESSIVE_BLUR = booleanPreferencesKey("progressive_blur")
        private val KEY_AUTO_FOLD_DOCK = booleanPreferencesKey("auto_fold_dock")
        private val KEY_DYNAMIC_TINT = booleanPreferencesKey("dynamic_tint")
    }
}
