package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.library.AudioFormat
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.playback.QueueManager
import com.clashprojects.acoustiq.playback.RepeatMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class QueueManagerTest {

    private fun fakeTracks(count: Int): List<AudioTrack> = (1..count).map { i ->
        AudioTrack(
            id = i.toLong(),
            uri = "content://media/external/audio/media/$i",
            filePath = "/Music/track_$i.flac",
            title = "Track $i",
            artist = "Artist",
            albumArtist = "Artist",
            album = "Album",
            trackNumber = i,
            discNumber = 1,
            durationMs = 180_000L,
            sampleRate = 44100,
            bitDepth = 16,
            bitrateKbps = 900,
            format = AudioFormat.FLAC,
            fileSizeBytes = 20_000_000L,
            dateModified = 1_700_000_000L,
            folderPath = "/Music",
        )
    }

    @Test
    fun nextRespectsRepeatOff() {
        val mgr = QueueManager()
        val tracks = fakeTracks(3)
        mgr.setQueue(tracks, startIndex = 1, repeatMode = RepeatMode.OFF)

        assertEquals(3L, mgr.next()?.id)
        assertNull(mgr.next())
    }

    @Test
    fun nextWrapsRepeatAll() {
        val mgr = QueueManager()
        val tracks = fakeTracks(3)
        mgr.setQueue(tracks, startIndex = 2, repeatMode = RepeatMode.ALL)

        val wrapped = mgr.next()
        assertEquals(1L, wrapped?.id)
    }

    @Test
    fun nextRepeatsOne() {
        val mgr = QueueManager()
        val tracks = fakeTracks(3)
        mgr.setQueue(tracks, startIndex = 1, repeatMode = RepeatMode.ONE)

        val autoNext = mgr.next(userSkipped = false)
        assertEquals(2L, autoNext?.id)

        val manualNext = mgr.next(userSkipped = true)
        assertEquals(3L, manualNext?.id)
    }

    @Test
    fun previousRewindsOrStepsBack() {
        val mgr = QueueManager()
        val tracks = fakeTracks(3)
        mgr.setQueue(tracks, startIndex = 2)

        val (rewound, restarted) = mgr.previous(positionMs = 5_500L)
        assertEquals(3L, rewound?.id)
        assertTrue(restarted)

        val (prev, restarted2) = mgr.previous(positionMs = 1_200L)
        assertEquals(2L, prev?.id)
        assertTrue(!restarted2)
    }

    @Test
    fun shufflePreservesCurrentTrackAtZero() {
        val mgr = QueueManager(random = Random(1234))
        val tracks = fakeTracks(6)
        mgr.setQueue(tracks, startIndex = 3)

        val enabled = mgr.toggleShuffle()
        assertTrue(enabled)
        val state = mgr.state.value
        assertEquals(3, state.shuffleOrder.first())
        assertEquals(4L, state.currentTrack?.id)
        assertEquals((0..5).toSet(), state.shuffleOrder.toSet())
    }

    @Test
    fun removeTrackUpdatesCurrentIndex() {
        val mgr = QueueManager()
        val tracks = fakeTracks(4)
        mgr.setQueue(tracks, startIndex = 2) // Track 3 playing

        val afterEarlyRemoval = mgr.removeTrackAt(0) // Remove Track 1
        assertEquals(3L, afterEarlyRemoval?.id)
        assertEquals(1, mgr.state.value.currentIndex)

        val afterCurrentRemoval = mgr.removeTrackAt(1) // Remove playing Track 3
        assertEquals(4L, afterCurrentRemoval?.id)
    }
}
