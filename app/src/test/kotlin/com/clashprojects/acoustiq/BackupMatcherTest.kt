package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.library.AudioFormat
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.BackupMatcher
import com.clashprojects.acoustiq.library.LibraryBackup
import com.clashprojects.acoustiq.library.LibraryBackup.FileRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackupMatcherTest {

    private fun track(id: Long, path: String, size: Long) = AudioTrack(
        id = id, uri = "content://$id", filePath = path, title = "t$id", artist = "", albumArtist = "", album = "",
        trackNumber = 0, discNumber = 0, durationMs = 0L, sampleRate = 44_100, bitDepth = 16, bitrateKbps = 0,
        format = AudioFormat.FLAC, fileSizeBytes = size, dateModified = 0L, folderPath = "",
    )

    private val matcher = BackupMatcher(
        listOf(track(1, "/a/01.flac", 10), track(2, "/b/01.flac", 20), track(3, "/c/01.flac", 20), track(4, "/a/02.flac", 30)),
    )

    @Test
    fun samePathWinsEvenWhenTheFileWasRetagged() {
        assertEquals(4L, matcher.find(FileRef("/a/02.flac", 99))?.id)
    }

    @Test
    fun movedFileIsFoundByNameAndSizeOnlyWhenThereIsOneOfIt() {
        assertEquals(1L, matcher.find(FileRef("/old/01.flac", 10))?.id)
        assertNull(matcher.find(FileRef("/old/01.flac", 20)))
        assertNull(matcher.find(FileRef("/old/01.flac", 77)))
    }

    @Test
    fun v1BackupWithoutSettingsStillParses() {
        val raw = """{"format":"acoustiq-library","version":1,"tracks":[],"playlists":[],"artists":[]}"""
        val parsed = LibraryBackup.fromJson(raw)
        assertNull(parsed.settings)
    }

    @Test
    fun v2SettingsRoundTripPreservesTypes() {
        val original = LibraryBackup(
            tracks = emptyList(),
            playlists = emptyList(),
            artists = emptyList(),
            settings = LibraryBackup.SettingsSnapshot(
                appearance = mapOf("theme_mode" to "DARK", "lyrics_font_scale" to 1.25f, "liquid_glass" to true),
                appSettings = mapOf("album_grid_columns" to 3, "excluded_folders" to setOf("/a", "/b")),
                playerLayout = mapOf("fade_strength" to 0.65f, "saved_presets" to "p1"),
                dsp = mapOf("replay_gain_preamp_db" to -2.5f, "ts" to 42L),
            ),
        )
        val restored = LibraryBackup.fromJson(original.toJson()).settings!!
        assertEquals("DARK", restored.appearance["theme_mode"])
        assertEquals(1.25f, restored.appearance["lyrics_font_scale"])
        assertEquals(true, restored.appearance["liquid_glass"])
        assertEquals(3, restored.appSettings["album_grid_columns"])
        assertEquals(setOf("/a", "/b"), restored.appSettings["excluded_folders"])
        assertEquals(0.65f, restored.playerLayout["fade_strength"])
        assertEquals("p1", restored.playerLayout["saved_presets"])
        assertEquals(-2.5f, restored.dsp["replay_gain_preamp_db"])
        assertEquals(42L, restored.dsp["ts"])
    }
}
