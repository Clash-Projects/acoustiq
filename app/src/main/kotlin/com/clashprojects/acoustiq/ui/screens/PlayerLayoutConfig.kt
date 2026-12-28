package com.clashprojects.acoustiq.ui.screens

import android.content.Context
import androidx.compose.runtime.Immutable

enum class PlayerArtworkStyle(val label: String) {
    ROUNDED("Boxed"),
    FULL_BLEED("Full Art"),
    COMPACT("Compact"),
}

enum class PlayerFullBleedFade(val label: String) {
    SOFT_DARK("Soft dark"),
    COVER_TINT("Cover tint"),
    STRONG("Strong"),
    NONE("None"),
}

enum class PlayerTitleAlign(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right"),
}

enum class PlayerZoneAlign(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right"),
}

enum class PlayerQuickAction(val label: String) {
    HEART("Heart"),
    LYRICS("Lyrics"),
    QUEUE("Queue"),
    OUTPUT("Output"),
    SIGNAL("Signal"),
    SLEEP("Sleep"),
    SHUFFLE("Shuffle"),
    REPEAT("Repeat"),
    NONE("Empty"),
}

enum class PlayerBadgePlacement(val label: String) {
    ABOVE_SEEKBAR("Seekbar"),
    INLINE("Title"),
    UNDER_HEADER("Header"),
    HIDDEN("Off"),
}

enum class PlayerBadgeStyle(val label: String) {
    SPEC_PILL("Classic"),
    COMPACT_PILL("Short"),
    PLAIN_TEXT("Text only"),
    MINIMAL_DOT("Dot & rate"),
}

enum class PlayerSeekbarStyle(val label: String) {
    SLIM("Thin"),
    TICK("Classic"),
    THICK("Thick"),
}

enum class PlayerTimeMode(val label: String) {
    TOTAL("Total"),
    REMAINING("Remaining"),
    HIDDEN("Off"),
}

enum class PlayerPlayStyle(val label: String) {
    FILLED("Plain"),
    CIRCLE("Circle"),
    OUTLINE("Outline"),
    BOX("Box"),
}

enum class PlayerTransportLayout(val label: String) {
    THREE("3 buttons"),
    FIVE("5 buttons"),
    SKIP_10("10s skips"),
}

enum class PlayerBottomBarStyle(val label: String) {
    FLOATING_PILL("Pills"),
    CONNECTED("Connected"),
    BARE("Icons only"),
    HIDDEN("Off"),
}

enum class PlayerZone(val label: String) {
    ARTWORK("Artwork"),
    TITLE("Title"),
    ACTIONS("Quick icons"),
    BADGE("Quality badge"),
    SEEKBAR("Seekbar"),
    TIMESTAMPS("Timestamps"),
    TRANSPORT("Play controls"),
    BOTTOM("Bottom bar"),
}

enum class PlayerPreset(val label: String) {
    BALANCED("Default"),
    POSTER("Full Art"),
    STUDIO("Compact"),
    CUSTOM("Custom"),
}

@Immutable
data class SavedPlayerPreset(
    val id: String,
    val name: String,
    val config: PlayerLayoutConfig,
)

