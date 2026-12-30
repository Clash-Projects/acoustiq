package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.network.NetworkTrackCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream

class NetworkTrackCacheTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun writesAtomicallyAndReusesCachedFile() {
        val cache = NetworkTrackCache(temp.newFolder("net_cache"), maxBytes = 1024L)
        assertNull(cache.getCachedIfReady("s1", "/a.flac", "a.flac"))

        val data = ByteArray(128) { it.toByte() }
        val saved = cache.writeStream("s1", "/a.flac", "a.flac", ByteArrayInputStream(data), 128L)
        assertTrue(saved.isFile)
        assertTrue(saved.name.endsWith(".flac"))
        assertEquals(128L, saved.length())
        assertTrue(cache.rootDir.listFiles().orEmpty().none { it.name.endsWith(".part") })

        val hit = cache.getCachedIfReady("s1", "/a.flac", "a.flac")
        assertNotNull(hit)
        assertEquals(saved.absolutePath, hit!!.absolutePath)
    }

    @Test
    fun evictsOldestWhileProtectingActiveFile() {
        val cache = NetworkTrackCache(temp.newFolder("net_lru"), maxBytes = 250L)

        val f1 = cache.writeStream("s1", "/1.flac", "1.flac", ByteArrayInputStream(ByteArray(100)), 100L)
        f1.setLastModified(1_000L)

        val f2 = cache.writeStream("s1", "/2.flac", "2.flac", ByteArrayInputStream(ByteArray(100)), 100L)
        f2.setLastModified(2_000L)

        // Protecting f1 means eviction removes f2 first to stay within the 250-byte cap.
        val f3 = cache.writeStream(
            shareId = "s1",
            remotePath = "/3.flac",
            fileNameHint = "3.flac",
            input = ByteArrayInputStream(ByteArray(100)),
            expectedBytes = 100L,
            protectPath = f1.absolutePath,
        )
        assertTrue(f1.exists())
        assertFalse(f2.exists())
        assertTrue(f3.exists())
        assertEquals(200L, cache.sizeBytes())

        val freed = cache.clearAll(protectPath = f1.absolutePath)
        assertEquals(100L, freed)
        assertTrue(f1.exists())
        assertFalse(f3.exists())
    }
}
