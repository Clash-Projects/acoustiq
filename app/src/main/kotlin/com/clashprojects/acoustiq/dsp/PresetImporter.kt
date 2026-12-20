package com.clashprojects.acoustiq.dsp

import java.util.Locale
import kotlin.math.abs

data class EqPreset(
    val name: String,
    val preampDb: Float = 0f,
    val bands: List<EqBand>,
    val crossfeed: CrossfeedMode = CrossfeedMode.OFF,
    val sourceFormat: String = "Built-in",
)

/**
 * Parser & serializer for AutoEQ / Equalizer APO (.txt) files,
 * portable AcoustiQ / .fac preset files, and built-in presets.
 */
object PresetImporter {

    private val PREAMP_REGEX = Regex("(?i)^\\s*Preamp\\s*:\\s*([+\\-]?[0-9]+(?:[.,][0-9]+)?)\\s*dB")
    private val FILTER_REGEX = Regex(
        "(?i)^\\s*Filter\\s+\\d+\\s*:\\s*(ON|OFF)\\s+([A-Z0-9]+)\\s+Fc\\s+([0-9]+(?:[.,][0-9]+)?)\\s*Hz" +
            "(?:\\s+Gain\\s+([+\\-]?[0-9]+(?:[.,][0-9]+)?)\\s*dB)?" +
            "(?:\\s+Q\\s+([0-9]+(?:[.,][0-9]+)?))?"
    )

    val builtInPresets: List<EqPreset> = listOf(
        EqPreset(
            name = "Flat",
            bands = DspConfig.defaultIsoBands(),
        ),
        EqPreset(
            name = "Warm",
            bands = makeIsoPreset(floatArrayOf(2.5f, 2.0f, 1.0f, 0.5f, 0f, -0.5f, -1.0f, -1.0f, -0.5f, -1.0f)),
        ),
        EqPreset(
            name = "Bright",
            bands = makeIsoPreset(floatArrayOf(-1.0f, -0.5f, 0f, 0f, 0.5f, 1.0f, 1.5f, 2.5f, 3.0f, 2.5f)),
        ),
        EqPreset(
            name = "Bass Lift",
            bands = makeIsoPreset(floatArrayOf(4.5f, 4.0f, 2.5f, 1.0f, 0f, 0f, 0f, 0f, 0f, 0f)),
        ),
        EqPreset(
            name = "Vocal",
            bands = makeIsoPreset(floatArrayOf(-1.5f, -1.0f, -0.5f, 0.5f, 1.5f, 2.5f, 3.0f, 2.0f, 0.5f, -0.5f)),
        ),
        EqPreset(
            name = "Late Night",
            bands = makeIsoPreset(floatArrayOf(3.0f, 2.5f, 1.0f, 0f, -0.5f, 0f, 0.5f, 1.5f, 2.0f, 1.5f)),
        ),
    )

    private fun makeIsoPreset(gains: FloatArray): List<EqBand> =
        DspConfig.defaultIsoBands().mapIndexed { idx, band ->
            band.copy(gainDb = gains.getOrElse(idx) { 0f })
        }

    /** Auto-detects AutoEQ (.txt) vs .fac preset text and imports up to 10 active bands. */
    fun importText(rawText: String, fallbackName: String = "Imported Preset"): EqPreset? {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return null
        return if (trimmed.startsWith("{")) {
            parseFacJson(trimmed, fallbackName)
        } else {
            parseAutoEq(trimmed, fallbackName) ?: parseFacKeyValue(trimmed, fallbackName)
        }
    }

