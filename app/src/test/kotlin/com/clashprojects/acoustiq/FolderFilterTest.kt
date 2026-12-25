package com.clashprojects.acoustiq.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderFilterTest {

    @Test
    fun emptyExcludedSetShowsEverything() {
        assertFalse(
            AppSettingsPreferences.isPathExcluded(
                "/storage/emulated/0/Download/song.flac",
                emptySet(),
            ),
        )
    }

    @Test
    fun excludingParentFolderDoesNotHideNestedSubfolder() {
        val excluded = setOf("/storage/emulated/0/Download")
        assertTrue(
            AppSettingsPreferences.isPathExcluded(
                "/storage/emulated/0/Download/loose.flac",
                excluded,
            ),
        )
        assertFalse(
            AppSettingsPreferences.isPathExcluded(
                "/storage/emulated/0/Download/LastWave/album_track.flac",
                excluded,
            ),
        )
    }

    @Test
    fun excludingNestedSubfolderDoesNotHideParentFolder() {
        val excluded = setOf("/storage/emulated/0/Download/LastWave")
        assertFalse(
            AppSettingsPreferences.isPathExcluded(
                "/storage/emulated/0/Download/loose.flac",
                excluded,
            ),
        )
        assertTrue(
            AppSettingsPreferences.isPathExcluded(
                "/storage/emulated/0/Download/LastWave/album_track.flac",
                excluded,
            ),
        )
    }
}
