package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.ui.chrome.computeBottomChromeInsetDp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BottomChromeInsetTest {

    @Test
    fun computesInsetWithoutMiniPlayer() {
        val inset = computeBottomChromeInsetDp(
            navBarBottomDp = 24f,
            hasMiniPlayer = false,
        )
        // 24 (nav) + 64 (dock) + 10 (gap) + 16 (breathing) = 114
        assertEquals(114f, inset, 0.01f)
    }

    @Test
    fun computesInsetWithMiniPlayer() {
        val withoutMini = computeBottomChromeInsetDp(navBarBottomDp = 24f, hasMiniPlayer = false)
        val withMini = computeBottomChromeInsetDp(navBarBottomDp = 24f, hasMiniPlayer = true)
        assertTrue(withMini > withoutMini)
        // 114 + 56 (mini) + 10 (gap) = 180
        assertEquals(180f, withMini, 0.01f)
    }
}
