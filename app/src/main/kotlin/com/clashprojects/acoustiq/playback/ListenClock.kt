package com.clashprojects.acoustiq.playback

/** Wall-clock time a track really played, free of pauses and of how often progress is saved. */
class ListenClock(private val nowMs: () -> Long) {
    private var runningSinceMs = -1L
    private var unreportedMs = 0L

    /** Total for the current track. */
    var trackTotalMs = 0L
        private set

    fun setPlaying(playing: Boolean) {
        val now = nowMs()
        if (runningSinceMs >= 0L) {
            unreportedMs += now - runningSinceMs
            trackTotalMs += now - runningSinceMs
        }
        runningSinceMs = if (playing) now else -1L
    }

    /** Time since the last call. The clock keeps running if it was running. */
    fun takeUnreported(): Long {
        setPlaying(runningSinceMs >= 0L)
        return unreportedMs.also { unreportedMs = 0L }
    }

    fun startTrack() {
        takeUnreported()
        trackTotalMs = 0L
    }
}
