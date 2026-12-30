package com.clashprojects.acoustiq.online

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File

/**
 * Pure JVM cooldown cache for "not found" online lookups so missing songs
 * are not hammered on every play.
 */
class MediaMissCache(
    private val file: File,
    private val cooldownMs: Long = DEFAULT_COOLDOWN_MS,
) {
    private val lock = Any()
    private val entries = mutableMapOf<String, Long>()
    private var loaded = false

    fun shouldSkip(key: String, nowMs: Long = System.currentTimeMillis()): Boolean = synchronized(lock) {
        ensureLoadedLocked()
        val lastMiss = entries[key] ?: return false
        if (nowMs - lastMiss < cooldownMs) return true
        entries.remove(key)
        saveLocked()
        return false
    }

    fun recordMiss(key: String, nowMs: Long = System.currentTimeMillis()) = synchronized(lock) {
        ensureLoadedLocked()
        entries[key] = nowMs
        saveLocked()
    }

    fun clearKey(key: String) = synchronized(lock) {
        ensureLoadedLocked()
        if (entries.remove(key) != null) saveLocked()
    }

    fun clearAll() = synchronized(lock) {
        entries.clear()
        loaded = true
        runCatching { file.delete() }
    }

    private fun ensureLoadedLocked() {
        if (loaded) return
        loaded = true
        if (!file.isFile) return
        runCatching {
            val json = JSONObject(file.readText(Charsets.UTF_8))
            val keys = json.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val ts = json.optLong(k, 0L)
                if (ts > 0L) entries[k] = ts
            }
        }
    }

    private fun saveLocked() {
        runCatching {
            file.parentFile?.mkdirs()
            val json = JSONObject()
            for ((k, v) in entries) json.put(k, v)
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(json.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(json.toString(), Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    companion object {
        const val DEFAULT_COOLDOWN_MS = 7L * 24L * 60L * 60L * 1000L
    }
}

enum class StoredMediaOrigin {
    CUSTOM,
    /** Online match explicitly picked by the user; overrides embedded/sidecar files while keeping its "Online" label. */
    ONLINE_SELECTED,
    ONLINE_FETCHED,
}

/**
 * Permanent on-device store for custom (user-picked) and online-fetched covers and lyrics.
 * Audio files are never modified; everything lives strictly inside `filesDir`.
 */
object MediaOverrideStore {
    const val ONLINE_ROOT_DIR = "online_media"
    const val CUSTOM_ROOT_DIR = "custom_media"
    const val COVERS_SUBDIR = "covers"
    const val LYRICS_SUBDIR = "lyrics"
    const val ARTISTS_SUBDIR = "artists"
    const val LEGACY_CROPS_DIR = "covers"
    private const val ORIGIN_MARKER_ONLINE = "online"

    private val _coverRevisions = MutableStateFlow<Map<Long, Int>>(emptyMap())
    val coverRevisions: StateFlow<Map<Long, Int>> = _coverRevisions.asStateFlow()

    private val _lyricsRevisions = MutableStateFlow<Map<Long, Int>>(emptyMap())
    val lyricsRevisions: StateFlow<Map<Long, Int>> = _lyricsRevisions.asStateFlow()

    private val _artistRevisions = MutableStateFlow<Map<String, Int>>(emptyMap())
    val artistRevisions: StateFlow<Map<String, Int>> = _artistRevisions.asStateFlow()

    @Volatile
    private var missCacheRef: MediaMissCache? = null

    fun missCache(context: Context): MediaMissCache =
        missCacheRef ?: synchronized(this) {
            missCacheRef ?: MediaMissCache(
                File(onlineRoot(context), "misses.json"),
            ).also { missCacheRef = it }
        }

    fun onlineRoot(context: Context): File = File(context.applicationContext.filesDir, ONLINE_ROOT_DIR)
    fun customRoot(context: Context): File = File(context.applicationContext.filesDir, CUSTOM_ROOT_DIR)
    fun legacyCropsDir(context: Context): File = File(context.applicationContext.filesDir, LEGACY_CROPS_DIR)

    fun customCoverFile(context: Context, trackId: Long): File =
        File(File(customRoot(context), COVERS_SUBDIR), "$trackId.jpg")

    fun customCoverOriginFile(context: Context, trackId: Long): File =
        File(File(customRoot(context), COVERS_SUBDIR), "$trackId.origin")

    fun onlineCoverFile(context: Context, trackId: Long): File =
        File(File(onlineRoot(context), COVERS_SUBDIR), "$trackId.jpg")

    fun customLyricsFile(context: Context, trackId: Long): File =
        File(File(customRoot(context), LYRICS_SUBDIR), "$trackId.lrc")

    fun customLyricsOriginFile(context: Context, trackId: Long): File =
        File(File(customRoot(context), LYRICS_SUBDIR), "$trackId.origin")

    fun onlineLyricsFile(context: Context, trackId: Long): File =
        File(File(onlineRoot(context), LYRICS_SUBDIR), "$trackId.lrc")

    fun customCoverOrigin(context: Context, trackId: Long): CoverOrigin {
        val marker = readTextIfValid(customCoverOriginFile(context, trackId))?.trim()
        return if (marker == ORIGIN_MARKER_ONLINE) CoverOrigin.ONLINE_SELECTED else CoverOrigin.CUSTOM
    }

    fun customLyricsOrigin(context: Context, trackId: Long): LyricsOrigin {
        val marker = readTextIfValid(customLyricsOriginFile(context, trackId))?.trim()
        return if (marker == ORIGIN_MARKER_ONLINE) LyricsOrigin.ONLINE_SELECTED else LyricsOrigin.CUSTOM
    }

    fun coverRevision(trackId: Long): Int = _coverRevisions.value[trackId] ?: 0
    fun lyricsRevision(trackId: Long): Int = _lyricsRevisions.value[trackId] ?: 0
    fun artistRevision(artistKey: String): Int = _artistRevisions.value[artistKey] ?: 0

    fun bumpArtistRevision(artistKey: String) {
        val current = _artistRevisions.value
        _artistRevisions.value = current + (artistKey to ((current[artistKey] ?: 0) + 1))
    }

    fun onlineArtistPhotoFile(context: Context, artistKey: String): File =
        File(File(onlineRoot(context), ARTISTS_SUBDIR), "${ArtistOnlineParsers.artistStorageKey(artistKey)}.jpg")

    fun onlineArtistBioFile(context: Context, artistKey: String): File =
        File(File(onlineRoot(context), ARTISTS_SUBDIR), "${ArtistOnlineParsers.artistStorageKey(artistKey)}.bio.txt")

    fun existingOnlineArtistPhoto(context: Context, artistKey: String): File? =
        onlineArtistPhotoFile(context, artistKey).takeIf { it.isFile && it.length() > 0L }

    fun readOnlineArtistBio(context: Context, artistKey: String): String? =
        readTextIfValid(onlineArtistBioFile(context, artistKey))

    fun saveOnlineArtistPhoto(context: Context, artistKey: String, bytes: ByteArray): Boolean {
        if (bytes.size < 256) return false
        val ok = writeAtomically(onlineArtistPhotoFile(context, artistKey), bytes)
        if (ok) {
            missCache(context).clearKey(artistPhotoMissKey(artistKey))
            bumpArtistRevision(artistKey)
        }
        return ok
    }

    fun saveOnlineArtistBio(context: Context, artistKey: String, bio: String): Boolean {
        val cleaned = bio.trim()
        if (cleaned.isEmpty()) return false
        val ok = writeAtomically(onlineArtistBioFile(context, artistKey), cleaned.toByteArray(Charsets.UTF_8))
        if (ok) {
            missCache(context).clearKey(artistBioMissKey(artistKey))
            bumpArtistRevision(artistKey)
        }
        return ok
    }

    fun clearOnlineArtistMedia(context: Context, artistKey: String) {
        val deletedPhoto = onlineArtistPhotoFile(context, artistKey).delete()
        val deletedBio = onlineArtistBioFile(context, artistKey).delete()
        if (deletedPhoto || deletedBio) bumpArtistRevision(artistKey)
    }

    fun bumpCoverRevision(trackId: Long) {
        val current = _coverRevisions.value
        _coverRevisions.value = current + (trackId to ((current[trackId] ?: 0) + 1))
    }

    fun bumpLyricsRevision(trackId: Long) {
        val current = _lyricsRevisions.value
        _lyricsRevisions.value = current + (trackId to ((current[trackId] ?: 0) + 1))
    }

    fun readCustomCoverBytes(context: Context, trackId: Long): ByteArray? =
        readIfValid(customCoverFile(context, trackId))

    fun readOnlineCoverBytes(context: Context, trackId: Long): ByteArray? =
        readIfValid(onlineCoverFile(context, trackId))

    fun hasCustomCover(context: Context, trackId: Long): Boolean =
        customCoverFile(context, trackId).let { it.isFile && it.length() > 0L }

    fun hasOnlineCover(context: Context, trackId: Long): Boolean =
        onlineCoverFile(context, trackId).let { it.isFile && it.length() > 0L }

    fun readCustomLyrics(context: Context, trackId: Long): String? =
        readTextIfValid(customLyricsFile(context, trackId))

    fun readOnlineLyrics(context: Context, trackId: Long): String? =
        readTextIfValid(onlineLyricsFile(context, trackId))

    fun hasCustomLyrics(context: Context, trackId: Long): Boolean =
        customLyricsFile(context, trackId).let { it.isFile && it.length() > 0L }

    fun hasOnlineLyrics(context: Context, trackId: Long): Boolean =
        onlineLyricsFile(context, trackId).let { it.isFile && it.length() > 0L }

    fun saveCover(
        context: Context,
        trackId: Long,
        bytes: ByteArray,
        origin: StoredMediaOrigin,
    ): Boolean {
        if (bytes.size < 256) return false
        val target = when (origin) {
            StoredMediaOrigin.CUSTOM, StoredMediaOrigin.ONLINE_SELECTED -> customCoverFile(context, trackId)
            StoredMediaOrigin.ONLINE_FETCHED -> onlineCoverFile(context, trackId)
        }
        val ok = writeAtomically(target, bytes)
        if (ok) {
            val originFile = customCoverOriginFile(context, trackId)
            when (origin) {
                StoredMediaOrigin.ONLINE_SELECTED -> writeAtomically(originFile, ORIGIN_MARKER_ONLINE.toByteArray(Charsets.UTF_8))
                StoredMediaOrigin.CUSTOM -> originFile.delete()
                StoredMediaOrigin.ONLINE_FETCHED -> Unit
            }
            missCache(context).clearKey(coverMissKey(trackId))
            bumpCoverRevision(trackId)
        }
        return ok
    }

    fun saveLyrics(
        context: Context,
        trackId: Long,
        text: String,
        origin: StoredMediaOrigin,
    ): Boolean {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return false
        val target = when (origin) {
            StoredMediaOrigin.CUSTOM, StoredMediaOrigin.ONLINE_SELECTED -> customLyricsFile(context, trackId)
            StoredMediaOrigin.ONLINE_FETCHED -> onlineLyricsFile(context, trackId)
        }
        val ok = writeAtomically(target, cleaned.toByteArray(Charsets.UTF_8))
        if (ok) {
            val originFile = customLyricsOriginFile(context, trackId)
            when (origin) {
                StoredMediaOrigin.ONLINE_SELECTED -> writeAtomically(originFile, ORIGIN_MARKER_ONLINE.toByteArray(Charsets.UTF_8))
                StoredMediaOrigin.CUSTOM -> originFile.delete()
                StoredMediaOrigin.ONLINE_FETCHED -> Unit
            }
            missCache(context).clearKey(lyricsMissKey(trackId))
            bumpLyricsRevision(trackId)
        }
        return ok
    }

    fun clearCoverOverrides(context: Context, trackId: Long) {
        val deletedCustom = customCoverFile(context, trackId).delete()
        val deletedMarker = customCoverOriginFile(context, trackId).delete()
        val deletedOnline = onlineCoverFile(context, trackId).delete()
        if (deletedCustom || deletedMarker || deletedOnline) {
            bumpCoverRevision(trackId)
        }
    }

    fun clearLyricsOverrides(context: Context, trackId: Long) {
        val deletedCustom = customLyricsFile(context, trackId).delete()
        val deletedMarker = customLyricsOriginFile(context, trackId).delete()
        val deletedOnline = onlineLyricsFile(context, trackId).delete()
        if (deletedCustom || deletedMarker || deletedOnline) {
            bumpLyricsRevision(trackId)
        }
    }

    fun clearAllOnlineMedia(context: Context): Long {
        val root = onlineRoot(context)
        val freed = directorySizeBytes(root)
        val changedCoverIds = File(root, COVERS_SUBDIR).listFiles()
            ?.mapNotNull { it.nameWithoutExtension.toLongOrNull() }
            .orEmpty()
        val changedLyricsIds = File(root, LYRICS_SUBDIR).listFiles()
            ?.mapNotNull { it.nameWithoutExtension.toLongOrNull() }
            .orEmpty()
        runCatching { root.deleteRecursively() }
        missCache(context).clearAll()
        if (changedCoverIds.isNotEmpty()) {
            val map = _coverRevisions.value.toMutableMap()
            changedCoverIds.forEach { id -> map[id] = (map[id] ?: 0) + 1 }
            _coverRevisions.value = map
        }
        if (changedLyricsIds.isNotEmpty()) {
            val map = _lyricsRevisions.value.toMutableMap()
            changedLyricsIds.forEach { id -> map[id] = (map[id] ?: 0) + 1 }
            _lyricsRevisions.value = map
        }
        if (_artistRevisions.value.isNotEmpty()) {
            _artistRevisions.value = _artistRevisions.value.mapValues { it.value + 1 }
        }
        return freed
    }

    fun clearCustomTrackMedia(context: Context): Long {
        val root = customRoot(context)
        val freed = directorySizeBytes(root)
        val changedCoverIds = File(root, COVERS_SUBDIR).listFiles()
            ?.mapNotNull { it.nameWithoutExtension.toLongOrNull() }
            .orEmpty()
        val changedLyricsIds = File(root, LYRICS_SUBDIR).listFiles()
            ?.mapNotNull { it.nameWithoutExtension.toLongOrNull() }
            .orEmpty()
        runCatching { root.deleteRecursively() }
        if (changedCoverIds.isNotEmpty()) {
            val map = _coverRevisions.value.toMutableMap()
            changedCoverIds.forEach { id -> map[id] = (map[id] ?: 0) + 1 }
            _coverRevisions.value = map
        }
        if (changedLyricsIds.isNotEmpty()) {
            val map = _lyricsRevisions.value.toMutableMap()
            changedLyricsIds.forEach { id -> map[id] = (map[id] ?: 0) + 1 }
            _lyricsRevisions.value = map
        }
        return freed
    }

    fun coverMissKey(trackId: Long): String = "cover_$trackId"
    fun lyricsMissKey(trackId: Long): String = "lyrics_$trackId"
    fun artistPhotoMissKey(artistKey: String): String = "artist_photo_${ArtistOnlineParsers.artistStorageKey(artistKey)}"
    fun artistBioMissKey(artistKey: String): String = "artist_bio_${ArtistOnlineParsers.artistStorageKey(artistKey)}"

    fun directorySizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun readIfValid(file: File): ByteArray? =
        if (file.isFile && file.length() in 1L..(12L * 1024L * 1024L)) {
            runCatching { file.readBytes() }.getOrNull()
        } else {
            null
        }

    private fun readTextIfValid(file: File): String? =
        if (file.isFile && file.length() in 1L..(1024L * 1024L)) {
            runCatching { file.readText(Charsets.UTF_8) }.getOrNull()?.takeIf { it.isNotBlank() }
        } else {
            null
        }

    private fun writeAtomically(target: File, bytes: ByteArray): Boolean = runCatching {
        val parent = target.parentFile ?: return@runCatching false
        parent.mkdirs()
        val temp = File(parent, "${target.name}.tmp")
        temp.writeBytes(bytes)
        if (!temp.renameTo(target)) {
            target.writeBytes(bytes)
            temp.delete()
        }
        true
    }.getOrDefault(false)
}
