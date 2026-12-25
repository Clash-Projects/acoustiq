package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.library.AudioFormat
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.playback.PlaybackController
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

    @Test
    fun shuffleWithNegativeStartPicksRandomTrack() {
        val mgr = QueueManager(random = Random(42))
        val tracks = fakeTracks(20)
        val started = mgr.setQueue(tracks, startIndex = -1, shuffle = true)
        val state = mgr.state.value

        assertTrue(started != null)
        assertTrue(state.currentIndex in tracks.indices)
        assertEquals(state.currentIndex, state.shuffleOrder.first())
        assertEquals(tracks.indices.toSet(), state.shuffleOrder.toSet())
    }

    @Test
    fun updateTrackLikedUpdatesQueueItems() {
        val mgr = QueueManager()
        val tracks = fakeTracks(3)
        mgr.setQueue(tracks, startIndex = 0)

        mgr.updateTrackLiked(trackId = 2L, isLiked = true)
        assertTrue(mgr.state.value.items[1].isLiked)

        mgr.updateTrackLiked(trackId = 2L, isLiked = false)
        assertTrue(!mgr.state.value.items[1].isLiked)
    }

    @Test
    fun playNextUnderShufflePlaysNextAndKeepsTheRest() {
        val mgr = QueueManager(random = Random(7))
        mgr.setQueue(fakeTracks(6), startIndex = 2, shuffle = true)
        val upcoming = mgr.state.value.let { s -> s.shuffleOrder.map { s.items[it].id } }

        mgr.enqueueNext(fakeTracks(9).last())

        val after = mgr.state.value.let { s -> s.shuffleOrder.map { s.items[it].id } }
        assertEquals(listOf(upcoming.first(), 9L) + upcoming.drop(1), after)
        assertEquals(9L, mgr.next()?.id)
    }

    @Test
    fun queueEditsUnderShuffleKeepTheOrder() {
        val mgr = QueueManager(random = Random(7))
        mgr.setQueue(fakeTracks(6), startIndex = 2, shuffle = true)
        fun order() = mgr.state.value.let { s -> s.shuffleOrder.map { s.items[it].id } }
        val before = order()

        mgr.moveTrack(5, 1)
        val moved = listOf(before[0], before[5]) + before.subList(1, 5)
        assertEquals(moved, order())
        assertEquals(before.first(), mgr.state.value.currentTrack?.id)

        val playing = mgr.state.value.currentIndex
        assertEquals(moved[1], mgr.removeTrackAt(playing)?.id)
        assertEquals(moved.drop(1), order())
    }

    @Test
    fun sleepFadeGainRampsSmoothly() {
        assertEquals(1.0f, PlaybackController.computeSleepFadeGain(4_000L, 4_000L), 0.001f)
        assertEquals(0.5f, PlaybackController.computeSleepFadeGain(2_000L, 4_000L), 0.001f)
        assertEquals(0.05f, PlaybackController.computeSleepFadeGain(0L, 4_000L), 0.001f)
    }
}
