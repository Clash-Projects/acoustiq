package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.online.MediaMissCache
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MediaMissCacheTest {

    @Test
    fun missCacheSkipsWithinCooldownAndExpiresAfterward() {
        val temp = File.createTempFile("misses", ".json")
        try {
            val cache = MediaMissCache(temp, cooldownMs = 10_000L)
            assertFalse(cache.shouldSkip("cover_1", nowMs = 1_000L))

            cache.recordMiss("cover_1", nowMs = 1_000L)
            assertTrue(cache.shouldSkip("cover_1", nowMs = 5_000L))
            assertFalse(cache.shouldSkip("cover_1", nowMs = 12_000L))

            cache.recordMiss("cover_2", nowMs = 20_000L)
            assertTrue(cache.shouldSkip("cover_2", nowMs = 25_000L))
            cache.clearKey("cover_2")
            assertFalse(cache.shouldSkip("cover_2", nowMs = 25_000L))
        } finally {
            temp.delete()
        }
    }
}
