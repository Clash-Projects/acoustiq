package com.clashprojects.acoustiq.ui.components

import android.content.Context
import android.graphics.BitmapFactory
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
import com.clashprojects.acoustiq.online.CoverOrigin
import com.clashprojects.acoustiq.online.MediaOverrideStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Buffer
import java.io.File

data class TrackArtworkModel(
    val trackId: Long,
    val contentUri: String,
    val filePath: String,
    val mediaStoreArtUri: String?,
    val revision: Int = 0,
)

fun AudioTrack.toArtworkModel(): TrackArtworkModel = TrackArtworkModel(
    trackId = id,
    contentUri = uri,
    filePath = filePath,
    mediaStoreArtUri = artworkUri,
    revision = MediaOverrideStore.coverRevision(id),
)

private class TrackArtworkKeyer : Keyer<TrackArtworkModel> {
    override fun key(data: TrackArtworkModel, options: Options): String =
        "track_art_${data.trackId}_${data.filePath.hashCode()}_r${data.revision}"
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
 * Shared Coil [ImageLoader] that strictly resolves per-file embedded artwork (and leaf-folder
 * cover images only when a track actually sits inside its own dedicated album directory),
 * preventing Android MediaStore shared-album_id thumbnail collisions across folders.
 */
object TrackArtworkLoader {
    @Volatile
    private var loader: ImageLoader? = null

    private val GENERIC_ALBUM_NAMES = setOf(
        "music",
        "download",
        "downloads",
        "unknown album",
        "unknown",
        "audio",
        "songs",
        "songsss",
        "new folder",
    )

    private val GENERIC_FOLDER_NAMES = setOf(
        "music",
        "download",
        "downloads",
        "0",
        "emulated",
        "storage",
        "songsss",
        "songs",
    )

    private val FOLDER_ART_CANDIDATES = listOf(
        "cover.jpg",
        "cover.jpeg",
        "cover.png",
        "folder.jpg",
        "folder.jpeg",
        "folder.png",
        "front.jpg",
        "front.png",
    )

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
                        .directory(File(appContext.cacheDir, "track_artwork_cache_v2"))
                        .maxSizeBytes(64L * 1024L * 1024L)
                        .build()
                }
                .crossfade(true)
                .build()
                .also { loader = it }
        }
    }

    data class CoverInspection(
        val origin: CoverOrigin,
        val bytes: ByteArray?,
        val widthPx: Int,
        val heightPx: Int,
    )

    /** Resolves cover bytes in priority order: Custom -> Embedded -> Folder -> Online-fetched. */
    suspend fun extractBytes(
        context: Context,
        data: TrackArtworkModel,
    ): ByteArray? = withContext(Dispatchers.IO) {
        MediaOverrideStore.readCustomCoverBytes(context, data.trackId)
            ?: extractEmbeddedFlac(data.filePath)
            ?: extractEmbeddedWithRetriever(context, data)
            ?: extractLocalFolderCover(data.filePath)
            ?: MediaOverrideStore.readOnlineCoverBytes(context, data.trackId)
    }

    /** Reads current cover source and pixel dimensions for the Cover & lyrics sheet. */
    suspend fun inspectCover(
        context: Context,
        track: AudioTrack,
    ): CoverInspection = withContext(Dispatchers.IO) {
        val model = track.toArtworkModel()
        val (origin, bytes) = MediaOverrideStore.readCustomCoverBytes(context, track.id)?.let {
            MediaOverrideStore.customCoverOrigin(context, track.id) to it
        }
            ?: extractEmbeddedFlac(model.filePath)?.let { CoverOrigin.EMBEDDED to it }
            ?: extractEmbeddedWithRetriever(context, model)?.let { CoverOrigin.EMBEDDED to it }
            ?: extractLocalFolderCover(model.filePath)?.let { CoverOrigin.FOLDER to it }
            ?: MediaOverrideStore.readOnlineCoverBytes(context, track.id)?.let { CoverOrigin.ONLINE_FETCHED to it }
            ?: (CoverOrigin.NONE to null)
        val (w, h) = if (bytes != null) decodeDimensions(bytes) else (0 to 0)
        CoverInspection(origin = origin, bytes = bytes, widthPx = w, heightPx = h)
    }

    /** Clears Coil thumbnail memory/disk cache without touching permanent covers or playlists. */
    fun clearThumbnailCache(context: Context) {
        val appContext = context.applicationContext
        loader?.memoryCache?.clear()
        runCatching { loader?.diskCache?.clear() }
        runCatching { File(appContext.cacheDir, "track_artwork_cache_v2").deleteRecursively() }
        runCatching { File(appContext.cacheDir, "browser_covers").deleteRecursively() }
    }

    fun decodeDimensions(bytes: ByteArray): Pair<Int, Int> {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) }
        return opts.outWidth.coerceAtLeast(0) to opts.outHeight.coerceAtLeast(0)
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

    private fun extractLocalFolderCover(filePath: String): ByteArray? {
        if (filePath.isBlank() || filePath.startsWith("content://")) return null
        val parent = File(filePath).parentFile ?: return null
        val dirName = parent.name.trim().lowercase()
        if (dirName.isBlank() || dirName in GENERIC_FOLDER_NAMES || dirName in GENERIC_ALBUM_NAMES) {
            return null
        }
        val audioSiblings = parent.listFiles()?.count { file ->
            file.isFile && file.extension.lowercase() in setOf(
                "flac", "wav", "alac", "aiff", "mp3", "m4a", "aac", "opus", "ogg", "dsf", "dff",
            )
        } ?: 0
        // Shared dump folders with unrelated singles must not inherit a stray folder.jpg
        if (audioSiblings > 25) return null

        for (candidate in FOLDER_ART_CANDIDATES) {
            val img = File(parent, candidate)
            if (img.isFile && img.length() in 512L..(8L * 1024L * 1024L)) {
                return runCatching { img.readBytes() }.getOrNull()
            }
        }
        return null
    }
}
