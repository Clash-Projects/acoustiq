package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.library.AudioFormat
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.LibraryCatalog
import com.clashprojects.acoustiq.library.Playlist
import com.clashprojects.acoustiq.playback.BrowseSelection
import com.clashprojects.acoustiq.playback.MediaBrowseTree
import com.clashprojects.acoustiq.playback.findInLibrary
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaBrowseTreeTest {

    private fun track(id: Long, title: String, artist: String, album: String) = AudioTrack(
        id = id, uri = "content://$id", filePath = "/m/$title.flac", title = title, artist = artist, albumArtist = "",
        album = album, trackNumber = id.toInt(), discNumber = 1, durationMs = 200_000L, sampleRate = 44_100,
        bitDepth = 16, bitrateKbps = 900, format = AudioFormat.FLAC, fileSizeBytes = 100L + id, dateModified = id,
        folderPath = "/m",
    )

    private val tracks = listOf(
        track(1, "Tide", "Halden", "Glass::Coast"),
        track(2, "Undertow", "Halden", "Glass::Coast"),
        track(3, "Halden", "Mara Vale", "Low Cloud"),
    )
    private val tree = MediaBrowseTree(
        catalog = LibraryCatalog.build(tracks, null),
        playlists = listOf(Playlist(id = 7, name = "Drive", createdAt = 0, updatedAt = 0, trackCount = 2)),
        playlistTracks = { id -> if (id == 7L) listOf(tracks[2], tracks[0]) else emptyList() },
    )

    private fun BrowseSelection?.ids() = this?.tracks?.map { it.id }

    @Test
    fun choosingATrackQueuesTheListItWasShownIn() = runBlocking {
        val album = tree.children("albums").first { it.title == "Glass::Coast" }
        val entries = tree.children(album.id)
        assertEquals(listOf("Shuffle All", "Tide", "Undertow"), entries.map { it.title })

        val chosen = tree.select(entries[2].id)
        assertEquals(listOf(1L, 2L), chosen.ids())
        assertEquals(1, chosen?.startIndex)
        assertEquals(-1, tree.select(entries[0].id)?.startIndex)

        val drive = tree.children("playlists").single()
        assertEquals(listOf(3L, 1L), tree.select(tree.children(drive.id)[1].id).ids())
    }

    @Test
    fun everyFolderOfTheRootOpens() = runBlocking {
        tree.children(MediaBrowseTree.ROOT).forEach { assertTrue(it.title, tree.children(it.id).isNotEmpty()) }
        assertTrue(tree.children("album\u001Fgone").isEmpty())
        assertNull(tree.select("nonsense"))
    }

    @Test
    fun theSystemIsOfferedTheLastTrackToResume() = runBlocking {
        assertTrue(tree.children(MediaBrowseTree.RECENT).isEmpty())

        val played = tracks.map { it.copy(lastPlayedAtMs = it.id * 1_000L) }
        val playedTree = MediaBrowseTree(LibraryCatalog.build(played, null), emptyList()) { emptyList() }
        val offered = playedTree.children(MediaBrowseTree.RECENT).single()
        assertEquals("Halden", offered.title)
        assertEquals(3L, playedTree.select(offered.id)?.let { it.tracks[it.startIndex].id })
    }

    @Test
    fun voiceSearchPrefersAnExactTitleThenTheArtist() {
        assertEquals(3L, tree.search("halden").ids()?.first())
        assertEquals(listOf(3L), tree.search("mara").ids())
        assertEquals(-1, tree.search("")?.startIndex)
        assertNull(tree.search("zzz"))
    }

    @Test
    fun openedFileIsMatchedByNameAndSize() {
        val opened = tracks[0].copy(id = -5, filePath = "")
        assertEquals(1L, findInLibrary(opened, "Tide.flac", tracks)?.id)
        assertNull(findInLibrary(opened, "Other.flac", tracks))
        assertNull(findInLibrary(opened.copy(fileSizeBytes = 0L), "Tide.flac", tracks))
    }
}
