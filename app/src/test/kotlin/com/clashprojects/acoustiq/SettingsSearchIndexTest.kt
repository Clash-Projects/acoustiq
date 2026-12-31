package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.ui.screens.SettingsPage
import com.clashprojects.acoustiq.ui.screens.SettingsSearchIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchIndexTest {

    @Test
    fun findsSettingsByKeywordsAndMultiWordQueries() {
        assertEquals(emptyList<SettingsPage>(), SettingsSearchIndex.filter("   ").map { it.page })

        val webdav = SettingsSearchIndex.filter("WebDAV").map { it.page }
        assertTrue(SettingsPage.LIBRARY in webdav)

        val smb = SettingsSearchIndex.filter("smb").map { it.page }
        assertTrue(SettingsPage.LIBRARY in smb)

        val eq = SettingsSearchIndex.filter("crossfeed").map { it.page }
        assertEquals(listOf(SettingsPage.DSP), eq)

        val cache = SettingsSearchIndex.filter("network cache").map { it.page }
        assertEquals(listOf(SettingsPage.STORAGE), cache)

        assertTrue(SettingsSearchIndex.filter("zzznothinghere").isEmpty())
    }
}
