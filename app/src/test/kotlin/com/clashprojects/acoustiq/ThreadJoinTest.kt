package com.clashprojects.acoustiq

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.concurrent.thread

class ThreadJoinTest {

    @Test
    fun waitsForTheThreadWhenTheCallerIsInterrupted() {
        val worker = thread { Thread.sleep(150) }
        Thread.currentThread().interrupt()

        assertTrue(worker.joinUninterruptibly(5_000))

        assertFalse(worker.isAlive)
        assertTrue("interrupt flag must survive", Thread.interrupted())
    }

    @Test
    fun givesUpAfterTheTimeout() {
        val worker = thread(isDaemon = true) { Thread.sleep(5_000) }
        assertFalse(worker.joinUninterruptibly(50))
    }
}
