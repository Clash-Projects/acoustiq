package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.library.DirectoryBrowser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DirectoryBrowserTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun listDirectoryFiltersEmptyAndNonAudioFolders() {
        val root = tempFolder.newFolder("storage")

        val musicDir = File(root, "Music").apply { mkdirs() }
        File(musicDir, "track.flac").writeText("audio")

        val nestedDir = File(root, "Downloads/Albums").apply { mkdirs() }
        File(nestedDir, "song.mp3").writeText("audio")

        val emptyDir = File(root, "Podcasts").apply { mkdirs() }
        File(emptyDir, "readme.txt").writeText("text")

        val hiddenDir = File(root, ".thumbnails").apply { mkdirs() }
        File(hiddenDir, "hidden.flac").writeText("audio")

        val androidDir = File(root, "Android/data").apply { mkdirs() }
        File(androidDir, "sfx.mp3").writeText("audio")

        val listing = DirectoryBrowser.listDirectory(root.absolutePath, includePlaylists = true)
        val names = listing.entries.map { it.name }

        assertEquals(listOf("Downloads", "Music"), names)
        assertFalse("Podcasts" in names)
        assertFalse(".thumbnails" in names)
        assertFalse("Android" in names)
        assertTrue(listing.entries.first { it.name == "Music" }.audioFileCount == 1)
        assertTrue(listing.entries.first { it.name == "Downloads" }.subFolderCount == 1)
    }
}