@Immutable
data class PlayerLayoutConfig(
    val preset: PlayerPreset = PlayerPreset.BALANCED,
    val artworkStyle: PlayerArtworkStyle = PlayerArtworkStyle.ROUNDED,
    val titleAlign: PlayerTitleAlign = PlayerTitleAlign.LEFT,
    val showAlbum: Boolean = true,
    val actionSlot1: PlayerQuickAction = PlayerQuickAction.HEART,
    val actionSlot2: PlayerQuickAction = PlayerQuickAction.LYRICS,
    val badgePlacement: PlayerBadgePlacement = PlayerBadgePlacement.ABOVE_SEEKBAR,
    val badgeStyle: PlayerBadgeStyle = PlayerBadgeStyle.SPEC_PILL,
    val seekbarStyle: PlayerSeekbarStyle = PlayerSeekbarStyle.TICK,
    val timeMode: PlayerTimeMode = PlayerTimeMode.TOTAL,
    val playStyle: PlayerPlayStyle = PlayerPlayStyle.FILLED,
    val transportLayout: PlayerTransportLayout = PlayerTransportLayout.THREE,
    val bottomBarStyle: PlayerBottomBarStyle = PlayerBottomBarStyle.FLOATING_PILL,
    val showOutputLabel: Boolean = true,
    val outputLabelAbove: Boolean = false,
    val fullBleedFade: PlayerFullBleedFade = PlayerFullBleedFade.SOFT_DARK,
    val fullBleedFadeStrength: Float = 0.55f,
    val artworkSizeScale: Float = 1.0f,
    val artworkCornerDp: Int = 24,
    val rowSpacingDp: Int = 10,
    val seekbarTimeGapDp: Int = 0,
    val badgeAlign: PlayerZoneAlign = PlayerZoneAlign.CENTER,
    val actionsAlign: PlayerZoneAlign = PlayerZoneAlign.CENTER,
    val actionsWithTitle: Boolean = true,
    val order: List<PlayerZone> = DEFAULT_ORDER,
) {
    fun asCustom(): PlayerLayoutConfig = copy(preset = PlayerPreset.CUSTOM)

    fun sameLayoutAs(other: PlayerLayoutConfig): Boolean = copy(preset = PlayerPreset.CUSTOM) == other.copy(preset = PlayerPreset.CUSTOM)

    companion object {
        const val MAX_SAVED_PRESETS: Int = 5

        val DEFAULT_ORDER: List<PlayerZone> = listOf(
            PlayerZone.TITLE,
            PlayerZone.ACTIONS,
            PlayerZone.BADGE,
            PlayerZone.SEEKBAR,
            PlayerZone.TIMESTAMPS,
            PlayerZone.TRANSPORT,
            PlayerZone.BOTTOM,
        )

        val Balanced = PlayerLayoutConfig()

        val Poster = PlayerLayoutConfig(
            preset = PlayerPreset.POSTER,
            artworkStyle = PlayerArtworkStyle.FULL_BLEED,
            titleAlign = PlayerTitleAlign.LEFT,
            showAlbum = true,
            actionSlot1 = PlayerQuickAction.HEART,
            actionSlot2 = PlayerQuickAction.LYRICS,
            badgePlacement = PlayerBadgePlacement.INLINE,
            badgeStyle = PlayerBadgeStyle.COMPACT_PILL,
            seekbarStyle = PlayerSeekbarStyle.THICK,
            timeMode = PlayerTimeMode.REMAINING,
            playStyle = PlayerPlayStyle.FILLED,
            transportLayout = PlayerTransportLayout.THREE,
            bottomBarStyle = PlayerBottomBarStyle.BARE,
            showOutputLabel = false,
            order = listOf(
                PlayerZone.TITLE,
                PlayerZone.ACTIONS,
                PlayerZone.SEEKBAR,
                PlayerZone.TIMESTAMPS,
                PlayerZone.TRANSPORT,
                PlayerZone.BOTTOM,
                PlayerZone.BADGE,
            ),
        )

        val Studio = PlayerLayoutConfig(
            preset = PlayerPreset.STUDIO,
            artworkStyle = PlayerArtworkStyle.COMPACT,
            titleAlign = PlayerTitleAlign.CENTER,
            showAlbum = false,
            actionSlot1 = PlayerQuickAction.HEART,
            actionSlot2 = PlayerQuickAction.SIGNAL,
            badgePlacement = PlayerBadgePlacement.UNDER_HEADER,
            badgeStyle = PlayerBadgeStyle.PLAIN_TEXT,
            seekbarStyle = PlayerSeekbarStyle.SLIM,
            timeMode = PlayerTimeMode.TOTAL,
            playStyle = PlayerPlayStyle.CIRCLE,
            transportLayout = PlayerTransportLayout.FIVE,
            bottomBarStyle = PlayerBottomBarStyle.HIDDEN,
            showOutputLabel = false,
            order = listOf(
                PlayerZone.TITLE,
                PlayerZone.ACTIONS,
                PlayerZone.SEEKBAR,
                PlayerZone.TIMESTAMPS,
                PlayerZone.TRANSPORT,
                PlayerZone.BOTTOM,
                PlayerZone.BADGE,
            ),
        )

        fun forPreset(preset: PlayerPreset): PlayerLayoutConfig = when (preset) {
            PlayerPreset.BALANCED, PlayerPreset.CUSTOM -> Balanced
            PlayerPreset.POSTER -> Poster
            PlayerPreset.STUDIO -> Studio
        }

        /** Returns the slot currently holding [action], preventing duplicate controls. */
        fun controlLocation(
            action: PlayerQuickAction,
            config: PlayerLayoutConfig,
            ignoreSlot: Int? = null,
        ): String? {
            if (action == PlayerQuickAction.NONE) return null
            if (ignoreSlot != 1 && config.actionSlot1 == action) return "Quick Icon 1"
            if (ignoreSlot != 2 && config.actionSlot2 == action) return "Quick Icon 2"
            if (config.transportLayout == PlayerTransportLayout.FIVE &&
                (action == PlayerQuickAction.SHUFFLE || action == PlayerQuickAction.REPEAT)
            ) {
                return "Transport row"
            }
            if (config.bottomBarStyle != PlayerBottomBarStyle.HIDDEN &&
                action in BOTTOM_BAR_ACTIONS
            ) {
                return "Bottom Bar"
            }
            return null
        }

        fun hasFiveButtonConflict(config: PlayerLayoutConfig): Boolean =
            config.bottomBarStyle != PlayerBottomBarStyle.HIDDEN ||
                config.actionSlot1 == PlayerQuickAction.SHUFFLE ||
                config.actionSlot1 == PlayerQuickAction.REPEAT ||
                config.actionSlot2 == PlayerQuickAction.SHUFFLE ||
                config.actionSlot2 == PlayerQuickAction.REPEAT

        fun hasBottomBarConflict(config: PlayerLayoutConfig): Boolean =
            config.transportLayout == PlayerTransportLayout.FIVE ||
                config.actionSlot1 in BOTTOM_BAR_ACTIONS ||
                config.actionSlot2 in BOTTOM_BAR_ACTIONS

        fun moveZone(
            order: List<PlayerZone>,
            zone: PlayerZone,
            direction: Int,
        ): List<PlayerZone> {
            val idx = order.indexOf(zone)
            val next = idx + direction
            if (idx < 0 || next !in order.indices) return order
            val copy = order.toMutableList()
            val item = copy[idx]
            copy[idx] = copy[next]
            copy[next] = item
            return copy
        }

        /** Moves [zone] directly to [targetIndex] in one atomic reorder (used on drag release). */
        fun moveZoneToIndex(
            order: List<PlayerZone>,
            zone: PlayerZone,
            targetIndex: Int,
        ): List<PlayerZone> {
            val from = order.indexOf(zone)
            if (from < 0 || order.isEmpty()) return order
            val to = targetIndex.coerceIn(0, order.lastIndex)
            if (from == to) return order
            val copy = order.toMutableList()
            copy.removeAt(from)
            copy.add(to, zone)
            return copy
        }

        private val BOTTOM_BAR_ACTIONS = setOf(
            PlayerQuickAction.SHUFFLE,
            PlayerQuickAction.REPEAT,
            PlayerQuickAction.OUTPUT,
            PlayerQuickAction.QUEUE,
        )

        /** Keeps saved order valid and places newly introduced ACTIONS next to TITLE for old saves. */
        fun normalizeOrder(raw: List<PlayerZone>): List<PlayerZone> {
            val allowed = DEFAULT_ORDER.toSet()
            val unique = raw.filter { it in allowed }.distinct().toMutableList()
            val missing = DEFAULT_ORDER.filter { it !in unique }
            missing.forEach { zone ->
                if (zone == PlayerZone.ACTIONS) {
                    val titleIdx = unique.indexOf(PlayerZone.TITLE)
                    if (titleIdx >= 0) unique.add(titleIdx + 1, zone) else unique.add(0, zone)
                } else {
                    unique.add(zone)
                }
            }
            return unique
        }

        /** Lists zones currently hidden so Customize mode can offer one-tap restore without ghost rows. */
        fun hiddenZones(config: PlayerLayoutConfig): List<PlayerZone> = buildList {
            if (config.badgePlacement == PlayerBadgePlacement.HIDDEN) add(PlayerZone.BADGE)
            if (config.timeMode == PlayerTimeMode.HIDDEN) add(PlayerZone.TIMESTAMPS)
            if (config.bottomBarStyle == PlayerBottomBarStyle.HIDDEN) add(PlayerZone.BOTTOM)
        }

        /** Returns a short reason if [config] already matches a built-in or saved preset, or null if unique. */
        fun duplicatePresetReason(
            config: PlayerLayoutConfig,
            savedPresets: List<SavedPlayerPreset>,
        ): String? {
            val builtIns = listOf(
                PlayerPreset.BALANCED to Balanced,
                PlayerPreset.POSTER to Poster,
                PlayerPreset.STUDIO to Studio,
            )
            builtIns.firstOrNull { (_, cfg) -> config.sameLayoutAs(cfg) }?.let { (preset, _) ->
                return "Same as ${preset.label}"
            }
            savedPresets.firstOrNull { config.sameLayoutAs(it.config) }?.let { match ->
                return "Already saved as \"${match.name}\""
            }
            return null
        }

        /** Restores a hidden zone to its sensible default state without duplicating controls. */
        fun restoreZone(config: PlayerLayoutConfig, zone: PlayerZone): PlayerLayoutConfig = when (zone) {
            PlayerZone.BADGE -> config.copy(badgePlacement = PlayerBadgePlacement.ABOVE_SEEKBAR).asCustom()
            PlayerZone.TIMESTAMPS -> config.copy(timeMode = PlayerTimeMode.TOTAL).asCustom()
            PlayerZone.BOTTOM -> if (hasBottomBarConflict(config)) {
                config
            } else {
                config.copy(bottomBarStyle = PlayerBottomBarStyle.FLOATING_PILL).asCustom()
            }
            else -> config
        }
    }
}