    fun parseAutoEq(text: String, name: String = "AutoEQ Preset"): EqPreset? {
        var preampDb = 0f
        val parsedBands = mutableListOf<EqBand>()

        text.lineSequence().forEach { line ->
            val clean = line.substringBefore('#').trim()
            if (clean.isEmpty()) return@forEach

            PREAMP_REGEX.find(clean)?.let { m ->
                preampDb = m.groupValues[1].replace(',', '.').toFloatOrNull()?.coerceIn(-24f, 12f) ?: 0f
                return@forEach
            }

            FILTER_REGEX.find(clean)?.let { m ->
                val enabled = m.groupValues[1].equals("ON", ignoreCase = true)
                val typeCode = m.groupValues[2].uppercase()
                val freq = m.groupValues[3].replace(',', '.').toFloatOrNull() ?: return@forEach
                val gain = m.groupValues.getOrNull(4)?.replace(',', '.')?.toFloatOrNull() ?: 0f
                val q = m.groupValues.getOrNull(5)?.replace(',', '.')?.toFloatOrNull() ?: 1.414f
                val filterType = when {
                    typeCode.startsWith("LS") -> EqFilterType.LOW_SHELF
                    typeCode.startsWith("HS") -> EqFilterType.HIGH_SHELF
                    typeCode.startsWith("LP") -> EqFilterType.LOW_PASS
                    typeCode.startsWith("HP") -> EqFilterType.HIGH_PASS
                    else -> EqFilterType.PEAKING
                }
                parsedBands.add(
                    EqBand(
                        freqHz = freq,
                        gainDb = gain,
                        q = q,
                        type = filterType,
                        enabled = enabled,
                    ).clamped()
                )
            }
        }

        if (parsedBands.isEmpty()) return null
        val selected = limitToMaxBands(parsedBands, DspConfig.MAX_EQ_BANDS)
        return EqPreset(
            name = name.ifBlank { "AutoEQ Preset" },
            preampDb = preampDb,
            bands = selected,
            sourceFormat = "AutoEQ",
        )
    }

    fun parseFacJson(jsonText: String, fallbackName: String = "FAC Preset"): EqPreset? {
        return runCatching {
            val name = extractJsonString(jsonText, "name")?.ifBlank { fallbackName } ?: fallbackName
            val preamp = (extractJsonNumber(jsonText, "preampDb")
                ?: extractJsonNumber(jsonText, "preamp")
                ?: 0.0).toFloat().coerceIn(-24f, 12f)
            val crossName = extractJsonString(jsonText, "crossfeed") ?: CrossfeedMode.OFF.name
            val crossfeed = CrossfeedMode.entries.firstOrNull {
                it.name.equals(crossName, ignoreCase = true) || it.label.equals(crossName, ignoreCase = true)
            } ?: CrossfeedMode.OFF

            val bandsBlock = Regex(""""bands"\s*:\s*\[(.*)]""", setOf(RegexOption.DOT_MATCHES_ALL))
                .find(jsonText)?.groupValues?.getOrNull(1) ?: return null
            val bandObjRegex = Regex("""\{([^{}]*)}""")
            val bands = mutableListOf<EqBand>()
            bandObjRegex.findAll(bandsBlock).forEach { match ->
                val obj = match.groupValues[1]
                val typeRaw = extractJsonString(obj, "type") ?: EqFilterType.PEAKING.name
                val type = EqFilterType.entries.firstOrNull {
                    it.name.equals(typeRaw, ignoreCase = true) || it.label.equals(typeRaw, ignoreCase = true)
                } ?: EqFilterType.PEAKING
                val freq = (extractJsonNumber(obj, "freqHz") ?: extractJsonNumber(obj, "freq") ?: 1000.0).toFloat()
                val gain = (extractJsonNumber(obj, "gainDb") ?: extractJsonNumber(obj, "gain") ?: 0.0).toFloat()
                val q = (extractJsonNumber(obj, "q") ?: 1.414).toFloat()
                val enabled = extractJsonBool(obj, "enabled") ?: true
                bands.add(
                    EqBand(
                        freqHz = freq,
                        gainDb = gain,
                        q = q,
                        type = type,
                        enabled = enabled,
                    ).clamped()
                )
            }
            if (bands.isEmpty()) return null
            EqPreset(
                name = name,
                preampDb = preamp,
                bands = limitToMaxBands(bands, DspConfig.MAX_EQ_BANDS),
                crossfeed = crossfeed,
                sourceFormat = "FAC",
            )
        }.getOrNull()
    }

