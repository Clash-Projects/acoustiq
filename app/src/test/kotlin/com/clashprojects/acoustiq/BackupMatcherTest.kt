package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.library.AudioFormat
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.BackupMatcher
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
}
