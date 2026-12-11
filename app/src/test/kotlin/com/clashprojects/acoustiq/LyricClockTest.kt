package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.ui.components.LyricClock
import com.clashprojects.acoustiq.ui.components.LyricClockReading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricClockTest {

    @Test
    fun advancesSmoothlyBetweenSnapshotsWithoutReversingOnMinorJitter() {
        val clock = LyricClock(initialPositionMs = 1_000L)
        val baseNanos = 1_000_000_000L
        var reading = LyricClockReading(
            positionMs = 1_000L,
            sampledAtNanos = baseNanos,
            discontinuity = 1L,
            isPlaying = true,
        )

        val initPos = clock.frame(baseNanos, reading)
        assertEquals(1_000L, initPos)

        // Advance 3 frames (~16ms each) without a new engine snapshot
        val p1 = clock.frame(baseNanos + 16_000_000L, reading)
        val p2 = clock.frame(baseNanos + 32_000_000L, reading)
        val p3 = clock.frame(baseNanos + 48_000_000L, reading)
        assertTrue(p1 > initPos && p2 > p1 && p3 > p2)

        // Engine reading arrives slightly behind due to buffer jitter (same discontinuity)
        reading = LyricClockReading(
            positionMs = 1_030L,
            sampledAtNanos = baseNanos + 48_000_000L,
            discontinuity = 1L,
            isPlaying = true,
        )
        val p4 = clock.frame(baseNanos + 64_000_000L, reading)
        assertTrue("Clock must not jump backwards on minor jitter", p4 >= p3)
    }

    @Test
    fun snapsImmediatelyOnDiscontinuityChangeOrSeekWhilePaused() {
        val clock = LyricClock(initialPositionMs = 12_000L)
        val baseNanos = 2_000_000_000L
        val playingReading = LyricClockReading(
            positionMs = 12_000L,
            sampledAtNanos = baseNanos,
            discontinuity = 1L,
            isPlaying = true,
        )
        clock.frame(baseNanos, playingReading)

        // Seek backwards with bumped discontinuity
        val seekBack = LyricClockReading(
            positionMs = 4_500L,
            sampledAtNanos = baseNanos + 50_000_000L,
            discontinuity = 2L,
            isPlaying = true,
        )
        assertEquals(4_500L, clock.frame(baseNanos + 50_000_000L, seekBack))

        // Pause and seek while paused via observe()
        val pausedSeek = LyricClockReading(
            positionMs = 8_200L,
            sampledAtNanos = baseNanos + 100_000_000L,
            discontinuity = 3L,
            isPlaying = false,
        )
        assertEquals(8_200L, clock.observe(pausedSeek, baseNanos + 100_000_000L))
    }
}