object PlayerLayoutPreferences {
    private const val PREFS_NAME = "acoustiq_player_layout"
    private const val KEY_PRESET = "preset"
    private const val KEY_ARTWORK = "artwork"
    private const val KEY_TITLE_ALIGN = "title_align"
    private const val KEY_SHOW_ALBUM = "show_album"
    private const val KEY_ACTION_1 = "action_1"
    private const val KEY_ACTION_2 = "action_2"
    private const val KEY_BADGE_PLACE = "badge_place"
    private const val KEY_BADGE_STYLE = "badge_style"
    private const val KEY_SEEKBAR = "seekbar"
    private const val KEY_TIME_MODE = "time_mode"
    private const val KEY_PLAY_STYLE = "play_style"
    private const val KEY_TRANSPORT = "transport"
    private const val KEY_BOTTOM_BAR = "bottom_bar"
    private const val KEY_OUTPUT_LABEL = "output_label"
    private const val KEY_OUTPUT_LABEL_ABOVE = "output_label_above"
    private const val KEY_FADE_STYLE = "fade_style"
    private const val KEY_FADE_STRENGTH = "fade_strength"
    private const val KEY_ART_SCALE = "art_scale"
    private const val KEY_ART_CORNER = "art_corner"
    private const val KEY_ROW_SPACING = "row_spacing"
    private const val KEY_TIMER_GAP = "timer_gap"
    private const val KEY_BADGE_ALIGN = "badge_align"
    private const val KEY_ACTIONS_ALIGN = "actions_align"
    private const val KEY_ACTIONS_WITH_TITLE = "actions_with_title"
    private const val KEY_ORDER = "order"
    private const val KEY_SAVED_PRESETS = "saved_presets"
    private const val KEY_ACTIVE_PRESET_ID = "active_saved_preset_id"

