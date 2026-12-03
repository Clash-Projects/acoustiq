package com.clashprojects.acoustiq.ui.components

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import coil.ImageLoader
import coil.decode.DataSource
import coil.decode.ImageSource
import coil.disk.DiskCache
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.key.Keyer
import coil.memory.MemoryCache
import coil.request.Options
import com.clashprojects.acoustiq.forensics.FlacParser
import com.clashprojects.acoustiq.library.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Buffer
import java.io.File

data class TrackArtworkModel(
    val trackId: Long,
    val contentUri: String,
    val filePath: String,
    val mediaStoreArtUri: String?,
)

fun AudioTrack.toArtworkModel(): TrackArtworkModel = TrackArtworkModel(
    trackId = id,
    contentUri = uri,
    filePath = filePath,
    mediaStoreArtUri = artworkUri,
)

private class TrackArtworkKeyer : Keyer<TrackArtworkModel> {
    override fun key(data: TrackArtworkModel, options: Options): String =
        "track_art_${data.trackId}_${data.filePath.hashCode()}"
}

private class TrackArtworkFetcher(
    private val context: Context,
    private val data: TrackArtworkModel,
) : Fetcher {

    override suspend fun fetch(): FetchResult? {
        val bytes = TrackArtworkLoader.extractBytes(context, data) ?: return null
        val source = ImageSource(
            source = Buffer().write(bytes),
            context = context,
        )
        return SourceResult(
            source = source,
            mimeType = null,
            dataSource = DataSource.DISK,
        )
    }

    class Factory(private val context: Context) : Fetcher.Factory<TrackArtworkModel> {
        override fun create(
            data: TrackArtworkModel,
            options: Options,
            imageLoader: ImageLoader,
        ): Fetcher = TrackArtworkFetcher(context.applicationContext, data)
    }
}

/**
 * Shared Coil [ImageLoader] that extracts per-file embedded album art first,
 * preventing Android MediaStore shared-album_id thumbnail collisions across folders.
 */
object TrackArtworkLoader {
    @Volatile
    private var loader: ImageLoader? = null

    fun get(context: Context): ImageLoader {
        val appContext = context.applicationContext
        return loader ?: synchronized(this) {
            loader ?: ImageLoader.Builder(appContext)
                .components {
                    add(TrackArtworkKeyer())
                    add(TrackArtworkFetcher.Factory(appContext))
                }
                .memoryCache {
                    MemoryCache.Builder(appContext)
                        .maxSizePercent(0.20)
                        .build()
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(File(appContext.cacheDir, "track_artwork_cache"))
                        .maxSizeBytes(64L * 1024L * 1024L)
                        .build()
                }
                .crossfade(true)
                .build()
                .also { loader = it }
        }
    }

    suspend fun extractBytes(
        context: Context,
        data: TrackArtworkModel,
    ): ByteArray? = withContext(Dispatchers.IO) {
        extractEmbeddedFlac(data.filePath)
            ?: extractEmbeddedWithRetriever(context, data)
            ?: loadMediaStoreArt(context, data.mediaStoreArtUri)
    }

    private suspend fun extractEmbeddedFlac(filePath: String): ByteArray? {
        if (filePath.isBlank() || filePath.startsWith("content://")) return null
        if (!filePath.endsWith(".flac", ignoreCase = true)) return null
        if (!File(filePath).exists()) return null
        return FlacParser.extractCoverBytes(filePath)
    }

    private fun extractEmbeddedWithRetriever(
        context: Context,
        model: TrackArtworkModel,
    ): ByteArray? {
        val retriever = MediaMetadataRetriever()
        return try {
            if (model.contentUri.startsWith("content://")) {
                retriever.setDataSource(context, Uri.parse(model.contentUri))
            } else if (model.filePath.isNotBlank() && File(model.filePath).exists()) {
                retriever.setDataSource(model.filePath)
            } else {
                return null
            }
            retriever.embeddedPicture
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun loadMediaStoreArt(
        context: Context,
        artUri: String?,
    ): ByteArray? {
        if (artUri.isNullOrBlank()) return null
        return runCatching {
            context.contentResolver.openInputStream(Uri.parse(artUri))?.use { it.readBytes() }
        }.getOrNull()
    }
}
