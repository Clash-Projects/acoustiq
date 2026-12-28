package com.clashprojects.acoustiq.dsp

import android.content.Context
import com.clashprojects.acoustiq.playback.OutputRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Output-route buckets for per-device EQ/DSP profiles.
 */
enum class DspRouteKey(val label: String) {
    SPEAKER("Speaker"),
    WIRED("Wired Headphones"),
    BLUETOOTH("Bluetooth"),
    USB_DAC("USB DAC");

    companion object {
        fun fromOutputRoute(route: OutputRoute): DspRouteKey = when (route) {
            OutputRoute.USB_DIRECT -> USB_DAC
            OutputRoute.BLUETOOTH_A2DP, OutputRoute.BLUETOOTH_LE -> BLUETOOTH
            OutputRoute.WIRED_HEADSET -> WIRED
            OutputRoute.SPEAKER, OutputRoute.OBOE_MMAP, OutputRoute.AUDIOTRACK_MIXER, OutputRoute.UNKNOWN -> SPEAKER
        }
    }
}

data class DspPreferencesState(
    val profiles: Map<DspRouteKey, DspConfig> = DspRouteKey.entries.associateWith { DspConfig() },
    val replayGainMode: ReplayGainMode = ReplayGainMode.OFF,
    val replayGainPreampDb: Float = 0f,
    val allowDspOnBitPerfect: Boolean = false,
    val activePresetNames: Map<DspRouteKey, String> = DspRouteKey.entries.associateWith { "Flat" },
    val customPresets: List<EqPreset> = emptyList(),
) {
    fun profileFor(route: DspRouteKey): DspConfig = profiles[route] ?: DspConfig()
    fun presetNameFor(route: DspRouteKey): String = activePresetNames[route] ?: "Flat"
}

/**
 * SharedPreferences-backed store for per-output EQ/DSP profiles, ReplayGain mode,
 * imported presets, and the Bit-Perfect bypass override flag.
 */
class DspPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(loadState())
    val state: StateFlow<DspPreferencesState> = _state.asStateFlow()

    fun reload() {
        _state.value = loadState()
    }

    fun updateProfile(route: DspRouteKey, config: DspConfig, presetName: String = "Custom") {
        val current = _state.value
        val updatedProfiles = current.profiles.toMutableMap().apply { put(route, config) }
        val updatedNames = current.activePresetNames.toMutableMap().apply { put(route, presetName) }
        prefs.edit()
            .putString(profileKey(route), encodeConfig(config))
            .putString(presetNameKey(route), presetName)
            .apply()
        _state.value = current.copy(profiles = updatedProfiles, activePresetNames = updatedNames)
    }

    fun setReplayGainMode(mode: ReplayGainMode) {
        prefs.edit().putString(KEY_RG_MODE, mode.name).apply()
        _state.value = _state.value.copy(replayGainMode = mode)
    }

    fun setReplayGainPreampDb(preampDb: Float) {
        val clamped = if (preampDb.isFinite()) preampDb.coerceIn(-12f, 12f) else 0f
        prefs.edit().putFloat(KEY_RG_PREAMP, clamped).apply()
        _state.value = _state.value.copy(replayGainPreampDb = clamped)
    }

    fun setAllowDspOnBitPerfect(allow: Boolean) {
        prefs.edit().putBoolean(KEY_ALLOW_BIT_PERFECT_DSP, allow).apply()
        _state.value = _state.value.copy(allowDspOnBitPerfect = allow)
    }

    fun saveCustomPreset(preset: EqPreset) {
        val updated = (_state.value.customPresets.filterNot { it.name.equals(preset.name, ignoreCase = true) } + preset)
            .takeLast(24)
        saveCustomPresets(updated)
        _state.value = _state.value.copy(customPresets = updated)
    }

    private fun loadState(): DspPreferencesState {
        val profiles = DspRouteKey.entries.associateWith { route ->
            prefs.getString(profileKey(route), null)?.let(::decodeConfig) ?: DspConfig()
        }
        val names = DspRouteKey.entries.associateWith { route ->
            prefs.getString(presetNameKey(route), "Flat") ?: "Flat"
        }
        val rgMode = prefs.getString(KEY_RG_MODE, ReplayGainMode.OFF.name)
            ?.let { raw -> ReplayGainMode.entries.firstOrNull { it.name == raw } }
            ?: ReplayGainMode.OFF
        val rgPreamp = prefs.getFloat(KEY_RG_PREAMP, 0f).coerceIn(-12f, 12f)
        val allowOverride = prefs.getBoolean(KEY_ALLOW_BIT_PERFECT_DSP, false)
        val customPresets = prefs.getString(KEY_CUSTOM_PRESETS, null)?.let(::decodeCustomPresets).orEmpty()

        return DspPreferencesState(
            profiles = profiles,
            replayGainMode = rgMode,
            replayGainPreampDb = rgPreamp,
            allowDspOnBitPerfect = allowOverride,
            activePresetNames = names,
            customPresets = customPresets,
        )
    }

    private fun encodeConfig(config: DspConfig): String = JSONObject().apply {
        put("eqEnabled", config.eqEnabled)
        put("manualPreampDb", config.manualPreampDb.toDouble())
        put("autoPreamp", config.autoPreamp)
        put("crossfeed", config.crossfeed.name)
        put("limiterEnabled", config.limiterEnabled)
        put("limiterCeilingDbfs", config.limiterCeilingDbfs.toDouble())
        put("dither", config.dither.name)
        val bandsArr = JSONArray()
        config.bands.take(DspConfig.MAX_EQ_BANDS).forEach { b ->
            bandsArr.put(
                JSONObject().apply {
                    put("freqHz", b.freqHz.toDouble())
                    put("gainDb", b.gainDb.toDouble())
                    put("q", b.q.toDouble())
                    put("type", b.type.name)
                    put("enabled", b.enabled)
                }
            )
        }
        put("bands", bandsArr)
    }.toString()

    private fun decodeConfig(json: String): DspConfig = runCatching {
        val obj = JSONObject(json)
        val crossfeed = CrossfeedMode.entries.firstOrNull { it.name == obj.optString("crossfeed") }
            ?: CrossfeedMode.OFF
        val dither = DitherMode.entries.firstOrNull { it.name == obj.optString("dither") }
            ?: DitherMode.AUTO
        val arr = obj.optJSONArray("bands")
        val bands = if (arr != null && arr.length() > 0) {
            buildList {
                for (i in 0 until minOf(arr.length(), DspConfig.MAX_EQ_BANDS)) {
                    val b = arr.optJSONObject(i) ?: continue
                    val type = EqFilterType.entries.firstOrNull { it.name == b.optString("type") }
                        ?: EqFilterType.PEAKING
                    add(
                        EqBand(
                            freqHz = b.optDouble("freqHz", 1000.0).toFloat(),
                            gainDb = b.optDouble("gainDb", 0.0).toFloat(),
                            q = b.optDouble("q", 1.414).toFloat(),
                            type = type,
                            enabled = b.optBoolean("enabled", true),
                        ).clamped()
                    )
                }
            }
        } else {
            DspConfig.defaultIsoBands()
        }
        DspConfig(
            eqEnabled = obj.optBoolean("eqEnabled", false),
            manualPreampDb = obj.optDouble("manualPreampDb", 0.0).toFloat(),
            autoPreamp = obj.optBoolean("autoPreamp", true),
            bands = bands,
            crossfeed = crossfeed,
            limiterEnabled = obj.optBoolean("limiterEnabled", false),
            limiterCeilingDbfs = obj.optDouble("limiterCeilingDbfs", -0.3).toFloat(),
            dither = dither,
        )
    }.getOrDefault(DspConfig())

    private fun saveCustomPresets(presets: List<EqPreset>) {
        val arr = JSONArray()
        presets.forEach { p ->
            arr.put(
                JSONObject(
                    PresetImporter.exportFacJson(
                        p.name,
                        DspConfig(manualPreampDb = p.preampDb, bands = p.bands, crossfeed = p.crossfeed),
                    )
                ).put("sourceFormat", p.sourceFormat)
            )
        }
        prefs.edit().putString(KEY_CUSTOM_PRESETS, arr.toString()).apply()
    }

    private fun decodeCustomPresets(json: String): List<EqPreset> = runCatching {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                PresetImporter.parseFacJson(obj.toString())?.let { parsed ->
                    add(parsed.copy(sourceFormat = obj.optString("sourceFormat", parsed.sourceFormat)))
                }
            }
        }
    }.getOrDefault(emptyList())

    companion object {
        private const val PREFS_NAME = "acoustiq_dsp_prefs"
        private const val KEY_RG_MODE = "replay_gain_mode"
        private const val KEY_RG_PREAMP = "replay_gain_preamp_db"
        private const val KEY_ALLOW_BIT_PERFECT_DSP = "allow_dsp_bit_perfect"
        private const val KEY_CUSTOM_PRESETS = "custom_presets_json"

        private fun profileKey(route: DspRouteKey): String = "profile_${route.name.lowercase()}"
        private fun presetNameKey(route: DspRouteKey): String = "preset_name_${route.name.lowercase()}"
    }
}
