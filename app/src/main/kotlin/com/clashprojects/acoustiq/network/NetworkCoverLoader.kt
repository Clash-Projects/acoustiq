package com.clashprojects.acoustiq.network

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import com.clashprojects.acoustiq.forensics.FlacParser
import com.clashprojects.acoustiq.library.AudioFormat
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.online.OnlineLookupClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Loads lightweight thumbnails for network browser rows:
 * cached temp file -> disk cover cache -> small Range read -> folder cover -> optional online lookup.
 */
class NetworkCoverLoader(
    context: Context,
    private val manager: NetworkShareManager,
) {
    private val appContext = context.applicationContext
    private val coverDir = File(appContext.cacheDir, COVER_CACHE_DIR)
    private val misses = ConcurrentHashMap.newKeySet<String>()
    private val concurrency = Semaphore(3)

    suspend fun loadThumbnail(
        share: NetworkShareConfig,
        entry: NetworkEntry,
        folderCover: NetworkEntry?,
        allowOnlineFallback: Boolean,
        wifiOnly: Boolean,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val key = keyOf(share.id, entry.path)
        val thumbFile = File(coverDir, "$key.img")
        if (thumbFile.isFile && thumbFile.length() > 0L) {
            return@withContext decodeScaled(thumbFile.readBytes())
        }
        if (key in misses) return@withContext null

        concurrency.withPermit {
            if (thumbFile.isFile && thumbFile.length() > 0L) {
                return@withPermit decodeScaled(thumbFile.readBytes())
            }
            val password = manager.store.getPassword(share.id)
            var bytes: ByteArray? = null

            // 1. Reuse already-cached local audio file with zero network requests.
            val localFile = manager.cache.cacheFileFor(share.id, entry.path, entry.displayName)
            if (localFile.isFile && localFile.length() > 0L) {
                bytes = extractFromLocalFile(localFile)
            }

            // 2. Peek only the front of the remote file via Range request.
            if (bytes == null) {
                val prefix = manager.providerFor(share.type)
                    .readByteRange(share, password, entry, offset = 0L, length = RANGE_BYTES)
                    .getOrNull()
                if (prefix != null && prefix.isNotEmpty()) {
                    bytes = NetworkCoverExtractor.extractEmbeddedCover(prefix)
                }
            }

            // 3. Fall back to folder cover art (cover.jpg / folder.jpg / front.jpg).
            if (bytes == null && folderCover != null) {
                val folderKey = keyOf(share.id, folderCover.path)
                val folderFile = File(coverDir, "$folderKey.img")
                bytes = if (folderFile.isFile && folderFile.length() > 0L) {
                    folderFile.readBytes()
                } else {
                    manager.providerFor(share.type)
                        .readSmallBytes(share, password, folderCover, maxBytes = 4L * 1024L * 1024L)
                        .getOrNull()
                        ?.also { writeBytes(folderFile, it) }
                }
            }

            // 4. Optional online fallback only when the user already opted into online lookup.
            if (bytes == null && allowOnlineFallback && OnlineLookupClient.canUseNetwork(appContext, wifiOnly)) {
                val pseudoTrack = buildPseudoTrack(entry)
                val match = OnlineLookupClient.findCover(pseudoTrack)
                if (match != null) {
                    bytes = OnlineLookupClient.downloadBytes(match.imageUrl)
                }
            }

            if (bytes == null || bytes.isEmpty()) {
                misses.add(key)
                return@withPermit null
            }
            val bitmap = decodeScaled(bytes)
            if (bitmap != null) {
                writeBytes(thumbFile, bytes)
            } else {
                misses.add(key)
            }
            bitmap
        }
    }

    fun clearCache(): Long {
        misses.clear()
        if (!coverDir.isDirectory) return 0L
        var freed = 0L
        coverDir.listFiles()?.forEach { f ->
            if (f.isFile) {
                val len = f.length()
                if (f.delete()) freed += len
            }
        }
        return freed
    }

    private suspend fun extractFromLocalFile(file: File): ByteArray? {
        if (file.name.lowercase(Locale.ROOT).endsWith(".flac")) {
            FlacParser.extractCoverBytes(file.absolutePath)?.let { return it }
        }
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.embeddedPicture
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun buildPseudoTrack(entry: NetworkEntry): AudioTrack {
        val base = NetworkSharePaths.displayTitleWithoutExtension(entry.displayName)
        val parts = base.split(" - ", limit = 2)
        val artist = if (parts.size == 2) parts[0].trim() else ""
        val title = if (parts.size == 2) parts[1].trim() else base.trim()
        return AudioTrack(
            id = 0L,
            uri = entry.path,
            filePath = entry.displayName,
            title = title,
            artist = artist,
            albumArtist = artist,
            album = "",
            trackNumber = 0,
            discNumber = 0,
            durationMs = 0L,
            sampleRate = 0,
            bitDepth = 0,
            bitrateKbps = 0,
            format = AudioFormat.fromMimeAndPath(entry.contentType, entry.displayName),
            fileSizeBytes = entry.sizeBytes.coerceAtLeast(0L),
            dateModified = 0L,
            folderPath = "",
        )
    }

    private fun decodeScaled(bytes: ByteArray): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / sample > TARGET_PX * 2 || bounds.outHeight / sample > TARGET_PX * 2) {
            sample *= 2
        }
        BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample },
        )
    }.getOrNull()

    private fun writeBytes(file: File, bytes: ByteArray) {
        runCatching {
            if (!coverDir.exists()) coverDir.mkdirs()
            file.writeBytes(bytes)
        }
    }

    private fun keyOf(shareId: String, remotePath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$shareId|$remotePath".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { String.format(Locale.US, "%02x", it) }.take(32)
    }

    companion object {
        const val COVER_CACHE_DIR = "network_cover_cache"
        private const val RANGE_BYTES = 1024 * 1024
        private const val TARGET_PX = 160
    }
}
