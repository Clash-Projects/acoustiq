package com.clashprojects.acoustiq.network

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale

/**
 * Bounded LRU temp-file cache under `cacheDir/network_cache/` so Oboe, USB DAC,
 * EQ, DSD, and Inspect all play network tracks with zero C++ decoder changes.
 */
class NetworkTrackCache(
    val rootDir: File,
    val maxBytes: Long = DEFAULT_MAX_BYTES,
) {
    fun cacheFileFor(shareId: String, remotePath: String, fileNameHint: String = remotePath): File {
        val ext = NetworkSharePaths.extensionOf(fileNameHint)
            .filter { it in 'a'..'z' || it in '0'..'9' }
            .take(8)
        val key = sha256Hex("$shareId|$remotePath").take(32)
        val fileName = if (ext.isNotEmpty()) "$key.$ext" else "$key.audio"
        return File(rootDir, fileName)
    }

    fun isCached(shareId: String, remotePath: String, fileNameHint: String = remotePath): Boolean {
        val file = cacheFileFor(shareId, remotePath, fileNameHint)
        return file.isFile && file.length() > 0L
    }

    fun getCachedIfReady(shareId: String, remotePath: String, fileNameHint: String = remotePath): File? {
        val file = cacheFileFor(shareId, remotePath, fileNameHint)
        if (!file.isFile || file.length() <= 0L) return null
        file.setLastModified(System.currentTimeMillis())
        return file
    }

    fun writeStream(
        shareId: String,
        remotePath: String,
        fileNameHint: String,
        input: InputStream,
        expectedBytes: Long = -1L,
        protectPath: String? = null,
        onProgress: ((bytesRead: Long, totalBytes: Long) -> Unit)? = null,
    ): File {
        if (!rootDir.exists() && !rootDir.mkdirs()) {
            throw IOException("Could not create network cache folder")
        }
        val target = cacheFileFor(shareId, remotePath, fileNameHint)
        val partFile = File(rootDir, "${target.name}.${System.nanoTime()}.part")
        var copied = 0L
        try {
            partFile.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                    copied += read
                    onProgress?.invoke(copied, expectedBytes)
                }
                out.flush()
            }
            if (copied <= 0L) {
                throw IOException("Server returned an empty audio file")
            }
            if (target.exists() && !target.delete()) {
                throw IOException("Could not replace cached track")
            }
            if (!partFile.renameTo(target)) {
                partFile.copyTo(target, overwrite = true)
                partFile.delete()
            }
            target.setLastModified(System.currentTimeMillis())
            evictIfNeeded(protectPaths = setOfNotNull(target.absolutePath, protectPath))
            return target
        } catch (t: Throwable) {
            partFile.delete()
            throw t
        }
    }

    fun evictIfNeeded(protectPaths: Set<String> = emptySet()): Long {
        if (!rootDir.isDirectory) return 0L
        val files = rootDir.listFiles()
            ?.filter { it.isFile && !it.name.endsWith(".part") }
            ?.sortedBy { it.lastModified() }
            ?: return 0L
        var total = files.sumOf { it.length() }
        var freed = 0L
        for (file in files) {
            if (total <= maxBytes) break
            if (file.absolutePath in protectPaths) continue
            val len = file.length()
            if (file.delete()) {
                total -= len
                freed += len
            }
        }
        return freed
    }

    fun sizeBytes(): Long {
        if (!rootDir.isDirectory) return 0L
        return rootDir.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
    }

    fun clearAll(protectPath: String? = null): Long {
        if (!rootDir.isDirectory) return 0L
        var freed = 0L
        rootDir.listFiles()?.forEach { file ->
            if (!file.isFile) return@forEach
            if (protectPath != null && file.absolutePath == protectPath) return@forEach
            val len = file.length()
            if (file.delete()) freed += len
        }
        return freed
    }

    private fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            sb.append(String.format(Locale.US, "%02x", b))
        }
        return sb.toString()
    }

    companion object {
        const val CACHE_DIR_NAME = "network_cache"
        const val DEFAULT_MAX_BYTES: Long = 512L * 1024L * 1024L

        fun fromCacheDir(cacheDir: File): NetworkTrackCache =
            NetworkTrackCache(File(cacheDir, CACHE_DIR_NAME))
    }
}
