package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.online.CoverOrigin
import com.clashprojects.acoustiq.online.LyricsOrigin
import com.clashprojects.acoustiq.online.MediaPriority
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaPriorityTest {

    @Test
    fun coverPriorityOrderIsCustomOnlineSelectedEmbeddedFolderOnline() {
        assertEquals(CoverOrigin.CUSTOM, MediaPriority.resolveCoverOrigin(true, true, true, true, true))
        assertEquals(CoverOrigin.ONLINE_SELECTED, MediaPriority.resolveCoverOrigin(false, true, true, true, true))
        assertEquals(CoverOrigin.EMBEDDED, MediaPriority.resolveCoverOrigin(false, false, true, true, true))
        assertEquals(CoverOrigin.FOLDER, MediaPriority.resolveCoverOrigin(false, false, false, true, true))
        assertEquals(CoverOrigin.ONLINE_FETCHED, MediaPriority.resolveCoverOrigin(false, false, false, false, true))
        assertEquals(CoverOrigin.NONE, MediaPriority.resolveCoverOrigin(false, false, false, false, false))
    }

    @Test
    fun lyricsPriorityOrderIsCustomOnlineSelectedSidecarEmbeddedOnline() {
        assertEquals(LyricsOrigin.CUSTOM, MediaPriority.resolveLyricsOrigin(true, true, true, true, true))
        assertEquals(LyricsOrigin.ONLINE_SELECTED, MediaPriority.resolveLyricsOrigin(false, true, true, true, true))
        assertEquals(LyricsOrigin.SIDECAR, MediaPriority.resolveLyricsOrigin(false, false, true, true, true))
        assertEquals(LyricsOrigin.EMBEDDED, MediaPriority.resolveLyricsOrigin(false, false, false, true, true))
        assertEquals(LyricsOrigin.ONLINE_FETCHED, MediaPriority.resolveLyricsOrigin(false, false, false, false, true))
        assertEquals(LyricsOrigin.NONE, MediaPriority.resolveLyricsOrigin(false, false, false, false, false))
        // Online-first mode promotes auto-fetched online over sidecar/embedded, while custom still wins.
        assertEquals(
            LyricsOrigin.ONLINE_FETCHED,
            MediaPriority.resolveLyricsOrigin(false, false, true, true, true, preferOnlineOverFile = true),
        )
        assertEquals(
            LyricsOrigin.CUSTOM,
            MediaPriority.resolveLyricsOrigin(true, false, true, true, true, preferOnlineOverFile = true),
        )
    }

    @Test
    fun detectsLowResCoversUnder500Px() {
        assertTrue(MediaPriority.isLowResCover(300, 300))
        assertTrue(MediaPriority.isLowResCover(499, 600))
        assertFalse(MediaPriority.isLowResCover(500, 500))
        assertFalse(MediaPriority.isLowResCover(1400, 1400))
        assertFalse(MediaPriority.isLowResCover(0, 0))
    }
}
