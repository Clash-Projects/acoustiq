package com.clashprojects.acoustiq.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackPositionTrackerTest {

    @Test
    fun advancesAccuratelyAt44100Stereo16Bit() {
        val tracker = PlaybackPositionTracker(sampleRateHz = 44_100, channelCount = 2)
        // 1 second of 44.1kHz stereo 16-bit PCM = 44100 * 2 * 2 bytes
        val oneSecBytes = 44_100 * 2 * 2
        assertEquals(1_000L, tracker.advance(oneSecBytes, bytesPerSample = 2))
        // Advance 25 more seconds without ever resetting or jumping back
        repeat(25) {
            tracker.advance(oneSecBytes, bytesPerSample = 2)
        }
        assertEquals(26_000L, tracker.currentPositionMs())
    }

    @Test
    fun seekResetsBasePositionAndKeepsAdvancing() {
        val tracker = PlaybackPositionTracker(sampleRateHz = 48_000, channelCount = 2)
        tracker.reset(95_000L)
        assertEquals(95_000L, tracker.currentPositionMs())
        // 0.5 second of 48kHz stereo 24-bit packed PCM = 24000 * 2 * 3 bytes
        val halfSecBytes = 24_000 * 2 * 3
        assertEquals(95_500L, tracker.advance(halfSecBytes, bytesPerSample = 3))
        assertEquals(96_000L, tracker.advance(halfSecBytes, bytesPerSample = 3))
    }

    @Test
    fun heardPositionLagsByTheQueueButNeverPassesTheSeekPoint() {
        val tracker = PlaybackPositionTracker(sampleRateHz = 48_000, channelCount = 2)
        tracker.reset(10_000L)
        tracker.advance(48_000 * 2 * 2, bytesPerSample = 2)
        assertEquals(10_600L, tracker.heardPositionMs(bufferedMs = 400L))
        assertEquals(10_000L, tracker.heardPositionMs(bufferedMs = 1_500L))
    }

    @Test
    fun ignoresNonPositiveByteCounts() {
        val tracker = PlaybackPositionTracker(sampleRateHz = 44_100, channelCount = 2)
        tracker.reset(22_000L)
        assertEquals(22_000L, tracker.advance(0, bytesPerSample = 2))
        assertEquals(22_000L, tracker.advance(-100, bytesPerSample = 2))
    }
}
