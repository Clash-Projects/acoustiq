package com.clashprojects.acoustiq.storage

import android.content.Context
import android.os.StatFs
import com.clashprojects.acoustiq.online.MediaOverrideStore
import java.io.File
import java.util.Locale

data class StorageUsageSnapshot(
    val fetchedBytes: Long = 0L,
    val cacheBytes: Long = 0L,
    val networkCacheBytes: Long = 0L,
    val customTrackBytes: Long = 0L,
    val legacyCropBytes: Long = 0L,
    val updatesBytes: Long = 0L,
    val dbAndAuditBytes: Long = 0L,
    val deviceFreeBytes: Long = 0L,
    val deviceTotalBytes: Long = 0L,
) {
    val customTotalBytes: Long
        get() = customTrackBytes + legacyCropBytes

    val totalAppBytes: Long
        get() = fetchedBytes + cacheBytes + networkCacheBytes + customTotalBytes + updatesBytes + dbAndAuditBytes

    val devicePercentLabel: String
        get() {
            if (deviceTotalBytes <= 0L || totalAppBytes <= 0L) return "0%"
            val pct = (totalAppBytes.toDouble() / deviceTotalBytes.toDouble()) * 100.0
            return when {
                pct < 0.01 -> "< 0.01%"
                pct < 0.1 -> String.format(Locale.US, "%.2f%%", pct)
                else -> String.format(Locale.US, "%.1f%%", pct)
            }
        }
}

/**
 * Computes exact on-device sizes for Settings -> Storage.
 * Pure helpers stay JVM-testable without Android stubs.
 */
object StorageUsageScanner {

    fun scan(context: Context): StorageUsageSnapshot {
        val appContext = context.applicationContext
        val fetched = directoryBytes(MediaOverrideStore.onlineRoot(appContext))
        val cache = directoryBytes(File(appContext.cacheDir, "track_artwork_cache_v2")) +
            directoryBytes(File(appContext.cacheDir, "browser_covers"))
        val networkCache = directoryBytes(File(appContext.cacheDir, "network_cache")) +
            directoryBytes(File(appContext.cacheDir, "network_cover_cache"))
        val customTrack = directoryBytes(MediaOverrideStore.customRoot(appContext))
        val legacyCrops = directoryBytes(MediaOverrideStore.legacyCropsDir(appContext))
        val updates = directoryBytes(File(appContext.cacheDir, "updates"))
        val dbBytes = databaseAndLogsBytes(
            dbFile = appContext.getDatabasePath("acoustiq_library.db"),
            filesDir = appContext.filesDir,
        )
        val (freeBytes, totalBytes) = runCatching {
            val stat = StatFs(appContext.filesDir.absolutePath)
            stat.availableBytes to stat.totalBytes
        }.getOrDefault(0L to 0L)

        return StorageUsageSnapshot(
            fetchedBytes = fetched,
            cacheBytes = cache,
            networkCacheBytes = networkCache,
            customTrackBytes = customTrack,
            legacyCropBytes = legacyCrops,
            updatesBytes = updates,
            dbAndAuditBytes = dbBytes,
            deviceFreeBytes = freeBytes,
            deviceTotalBytes = totalBytes,
        )
    }

    fun databaseAndLogsBytes(dbFile: File, filesDir: File): Long {
        val dbParts = listOf(
            dbFile,
            File("${dbFile.absolutePath}-wal"),
            File("${dbFile.absolutePath}-shm"),
        ).sumOf { if (it.isFile) it.length() else 0L }

        val logsAndAudit = filesDir.listFiles()?.sumOf { f ->
            val name = f.name.lowercase(Locale.US)
            if (f.isFile && (name.startsWith("audit_cache") || name.startsWith("crash"))) f.length() else 0L
        } ?: 0L
        return dbParts + logsAndAudit
    }

    fun directoryBytes(target: File): Long {
        if (!target.exists()) return 0L
        if (target.isFile) return target.length()
        return target.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        if (safe == 0L) return "0 B"
        if (safe < 1024L) return "$safe B"
        val kb = safe / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.1f GB", gb)
    }
}
