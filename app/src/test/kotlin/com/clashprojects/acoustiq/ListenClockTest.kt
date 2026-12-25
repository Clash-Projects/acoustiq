package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.playback.ListenClock
import org.junit.Assert.assertEquals
import org.junit.Test

class ListenClockTest {

    @Test
    fun countsPlayingTimeOnceHoweverOftenItIsRead() {
        var now = 0L
        val clock = ListenClock { now }
        clock.setPlaying(true)
        now = 5_000L
        assertEquals(5_000L, clock.takeUnreported())
        assertEquals(0L, clock.takeUnreported())

        clock.setPlaying(false)
        now = 60_000L
        clock.setPlaying(true)
        now = 67_000L
        assertEquals(7_000L, clock.takeUnreported())
        assertEquals(12_000L, clock.trackTotalMs)

        clock.startTrack()
        now = 68_000L
        assertEquals(1_000L, clock.takeUnreported())
        assertEquals(1_000L, clock.trackTotalMs)

        now = 88_000L
        assertEquals(0L, clock.takeUnreported(atLeastMs = 30_000L))
        now = 98_000L
        assertEquals(30_000L, clock.takeUnreported(atLeastMs = 30_000L))
    }
}
