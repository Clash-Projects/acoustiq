package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.storage.StorageUsageScanner
import com.clashprojects.acoustiq.storage.StorageUsageSnapshot
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.nio.file.Files

class StorageUsageScannerTest {

    @Test
    fun formatsBytesAndSumsDirectoriesAccurately() {
        assertEquals("0 B", StorageUsageScanner.formatBytes(0L))
        assertEquals("512 B", StorageUsageScanner.formatBytes(512L))
        assertEquals("2.0 KB", StorageUsageScanner.formatBytes(2048L))
        assertEquals("1.5 MB", StorageUsageScanner.formatBytes((1.5 * 1024 * 1024).toLong()))

        val tempDir = Files.createTempDirectory("acoustiq_storage_test").toFile()
        try {
            File(tempDir, "a.bin").writeBytes(ByteArray(100))
            val sub = File(tempDir, "sub").apply { mkdirs() }
            File(sub, "b.bin").writeBytes(ByteArray(250))
            assertEquals(350L, StorageUsageScanner.directoryBytes(tempDir))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun calculatesSnapshotTotalsAndPercentage() {
        val snap = StorageUsageSnapshot(
            fetchedBytes = 1000L,
            cacheBytes = 2000L,
            networkCacheBytes = 1500L,
            customTrackBytes = 300L,
            legacyCropBytes = 200L,
            updatesBytes = 500L,
            dbAndAuditBytes = 1000L,
            deviceTotalBytes = 100_000L,
        )
        assertEquals(500L, snap.customTotalBytes)
        assertEquals(6500L, snap.totalAppBytes)
        assertEquals("6.5%", snap.devicePercentLabel)
    }
}