    fun load(context: Context): PlayerLayoutConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.contains(KEY_PRESET)) return PlayerLayoutConfig.Balanced

        val rawOrder = prefs.getString(KEY_ORDER, null)
            ?.split(',')
            ?.mapNotNull { name -> PlayerZone.entries.firstOrNull { it.name == name } }
            ?: PlayerLayoutConfig.DEFAULT_ORDER

        return PlayerLayoutConfig(
            preset = enumOr(prefs.getString(KEY_PRESET, null), PlayerPreset.BALANCED),
            artworkStyle = enumOr(prefs.getString(KEY_ARTWORK, null), PlayerArtworkStyle.ROUNDED),
            titleAlign = enumOr(prefs.getString(KEY_TITLE_ALIGN, null), PlayerTitleAlign.LEFT),
            showAlbum = prefs.getBoolean(KEY_SHOW_ALBUM, true),
            actionSlot1 = enumOr(prefs.getString(KEY_ACTION_1, null), PlayerQuickAction.HEART),
            actionSlot2 = enumOr(prefs.getString(KEY_ACTION_2, null), PlayerQuickAction.LYRICS),
            badgePlacement = enumOr(prefs.getString(KEY_BADGE_PLACE, null), PlayerBadgePlacement.ABOVE_SEEKBAR),
            badgeStyle = enumOr(prefs.getString(KEY_BADGE_STYLE, null), PlayerBadgeStyle.SPEC_PILL),
            seekbarStyle = enumOr(prefs.getString(KEY_SEEKBAR, null), PlayerSeekbarStyle.TICK),
            timeMode = enumOr(prefs.getString(KEY_TIME_MODE, null), PlayerTimeMode.TOTAL),
            playStyle = enumOr(prefs.getString(KEY_PLAY_STYLE, null), PlayerPlayStyle.FILLED),
            transportLayout = enumOr(prefs.getString(KEY_TRANSPORT, null), PlayerTransportLayout.THREE),
            bottomBarStyle = enumOr(prefs.getString(KEY_BOTTOM_BAR, null), PlayerBottomBarStyle.FLOATING_PILL),
            showOutputLabel = prefs.getBoolean(KEY_OUTPUT_LABEL, true),
            outputLabelAbove = prefs.getBoolean(KEY_OUTPUT_LABEL_ABOVE, false),
            fullBleedFade = enumOr(prefs.getString(KEY_FADE_STYLE, null), PlayerFullBleedFade.SOFT_DARK),
            fullBleedFadeStrength = prefs.getFloat(KEY_FADE_STRENGTH, 0.55f).coerceIn(0.15f, 1.0f),
            artworkSizeScale = prefs.getFloat(KEY_ART_SCALE, 1.0f).coerceIn(0.80f, 1.10f),
            artworkCornerDp = prefs.getInt(KEY_ART_CORNER, 24).coerceIn(0, 36),
            rowSpacingDp = prefs.getInt(KEY_ROW_SPACING, 10).coerceIn(4, 18),
            seekbarTimeGapDp = prefs.getInt(KEY_TIMER_GAP, 0).coerceIn(0, 14),
            badgeAlign = enumOr(prefs.getString(KEY_BADGE_ALIGN, null), PlayerZoneAlign.CENTER),
            actionsAlign = enumOr(prefs.getString(KEY_ACTIONS_ALIGN, null), PlayerZoneAlign.CENTER),
            actionsWithTitle = prefs.getBoolean(KEY_ACTIONS_WITH_TITLE, true),
            order = PlayerLayoutConfig.normalizeOrder(rawOrder),
        )
    }

    fun save(context: Context, config: PlayerLayoutConfig) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_PRESET, config.preset.name)
            .putString(KEY_ARTWORK, config.artworkStyle.name)
            .putString(KEY_TITLE_ALIGN, config.titleAlign.name)
            .putBoolean(KEY_SHOW_ALBUM, config.showAlbum)
            .putString(KEY_ACTION_1, config.actionSlot1.name)
            .putString(KEY_ACTION_2, config.actionSlot2.name)
            .putString(KEY_BADGE_PLACE, config.badgePlacement.name)
            .putString(KEY_BADGE_STYLE, config.badgeStyle.name)
            .putString(KEY_SEEKBAR, config.seekbarStyle.name)
            .putString(KEY_TIME_MODE, config.timeMode.name)
            .putString(KEY_PLAY_STYLE, config.playStyle.name)
            .putString(KEY_TRANSPORT, config.transportLayout.name)
            .putString(KEY_BOTTOM_BAR, config.bottomBarStyle.name)
            .putBoolean(KEY_OUTPUT_LABEL, config.showOutputLabel)
            .putBoolean(KEY_OUTPUT_LABEL_ABOVE, config.outputLabelAbove)
            .putString(KEY_FADE_STYLE, config.fullBleedFade.name)
            .putFloat(KEY_FADE_STRENGTH, config.fullBleedFadeStrength.coerceIn(0.15f, 1.0f))
            .putFloat(KEY_ART_SCALE, config.artworkSizeScale.coerceIn(0.80f, 1.10f))
            .putInt(KEY_ART_CORNER, config.artworkCornerDp.coerceIn(0, 36))
            .putInt(KEY_ROW_SPACING, config.rowSpacingDp.coerceIn(4, 18))
            .putInt(KEY_TIMER_GAP, config.seekbarTimeGapDp.coerceIn(0, 14))
            .putString(KEY_BADGE_ALIGN, config.badgeAlign.name)
            .putString(KEY_ACTIONS_ALIGN, config.actionsAlign.name)
            .putBoolean(KEY_ACTIONS_WITH_TITLE, config.actionsWithTitle)
            .putString(KEY_ORDER, config.order.joinToString(",") { it.name })
            .apply()
    }

    fun loadActiveSavedPresetId(context: Context): String? =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ACTIVE_PRESET_ID, null)
            ?.takeIf { it.isNotBlank() }

    fun setActiveSavedPresetId(context: Context, id: String?) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .apply {
                if (id.isNullOrBlank()) remove(KEY_ACTIVE_PRESET_ID) else putString(KEY_ACTIVE_PRESET_ID, id)
            }
            .apply()
    }

    fun loadSavedPresets(context: Context): List<SavedPlayerPreset> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SAVED_PRESETS, null)
            ?: return emptyList()
        return decodeSavedPresets(raw)
    }

    fun savePreset(
        context: Context,
        name: String,
        config: PlayerLayoutConfig,
    ): List<SavedPlayerPreset> {
        val cleanName = name.trim().take(24)
        val existing = loadSavedPresets(context)
        if (cleanName.isEmpty() || existing.size >= PlayerLayoutConfig.MAX_SAVED_PRESETS) {
            return existing
        }
        if (existing.any { it.name.equals(cleanName, ignoreCase = true) }) {
            return existing
        }
        if (PlayerLayoutConfig.duplicatePresetReason(config, existing) != null) {
            return existing
        }
        val newId = "preset_${System.currentTimeMillis()}_${existing.size}"
        val next = existing + SavedPlayerPreset(
            id = newId,
            name = cleanName,
            config = config.asCustom(),
        )
        persistSavedPresets(context, next)
        setActiveSavedPresetId(context, newId)
        return next
    }

    fun deletePreset(context: Context, id: String): List<SavedPlayerPreset> {
        val next = loadSavedPresets(context).filterNot { it.id == id }
        persistSavedPresets(context, next)
        if (loadActiveSavedPresetId(context) == id) {
            setActiveSavedPresetId(context, null)
        }
        return next
    }

    private fun persistSavedPresets(context: Context, presets: List<SavedPlayerPreset>) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SAVED_PRESETS, encodeSavedPresets(presets))
            .apply()
    }

    internal fun encodeSavedPresets(presets: List<SavedPlayerPreset>): String =
        presets.take(PlayerLayoutConfig.MAX_SAVED_PRESETS).joinToString("\n") { p ->
            val c = p.config
            listOf(
                escapeField(p.id),
                escapeField(p.name),
                c.artworkStyle.name,
                c.titleAlign.name,
                c.showAlbum.toString(),
                c.actionSlot1.name,
                c.actionSlot2.name,
                c.badgePlacement.name,
                c.badgeStyle.name,
                c.seekbarStyle.name,
                c.timeMode.name,
                c.playStyle.name,
                c.transportLayout.name,
                c.bottomBarStyle.name,
                c.showOutputLabel.toString(),
                c.order.joinToString(",") { it.name },
                c.fullBleedFade.name,
                c.fullBleedFadeStrength.toString(),
                c.artworkSizeScale.toString(),
                c.artworkCornerDp.toString(),
                c.rowSpacingDp.toString(),
                c.seekbarTimeGapDp.toString(),
                c.badgeAlign.name,
                c.actionsAlign.name,
                c.actionsWithTitle.toString(),
                c.outputLabelAbove.toString(),
            ).joinToString("|")
        }

    internal fun decodeSavedPresets(raw: String): List<SavedPlayerPreset> {
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence()
            .mapNotNull { line ->
                val parts = splitEscaped(line, '|')
                if (parts.size < 16) return@mapNotNull null
                val id = parts[0].trim()
                val name = parts[1].trim()
                if (id.isEmpty() || name.isEmpty()) return@mapNotNull null
                val rawOrder = parts[15]
                    .split(',')
                    .mapNotNull { token -> PlayerZone.entries.firstOrNull { it.name == token } }
                SavedPlayerPreset(
                    id = id,
                    name = name,
                    config = PlayerLayoutConfig(
                        preset = PlayerPreset.CUSTOM,
                        artworkStyle = enumOr(parts[2], PlayerArtworkStyle.ROUNDED),
                        titleAlign = enumOr(parts[3], PlayerTitleAlign.LEFT),
                        showAlbum = parts[4].toBooleanStrictOrNull() ?: true,
                        actionSlot1 = enumOr(parts[5], PlayerQuickAction.HEART),
                        actionSlot2 = enumOr(parts[6], PlayerQuickAction.LYRICS),
                        badgePlacement = enumOr(parts[7], PlayerBadgePlacement.ABOVE_SEEKBAR),
                        badgeStyle = enumOr(parts[8], PlayerBadgeStyle.SPEC_PILL),
                        seekbarStyle = enumOr(parts[9], PlayerSeekbarStyle.TICK),
                        timeMode = enumOr(parts[10], PlayerTimeMode.TOTAL),
                        playStyle = enumOr(parts[11], PlayerPlayStyle.FILLED),
                        transportLayout = enumOr(parts[12], PlayerTransportLayout.THREE),
                        bottomBarStyle = enumOr(parts[13], PlayerBottomBarStyle.FLOATING_PILL),
                        showOutputLabel = parts[14].toBooleanStrictOrNull() ?: true,
                        fullBleedFade = enumOr(parts.getOrNull(16), PlayerFullBleedFade.SOFT_DARK),
                        fullBleedFadeStrength = parts.getOrNull(17)?.toFloatOrNull()?.coerceIn(0.15f, 1.0f) ?: 0.55f,
                        artworkSizeScale = parts.getOrNull(18)?.toFloatOrNull()?.coerceIn(0.80f, 1.10f) ?: 1.0f,
                        artworkCornerDp = parts.getOrNull(19)?.toIntOrNull()?.coerceIn(0, 36) ?: 24,
                        rowSpacingDp = parts.getOrNull(20)?.toIntOrNull()?.coerceIn(4, 18) ?: 10,
                        seekbarTimeGapDp = parts.getOrNull(21)?.toIntOrNull()?.coerceIn(0, 14) ?: 0,
                        badgeAlign = enumOr(parts.getOrNull(22), PlayerZoneAlign.CENTER),
                        actionsAlign = enumOr(parts.getOrNull(23), PlayerZoneAlign.CENTER),
                        actionsWithTitle = parts.getOrNull(24)?.toBooleanStrictOrNull() ?: true,
                        outputLabelAbove = parts.getOrNull(25)?.toBooleanStrictOrNull() ?: false,
                        order = PlayerLayoutConfig.normalizeOrder(rawOrder),
                    ),
                )
            }
            .take(PlayerLayoutConfig.MAX_SAVED_PRESETS)
            .toList()
    }

    private fun escapeField(value: String): String = buildString(value.length) {
        value.forEach { ch ->
            when (ch) {
                '\\' -> append("\\\\")
                '|' -> append("\\p")
                '\n' -> append("\\n")
                '\r' -> Unit
                else -> append(ch)
            }
        }
    }

    private fun splitEscaped(input: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var escaping = false
        for (ch in input) {
            if (escaping) {
                when (ch) {
                    '\\' -> current.append('\\')
                    'p' -> current.append('|')
                    'n' -> current.append('\n')
                    else -> current.append(ch)
                }
                escaping = false
            } else if (ch == '\\') {
                escaping = true
            } else if (ch == delimiter) {
                result.add(current.toString())
                current.setLength(0)
            } else {
                current.append(ch)
            }
        }
        result.add(current.toString())
        return result
    }

    private inline fun <reified T : Enum<T>> enumOr(name: String?, fallback: T): T =
        name?.let { value -> runCatching { enumValueOf<T>(value) }.getOrNull() } ?: fallback
}