    private fun extractJsonString(src: String, key: String): String? =
        Regex(""""$key"\s*:\s*"((?:\\.|[^"\\])*)"""")
            .find(src)?.groupValues?.getOrNull(1)
            ?.replace("\\\"", "\"")
            ?.replace("\\\\", "\\")

    private fun extractJsonNumber(src: String, key: String): Double? =
        Regex(""""$key"\s*:\s*([+\-]?[0-9]+(?:\.[0-9]+)?(?:[eE][+\-]?[0-9]+)?)""")
            .find(src)?.groupValues?.getOrNull(1)?.toDoubleOrNull()

    private fun extractJsonBool(src: String, key: String): Boolean? =
        Regex(""""$key"\s*:\s*(true|false)""")
            .find(src)?.groupValues?.getOrNull(1)?.equals("true", ignoreCase = true)

    private fun escapeJson(value: String): String =
        value.replace("\\", "\\\\").replace("\"", "\\\"")

    private fun parseFacKeyValue(text: String, fallbackName: String): EqPreset? {
        var name = fallbackName
        var preamp = 0f
        val bands = mutableListOf<EqBand>()

        text.lineSequence().forEach { line ->
            val clean = line.trim()
            if (clean.isEmpty() || clean.startsWith("#")) return@forEach
            val eqIdx = clean.indexOf('=')
            if (eqIdx <= 0) return@forEach
            val key = clean.substring(0, eqIdx).trim().lowercase()
            val value = clean.substring(eqIdx + 1).trim()
            when {
                key == "name" -> if (value.isNotBlank()) name = value
                key == "preamp" -> preamp = value.toFloatOrNull()?.coerceIn(-24f, 12f) ?: 0f
                key.startsWith("band") -> {
                    val parts = value.split(',').map { it.trim() }
                    val freq = parts.getOrNull(0)?.toFloatOrNull() ?: return@forEach
                    val gain = parts.getOrNull(1)?.toFloatOrNull() ?: 0f
                    val q = parts.getOrNull(2)?.toFloatOrNull() ?: 1.414f
                    val type = parts.getOrNull(3)?.let { raw ->
                        EqFilterType.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
                    } ?: EqFilterType.PEAKING
                    bands.add(EqBand(freqHz = freq, gainDb = gain, q = q, type = type, enabled = true).clamped())
                }
            }
        }
        if (bands.isEmpty()) return null
        return EqPreset(
            name = name,
            preampDb = preamp,
            bands = limitToMaxBands(bands, DspConfig.MAX_EQ_BANDS),
            sourceFormat = "FAC",
        )
    }

    fun exportFacJson(name: String, config: DspConfig): String {
        val safeName = escapeJson(name.ifBlank { "Custom" })
        val preampStr = String.format(Locale.US, "%.2f", config.manualPreampDb)
        val bands = config.bands.take(DspConfig.MAX_EQ_BANDS)
        return buildString {
            append("{\n")
            append("  \"name\": \"$safeName\",\n")
            append("  \"preampDb\": $preampStr,\n")
            append("  \"crossfeed\": \"${config.crossfeed.name}\",\n")
            append("  \"bands\": [\n")
            bands.forEachIndexed { idx, b ->
                val fStr = String.format(Locale.US, "%.2f", b.freqHz)
                val gStr = String.format(Locale.US, "%.2f", b.gainDb)
                val qStr = String.format(Locale.US, "%.3f", b.q)
                append("    {\"freqHz\": $fStr, \"gainDb\": $gStr, \"q\": $qStr, \"type\": \"${b.type.name}\", \"enabled\": ${b.enabled}}")
                if (idx != bands.lastIndex) append(",")
                append("\n")
            }
            append("  ]\n")
            append("}")
        }
    }

    /**
     * When an imported AutoEQ profile contains more than 10 filters, keeps the 10
     * most impactful active bands sorted by frequency so the strongest corrections survive.
     */
    private fun limitToMaxBands(bands: List<EqBand>, maxCount: Int): List<EqBand> {
        if (bands.size <= maxCount) return bands.sortedBy { it.freqHz }
        val chosen = bands
            .sortedByDescending { if (it.enabled) abs(it.gainDb) + 0.01f else -1f }
            .take(maxCount)
            .sortedBy { it.freqHz }
        return chosen
    }
}
