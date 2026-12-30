package com.clashprojects.acoustiq.network

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.Locale

/**
 * Copies cached network audio files permanently into Music/AcoustiQ so they become
 * regular local tracks with working likes, playlists, stats, and offline playback.
 */
object OfflineSaver {
    const val SUBFOLDER_NAME = "AcoustiQ"
    const val RELATIVE_MUSIC_PATH = "Music/$SUBFOLDER_NAME/"

    sealed interface SaveResult {
        val fileName: String
        data class Saved(override val fileName: String, val location: String) : SaveResult
        data class AlreadySaved(override val fileName: String, val location: String) : SaveResult
    }

    fun sanitizeFileName(rawName: String, fallbackExt: String = "audio"): String {
        val strippedPath = rawName.replace('\\', '/').substringAfterLast('/').trim()
        // Parse extension from the raw filename (not URL helper) so literal '?' stays intact.
        val hasDot = '.' in strippedPath && !strippedPath.startsWith('.')
        val rawExt = if (hasDot) {
            strippedPath.substringAfterLast('.')
                .lowercase(Locale.ROOT)
                .filter { it in 'a'..'z' || it in '0'..'9' }
                .take(8)
        } else {
            ""
        }
        val ext = rawExt.ifEmpty { fallbackExt }
        val baseRaw = if (rawExt.isNotEmpty()) strippedPath.substringBeforeLast('.') else strippedPath
        val cleanBase = baseRaw
            .replace("..", "_")
            .map { ch ->
                if (ch.isISOControl() || ch in FORBIDDEN_CHARS) '_' else ch
            }
            .joinToString("")
            .trim()
            .trim('.')
            .take(120)
            .ifBlank { "track" }
        return "$cleanBase.$ext"
    }

    fun mimeTypeFor(fileName: String): String = when (NetworkSharePaths.extensionOf(fileName)) {
        "flac" -> "audio/flac"
        "wav" -> "audio/wav"
        "alac" -> "audio/alac"
        "m4a" -> "audio/mp4"
        "aiff", "aif" -> "audio/aiff"
        "mp3" -> "audio/mpeg"
        "aac" -> "audio/aac"
        "opus" -> "audio/opus"
        "ogg", "oga" -> "audio/ogg"
        "dsf", "dff" -> "application/octet-stream"
        else -> "audio/*"
    }

    fun isAlreadySaved(
        fileName: String,
        expectedSizeBytes: Long,
        existingFiles: Collection<Pair<String, Long>>,
    ): Boolean {
        val target = fileName.lowercase(Locale.ROOT)
        return existingFiles.any { (name, size) ->
            name.lowercase(Locale.ROOT) == target &&
                (expectedSizeBytes <= 0L || size <= 0L || size == expectedSizeBytes)
        }
    }

    suspend fun listSavedFileNames(context: Context): Set<String> = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            queryMediaStoreSaved(context).map { it.first.lowercase(Locale.ROOT) }.toSet()
        } else {
            val dir = legacyDir()
            dir.listFiles()?.filter { it.isFile }?.map { it.name.lowercase(Locale.ROOT) }?.toSet() ?: emptySet()
        }
    }

    suspend fun saveFile(
        context: Context,
        sourceFile: File,
        displayName: String,
        expectedSizeBytes: Long = sourceFile.length(),
    ): Result<SaveResult> = withContext(Dispatchers.IO) {
        runCatching {
            if (!sourceFile.isFile || sourceFile.length() <= 0L) {
                throw IOException("Cached audio file is missing")
            }
            val safeName = sanitizeFileName(displayName, fallbackExt = NetworkSharePaths.extensionOf(sourceFile.name).ifEmpty { "audio" })
            val sizeToMatch = if (expectedSizeBytes > 0L) expectedSizeBytes else sourceFile.length()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                saveViaMediaStore(context.applicationContext, sourceFile, safeName, sizeToMatch)
            } else {
                saveLegacy(context.applicationContext, sourceFile, safeName, sizeToMatch)
            }
        }
    }

    private fun saveViaMediaStore(
        context: Context,
        sourceFile: File,
        safeName: String,
        expectedSize: Long,
    ): SaveResult {
        val existing = queryMediaStoreSaved(context)
        if (isAlreadySaved(safeName, expectedSize, existing)) {
            return SaveResult.AlreadySaved(safeName, "Music/$SUBFOLDER_NAME")
        }
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, safeName)
            put(MediaStore.Audio.Media.MIME_TYPE, mimeTypeFor(safeName))
            put(MediaStore.Audio.Media.RELATIVE_PATH, RELATIVE_MUSIC_PATH)
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("Could not create file in Music/$SUBFOLDER_NAME")
        try {
            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
                out.flush()
            } ?: throw IOException("Could not write saved audio file")

            val publish = ContentValues().apply {
                put(MediaStore.Audio.Media.IS_PENDING, 0)
            }
            resolver.update(uri, publish, null, null)
            return SaveResult.Saved(safeName, "Music/$SUBFOLDER_NAME")
        } catch (err: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw err
        }
    }

    private fun saveLegacy(
        context: Context,
        sourceFile: File,
        safeName: String,
        expectedSize: Long,
    ): SaveResult {
        val dir = legacyDir()
        if (!dir.exists() && !dir.mkdirs()) {
            throw IOException("Could not create Music/$SUBFOLDER_NAME folder")
        }
        val existing = dir.listFiles()?.filter { it.isFile }?.map { it.name to it.length() }.orEmpty()
        if (isAlreadySaved(safeName, expectedSize, existing)) {
            return SaveResult.AlreadySaved(safeName, "Music/$SUBFOLDER_NAME")
        }
        val target = File(dir, safeName)
        val part = File(dir, "$safeName.part")
        try {
            part.outputStream().use { out ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
                out.flush()
            }
            if (!part.renameTo(target)) {
                part.copyTo(target, overwrite = true)
                part.delete()
            }
            MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), arrayOf(mimeTypeFor(safeName)), null)
            return SaveResult.Saved(safeName, "Music/$SUBFOLDER_NAME")
        } catch (err: Throwable) {
            part.delete()
            throw err
        }
    }

    private fun queryMediaStoreSaved(context: Context): List<Pair<String, Long>> {
        val out = ArrayList<Pair<String, Long>>()
        val projection = arrayOf(
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.SIZE,
        )
        val selection = "${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ?"
        val selectionArgs = arrayOf("$RELATIVE_MUSIC_PATH%")
        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                null,
            )?.use { cursor ->
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameCol) ?: continue
                    val size = cursor.getLong(sizeCol)
                    out.add(name to size)
                }
            }
        }
        return out
    }

    @Suppress("DEPRECATION")
    private fun legacyDir(): File =
        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), SUBFOLDER_NAME)

    private val FORBIDDEN_CHARS = setOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')
}
