package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.ui.screens.PlayerArtworkStyle
import com.clashprojects.acoustiq.ui.screens.PlayerBadgePlacement
import com.clashprojects.acoustiq.ui.screens.PlayerBottomBarStyle
import com.clashprojects.acoustiq.ui.screens.PlayerFullBleedFade
import com.clashprojects.acoustiq.ui.screens.PlayerLayoutConfig
import com.clashprojects.acoustiq.ui.screens.PlayerLayoutPreferences
import com.clashprojects.acoustiq.ui.screens.PlayerPlayStyle
import com.clashprojects.acoustiq.ui.screens.PlayerPreset
import com.clashprojects.acoustiq.ui.screens.PlayerQuickAction
import com.clashprojects.acoustiq.ui.screens.PlayerTransportLayout
import com.clashprojects.acoustiq.ui.screens.PlayerZone
import com.clashprojects.acoustiq.ui.screens.PlayerZoneAlign
import com.clashprojects.acoustiq.ui.screens.SavedPlayerPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerLayoutConfigTest {
    @Test
    fun defaultUsesBareFilledPlayAndFloatingPill() {
        val balanced = PlayerLayoutConfig.Balanced
        assertEquals(PlayerPreset.BALANCED, balanced.preset)
        assertEquals(PlayerPlayStyle.FILLED, balanced.playStyle)
        assertEquals(PlayerBottomBarStyle.FLOATING_PILL, balanced.bottomBarStyle)
        assertEquals(PlayerBadgePlacement.ABOVE_SEEKBAR, balanced.badgePlacement)
    }

    @Test
    fun presetsHaveDistinctArtworkStylesAndNoDuplicateControls() {
        val poster = PlayerLayoutConfig.Poster
        val studio = PlayerLayoutConfig.Studio
        assertEquals(PlayerArtworkStyle.FULL_BLEED, poster.artworkStyle)
        assertEquals(PlayerArtworkStyle.COMPACT, studio.artworkStyle)
        assertEquals(PlayerTransportLayout.FIVE, studio.transportLayout)
        assertEquals(PlayerBottomBarStyle.HIDDEN, studio.bottomBarStyle)
        assertNull(PlayerLayoutConfig.controlLocation(studio.actionSlot1, studio, ignoreSlot = 1))
        assertNull(PlayerLayoutConfig.controlLocation(studio.actionSlot2, studio, ignoreSlot = 2))
    }

    @Test
    fun duplicateDetectionLocksAlreadyPlacedControls() {
        val balanced = PlayerLayoutConfig.Balanced
        assertEquals("Bottom Bar", PlayerLayoutConfig.controlLocation(PlayerQuickAction.SHUFFLE, balanced))
        assertEquals("Bottom Bar", PlayerLayoutConfig.controlLocation(PlayerQuickAction.REPEAT, balanced))
        assertEquals("Bottom Bar", PlayerLayoutConfig.controlLocation(PlayerQuickAction.QUEUE, balanced))
        assertEquals("Quick Icon 1", PlayerLayoutConfig.controlLocation(PlayerQuickAction.HEART, balanced, ignoreSlot = 2))
        assertNull(PlayerLayoutConfig.controlLocation(PlayerQuickAction.SLEEP, balanced))
        assertTrue(PlayerLayoutConfig.hasFiveButtonConflict(balanced))
        assertFalse(PlayerLayoutConfig.hasFiveButtonConflict(PlayerLayoutConfig.Studio))
    }

    @Test
    fun moveZoneReordersAndClampsAtBounds() {
        val initial = PlayerLayoutConfig.DEFAULT_ORDER
        val moved = PlayerLayoutConfig.moveZone(initial, PlayerZone.BADGE, -1)
        assertEquals(PlayerZone.BADGE, moved[1])
        assertEquals(PlayerZone.ACTIONS, moved[2])
        assertEquals(initial, PlayerLayoutConfig.moveZone(initial, PlayerZone.TITLE, -1))
    }

    @Test
    fun normalizeOrderKeepsUniqueZonesAndRestoresMissing() {
        val normalized = PlayerLayoutConfig.normalizeOrder(listOf(PlayerZone.TRANSPORT, PlayerZone.TRANSPORT, PlayerZone.TITLE))
        assertEquals(PlayerLayoutConfig.DEFAULT_ORDER.size, normalized.size)
        assertEquals(PlayerZone.TRANSPORT, normalized[0])
        assertEquals(PlayerZone.TITLE, normalized[1])
        assertEquals(PlayerZone.ACTIONS, normalized[2])
    }

    @Test
    fun actionsCanMoveIndependentlyFromTitle() {
        val initial = PlayerLayoutConfig.DEFAULT_ORDER
        assertEquals(PlayerZone.TITLE, initial[0])
        assertEquals(PlayerZone.ACTIONS, initial[1])
        val moved = PlayerLayoutConfig.moveZoneToIndex(initial, PlayerZone.ACTIONS, 4)
        assertEquals(PlayerZone.TITLE, moved[0])
        assertEquals(PlayerZone.ACTIONS, moved[4])
    }

    @Test
    fun hiddenZonesAndRestoreStayConsistent() {
        assertTrue(PlayerLayoutConfig.hiddenZones(PlayerLayoutConfig.Balanced).isEmpty())
        val studioHidden = PlayerLayoutConfig.hiddenZones(PlayerLayoutConfig.Studio)
        assertEquals(listOf(PlayerZone.BOTTOM), studioHidden)
        // Studio uses 5-button transport, so restoring Bottom bar refuses to duplicate Shuffle/Repeat.
        assertEquals(PlayerLayoutConfig.Studio, PlayerLayoutConfig.restoreZone(PlayerLayoutConfig.Studio, PlayerZone.BOTTOM))

        val hiddenBadge = PlayerLayoutConfig.Balanced.copy(badgePlacement = PlayerBadgePlacement.HIDDEN)
        assertEquals(listOf(PlayerZone.BADGE), PlayerLayoutConfig.hiddenZones(hiddenBadge))
        assertEquals(PlayerBadgePlacement.ABOVE_SEEKBAR, PlayerLayoutConfig.restoreZone(hiddenBadge, PlayerZone.BADGE).badgePlacement)
    }

    @Test
    fun moveZoneToIndexForwardAndBackward() {
        val initial = PlayerLayoutConfig.DEFAULT_ORDER
        val down = PlayerLayoutConfig.moveZoneToIndex(initial, PlayerZone.BADGE, 5)
        assertEquals(PlayerZone.BADGE, down[5])
        assertEquals(PlayerZone.TRANSPORT, down[4])
        assertEquals(PlayerZone.BOTTOM, down[6])

        val up = PlayerLayoutConfig.moveZoneToIndex(down, PlayerZone.BADGE, -5)
        assertEquals(PlayerZone.BADGE, up[0])
        assertEquals(PlayerZone.TITLE, up[1])

        val end = PlayerLayoutConfig.moveZoneToIndex(up, PlayerZone.BADGE, 99)
        assertEquals(PlayerZone.BADGE, end.last())
    }

    @Test
    fun savedPresetsEncodeDecodeAndRespectCap() {
        val custom = PlayerLayoutConfig.Poster.copy(
            playStyle = PlayerPlayStyle.OUTLINE,
            titleAlign = com.clashprojects.acoustiq.ui.screens.PlayerTitleAlign.CENTER,
            fullBleedFade = PlayerFullBleedFade.COVER_TINT,
            fullBleedFadeStrength = 0.80f,
            artworkSizeScale = 0.90f,
            artworkCornerDp = 12,
            rowSpacingDp = 14,
            seekbarTimeGapDp = 6,
            badgeAlign = PlayerZoneAlign.LEFT,
            actionsAlign = PlayerZoneAlign.RIGHT,
            actionsWithTitle = false,
            outputLabelAbove = true,
        ).asCustom()
        val list = listOf(
            SavedPlayerPreset("id_1", "Late | Night \\ Mix", custom),
            SavedPlayerPreset("id_2", "Minimal", PlayerLayoutConfig.Studio.asCustom()),
            SavedPlayerPreset("id_3", "P3", PlayerLayoutConfig.Balanced.asCustom()),
            SavedPlayerPreset("id_4", "P4", PlayerLayoutConfig.Balanced.asCustom()),
            SavedPlayerPreset("id_5", "P5", PlayerLayoutConfig.Balanced.asCustom()),
            SavedPlayerPreset("id_6", "Extra", PlayerLayoutConfig.Balanced.asCustom()),
        )
        val encoded = PlayerLayoutPreferences.encodeSavedPresets(list)
        val decoded = PlayerLayoutPreferences.decodeSavedPresets(encoded)
        assertEquals(PlayerLayoutConfig.MAX_SAVED_PRESETS, decoded.size)
        assertEquals("Late | Night \\ Mix", decoded[0].name)
        assertTrue(decoded[0].config.sameLayoutAs(custom))
        assertEquals(PlayerFullBleedFade.COVER_TINT, decoded[0].config.fullBleedFade)
        assertEquals(0.80f, decoded[0].config.fullBleedFadeStrength, 0.001f)
        assertEquals(0.90f, decoded[0].config.artworkSizeScale, 0.001f)
        assertEquals(12, decoded[0].config.artworkCornerDp)
        assertEquals(14, decoded[0].config.rowSpacingDp)
        assertEquals(6, decoded[0].config.seekbarTimeGapDp)
        assertEquals(PlayerZoneAlign.LEFT, decoded[0].config.badgeAlign)
        assertEquals(PlayerZoneAlign.RIGHT, decoded[0].config.actionsAlign)
        assertFalse(decoded[0].config.actionsWithTitle)
        assertTrue(decoded[0].config.outputLabelAbove)
        assertTrue(decoded[1].config.sameLayoutAs(PlayerLayoutConfig.Studio))
    }

    @Test
    fun legacySavedPresetDecodesWithDefaultFadeAndSpacing() {
        val legacyLine = listOf(
            "old_1", "Old Save", "ROUNDED", "LEFT", "true",
            "HEART", "LYRICS", "ABOVE_SEEKBAR", "SPEC_PILL", "TICK",
            "TOTAL", "FILLED", "THREE", "FLOATING_PILL", "true",
            "TITLE,BADGE,SEEKBAR,TIMESTAMPS,TRANSPORT,BOTTOM",
        ).joinToString("|")
        val decoded = PlayerLayoutPreferences.decodeSavedPresets(legacyLine)
        assertEquals(1, decoded.size)
        val cfg = decoded[0].config
        assertEquals(PlayerFullBleedFade.SOFT_DARK, cfg.fullBleedFade)
        assertEquals(0.55f, cfg.fullBleedFadeStrength, 0.001f)
        assertEquals(1.0f, cfg.artworkSizeScale, 0.001f)
        assertEquals(24, cfg.artworkCornerDp)
        assertEquals(10, cfg.rowSpacingDp)
        assertEquals(0, cfg.seekbarTimeGapDp)
        assertEquals(PlayerZoneAlign.CENTER, cfg.badgeAlign)
        assertEquals(PlayerZoneAlign.CENTER, cfg.actionsAlign)
        assertTrue(cfg.actionsWithTitle)
        assertFalse(cfg.outputLabelAbove)
        assertEquals(PlayerZone.TITLE, cfg.order[0])
        assertEquals(PlayerZone.ACTIONS, cfg.order[1])
    }

    @Test
    fun duplicatePresetReasonBlocksBuiltInsAndSavedMatches() {
        val unique = PlayerLayoutConfig.Balanced.copy(artworkCornerDp = 10).asCustom()
        val saved = listOf(SavedPlayerPreset("s1", "Night Mix", unique))
        assertEquals("Same as Default", PlayerLayoutConfig.duplicatePresetReason(PlayerLayoutConfig.Balanced, saved))
        assertEquals("Same as Full Art", PlayerLayoutConfig.duplicatePresetReason(PlayerLayoutConfig.Poster, saved))
        assertEquals("Same as Compact", PlayerLayoutConfig.duplicatePresetReason(PlayerLayoutConfig.Studio, saved))
        assertEquals("Already saved as \"Night Mix\"", PlayerLayoutConfig.duplicatePresetReason(unique, saved))
        assertNull(PlayerLayoutConfig.duplicatePresetReason(unique.copy(artworkCornerDp = 14), saved))
    }
}
