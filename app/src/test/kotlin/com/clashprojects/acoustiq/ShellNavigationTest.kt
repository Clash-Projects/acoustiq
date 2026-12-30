package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.ui.chrome.AcoustiQTab
import com.clashprojects.acoustiq.ui.screens.SettingsPage
import com.clashprojects.acoustiq.ui.shell.InspectSubTab
import com.clashprojects.acoustiq.ui.shell.LibraryDetailRoute
import com.clashprojects.acoustiq.ui.shell.ShellState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class ShellNavigationTest {

    @Test
    fun openInspectTrackClosesBlockingOverlays() {
        val state = ShellState(initialTab = AcoustiQTab.LIBRARY)
        state.showNowPlaying = true
        state.showSettingsSheet = true
        state.settingsInitialPage = SettingsPage.LIBRARY
        state.browsingNetworkShareId = "share-1"

        state.openInspectTrack()

        assertFalse(state.showNowPlaying)
        assertFalse(state.showSettingsSheet)
        assertNull(state.settingsInitialPage)
        assertNull(state.browsingNetworkShareId)
        assertEquals(AcoustiQTab.INSPECT, state.selectedTab)
        assertEquals(InspectSubTab.TRACK, state.inspectSubTab)
    }

    @Test
    fun openDetailClosesSettingsAndNetworkBrowser() {
        val state = ShellState(initialTab = AcoustiQTab.HOME)
        state.showSettingsSheet = true
        state.browsingNetworkShareId = "share-1"

        state.openDetail(LibraryDetailRoute.Album("album-key"))

        assertFalse(state.showSettingsSheet)
        assertNull(state.browsingNetworkShareId)
        assertEquals(listOf(LibraryDetailRoute.Album("album-key")), state.detailStack)
    }
}
