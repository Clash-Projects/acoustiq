package com.clashprojects.acoustiq

/**
 * Joins this thread even while the caller is being interrupted, then restores the interrupt flag.
 * Stopping playback interrupts the decoder thread, and a plain `join` there returns at once and
 * lets the USB stream be freed under a writer that still uses it. Returns true once it has ended.
 */
internal fun Thread.joinUninterruptibly(timeoutMs: Long): Boolean {
    val deadline = System.nanoTime() + timeoutMs * 1_000_000L
    var interrupted = false
    while (isAlive) {
        val leftMs = (deadline - System.nanoTime()) / 1_000_000L
        if (leftMs <= 0L) break
        try {
            join(leftMs)
        } catch (_: InterruptedException) {
            interrupted = true
        }
    }
    if (interrupted) Thread.currentThread().interrupt()
    return !isAlive
}
