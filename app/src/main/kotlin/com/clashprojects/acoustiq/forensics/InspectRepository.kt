package com.clashprojects.acoustiq.forensics

import android.content.ContentValues
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.clashprojects.acoustiq.library.AudioFormat
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.lyrics.ContainerLyricsReader
import com.clashprojects.acoustiq.lyrics.LyricsDocument
import com.clashprojects.acoustiq.ui.components.TrackArtworkLoader
import com.clashprojects.acoustiq.ui.components.toArtworkModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface TrackInspectState {
    data object Idle : TrackInspectState

    data class Scanning(
        val track: AudioTrack,
        val decodedMs: Long,
        val totalMs: Long,
        val speedMultiplier: Float,
        val previewGrid: ByteArray?,
    ) : TrackInspectState {
        val progress: Float
            get() = if (totalMs > 0L) (decodedMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f) else 0f
    }

    data class Done(
        val track: AudioTrack,
        val report: WholeTrackReport,
    ) : TrackInspectState

    data class Failed(
        val track: AudioTrack,
        val message: String,
    ) : TrackInspectState
}

sealed interface IntegrityVerifyState {
    data object Idle : IntegrityVerifyState
    data object Running : IntegrityVerifyState
    data class Complete(val result: IntegrityCheckResult) : IntegrityVerifyState
}

sealed interface ExportPreviewState {
    data object None : ExportPreviewState

    data class Cover(
        val trackTitle: String,
        val bytes: ByteArray,
        val widthPx: Int,
        val heightPx: Int,
        val ext: String,
        val mime: String,
        val fileStem: String,
    ) : ExportPreviewState

    data class Lyrics(
        val trackTitle: String,
        val content: String,
        val isSynced: Boolean,
        val ext: String,
        val fileStem: String,
    ) : ExportPreviewState
}

/**
 * Coordinates single-track whole-file inspection, caching, integrity checks, and cover/lyrics exports.
 */
class InspectRepository(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val reportCache = object : LinkedHashMap<String, WholeTrackReport>(48, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, WholeTrackReport>?): Boolean =
            size > 40
    }

    private val _trackState = MutableStateFlow<TrackInspectState>(TrackInspectState.Idle)
    val trackState: StateFlow<TrackInspectState> = _trackState.asStateFlow()

    private val _integrityState = MutableStateFlow<IntegrityVerifyState>(IntegrityVerifyState.Idle)
    val integrityState: StateFlow<IntegrityVerifyState> = _integrityState.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _exportPreview = MutableStateFlow<ExportPreviewState>(ExportPreviewState.None)
    val exportPreview: StateFlow<ExportPreviewState> = _exportPreview.asStateFlow()

    private var scanJob: Job? = null
    private var integrityJob: Job? = null

    fun inspectTrack(track: AudioTrack, forceRescan: Boolean = false) {
        val key = cacheKey(track)
        scanJob?.cancel()
        integrityJob?.cancel()
        _integrityState.value = IntegrityVerifyState.Idle
        _exportPreview.value = ExportPreviewState.None
        _actionMessage.value = null

        if (!forceRescan) {
            val cached = synchronized(reportCache) { reportCache[key] }
            if (cached != null) {
                _trackState.value = TrackInspectState.Done(track, cached)
                return
            }
        }

        val startedMs = SystemClock.elapsedRealtime()
        val initialTotal = track.durationMs.coerceAtLeast(1_000L)
        _trackState.value = TrackInspectState.Scanning(
            track = track,
            decodedMs = 0L,
            totalMs = initialTotal,
            speedMultiplier = 0f,
            previewGrid = null,
        )

        scanJob = scope.launch {
            val report = WholeTrackDecoder.analyzeTrack(appContext, track) { decodedMs, totalMs, preview ->
                val elapsed = (SystemClock.elapsedRealtime() - startedMs).coerceAtLeast(1L)
                val speed = decodedMs.toFloat() / elapsed.toFloat()
                _trackState.value = TrackInspectState.Scanning(
                    track = track,
                    decodedMs = decodedMs,
                    totalMs = totalMs,
                    speedMultiplier = speed,
                    previewGrid = preview,
                )
            }

            if (report != null) {
                synchronized(reportCache) { reportCache[key] = report }
                _trackState.value = TrackInspectState.Done(track, report)
            } else {
                _trackState.value = TrackInspectState.Failed(
                    track = track,
                    message = "Could not decode this audio file. It may be unsupported or corrupt.",
                )
            }
        }
    }

    fun cancelTrackScan() {
        scanJob?.cancel()
        scanJob = null
        _trackState.value = TrackInspectState.Idle
        _integrityState.value = IntegrityVerifyState.Idle
        _exportPreview.value = ExportPreviewState.None
    }

    fun clearActiveTrack() {
        cancelTrackScan()
        _actionMessage.value = null
    }

    fun dismissIntegrityResult() {
        _integrityState.value = IntegrityVerifyState.Idle
    }

    fun dismissExportPreview() {
        _exportPreview.value = ExportPreviewState.None
    }

    fun verifyActiveIntegrity() {
        val current = _trackState.value as? TrackInspectState.Done ?: return
        integrityJob?.cancel()
        _integrityState.value = IntegrityVerifyState.Running
        integrityJob = scope.launch {
            val result = WholeTrackDecoder.verifyIntegrity(
                context = appContext,
                track = current.track,
                storedMd5 = current.report.audioMd5,
            )
            _integrityState.value = IntegrityVerifyState.Complete(result)
        }
    }

    fun prepareCoverPreview(track: AudioTrack) {
        scope.launch {
            _actionMessage.value = null
            val bytes = withContext(Dispatchers.IO) {
                TrackArtworkLoader.extractBytes(appContext, track.toArtworkModel())
            }
            if (bytes == null || bytes.isEmpty()) {
                _actionMessage.value = "No embedded cover found in this track."
                return@launch
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val isPng = bytes.size >= 4 &&
                bytes[0] == 0x89.toByte() &&
                bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() &&
                bytes[3] == 0x47.toByte()
            _exportPreview.value = ExportPreviewState.Cover(
                trackTitle = track.title,
                bytes = bytes,
                widthPx = bounds.outWidth.coerceAtLeast(0),
                heightPx = bounds.outHeight.coerceAtLeast(0),
                ext = if (isPng) "png" else "jpg",
                mime = if (isPng) "image/png" else "image/jpeg",
                fileStem = sanitizeFileStem(track.title),
            )
        }
    }

    fun confirmCoverExport(preview: ExportPreviewState.Cover) {
        scope.launch {
            val fileName = "${preview.fileStem}_cover.${preview.ext}"
            val savedPath = withContext(Dispatchers.IO) {
                saveBytesToPublicFolder(
                    context = appContext,
                    bytes = preview.bytes,
                    fileName = fileName,
                    mimeType = preview.mime,
                    isImage = true,
                )
            }
            _exportPreview.value = ExportPreviewState.None
            _actionMessage.value = if (savedPath != null) {
                "Saved cover to $savedPath"
            } else {
                "Could not save cover image to Pictures."
            }
        }
    }

    fun prepareLyricsPreview(track: AudioTrack) {
        scope.launch {
            _actionMessage.value = null
            val doc = ContainerLyricsReader.loadForTrack(appContext, track)
            val content = when (doc) {
                is LyricsDocument.Synced -> buildLrcText(doc)
                is LyricsDocument.Unsynced -> doc.lines.joinToString("\n")
                LyricsDocument.Empty -> null
            }
            if (content.isNullOrBlank()) {
                _actionMessage.value = "No embedded or sidecar lyrics found for this track."
                return@launch
            }
            val synced = doc is LyricsDocument.Synced
            _exportPreview.value = ExportPreviewState.Lyrics(
                trackTitle = track.title,
                content = content,
                isSynced = synced,
                ext = if (synced) "lrc" else "txt",
                fileStem = sanitizeFileStem(track.title),
            )
        }
    }

    fun confirmLyricsExport(preview: ExportPreviewState.Lyrics) {
        scope.launch {
            val fileName = "${preview.fileStem}.${preview.ext}"
            val savedPath = withContext(Dispatchers.IO) {
                saveBytesToPublicFolder(
                    context = appContext,
                    bytes = preview.content.toByteArray(Charsets.UTF_8),
                    fileName = fileName,
                    mimeType = if (preview.isSynced) "application/lrc" else "text/plain",
                    isImage = false,
                )
            }
            _exportPreview.value = ExportPreviewState.None
            _actionMessage.value = if (savedPath != null) {
                "Saved lyrics to $savedPath"
            } else {
                "Could not save lyrics file to Downloads."
            }
        }
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun cacheReport(track: AudioTrack, report: WholeTrackReport) {
        val key = cacheKey(track)
        synchronized(reportCache) { reportCache[key] = report }
    }

    fun getCachedReport(track: AudioTrack): WholeTrackReport? {
        val key = cacheKey(track)
        return synchronized(reportCache) { reportCache[key] }
    }

    fun buildTrackFromFile(file: File): AudioTrack {
        val format = AudioFormat.fromMimeAndPath(null, file.name)
        val flacMeta = if (format == AudioFormat.FLAC) {
            FlacParser.parseMetadataSync(file, readCoverBytes = false)
        } else {
            null
        }
        return AudioTrack(
            id = -file.absolutePath.hashCode().toLong(),
            uri = Uri.fromFile(file).toString(),
            filePath = file.absolutePath,
            title = flacMeta?.title ?: file.nameWithoutExtension,
            artist = flacMeta?.artist ?: "Unknown Artist",
            albumArtist = flacMeta?.albumArtist ?: "",
            album = flacMeta?.album ?: "Unknown Album",
            trackNumber = 0,
            discNumber = 0,
            durationMs = ((flacMeta?.durationSec ?: 0.0) * 1000.0).toLong(),
            sampleRate = flacMeta?.sampleRate ?: 0,
            bitDepth = flacMeta?.bitDepth ?: 16,
            bitrateKbps = flacMeta?.bitrateKbps ?: 0,
            format = format,
            fileSizeBytes = file.length(),
            dateModified = file.lastModified(),
            folderPath = file.parentFile?.absolutePath ?: "",
            hasCover = flacMeta?.hasCover ?: false,
            hasLrcSidecar = flacMeta?.hasLyrics ?: false,
            audioMd5 = flacMeta?.audioMd5,
        )
    }

    fun fileNameOf(uri: Uri): String = runCatching {
        appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/').orEmpty()

    fun buildTrackFromUri(uri: Uri): AudioTrack {
        var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "Audio File"
        var sizeBytes = 0L
        runCatching {
            appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                    if (sizeIdx >= 0) sizeBytes = cursor.getLong(sizeIdx)
                }
            }
        }
        val format = AudioFormat.fromMimeAndPath(appContext.contentResolver.getType(uri), displayName)
        return AudioTrack(
            id = -uri.toString().hashCode().toLong(),
            uri = uri.toString(),
            filePath = "",
            title = displayName.substringBeforeLast('.').ifBlank { displayName },
            artist = "System File",
            albumArtist = "",
            album = format.label,
            trackNumber = 0,
            discNumber = 0,
            durationMs = 0L,
            sampleRate = 0,
            bitDepth = 16,
            bitrateKbps = 0,
            format = format,
            fileSizeBytes = sizeBytes,
            dateModified = System.currentTimeMillis(),
            folderPath = "",
        )
    }

    private fun buildLrcText(doc: LyricsDocument.Synced): String = buildString {
        for (line in doc.lines) {
            val totalMs = line.startMs.coerceAtLeast(0L)
            val mins = totalMs / 60_000L
            val secs = (totalMs % 60_000L) / 1_000L
            val centis = (totalMs % 1_000L) / 10L
            append('[')
            append(mins.toString().padStart(2, '0'))
            append(':')
            append(secs.toString().padStart(2, '0'))
            append('.')
            append(centis.toString().padStart(2, '0'))
            append(']')
            append(line.text)
            append('\n')
        }
    }

    private fun cacheKey(track: AudioTrack): String =
        "${track.uri}|${track.filePath}|${track.dateModified}"

    private fun sanitizeFileStem(raw: String): String =
        raw.replace(Regex("""[^a-zA-Z0-9._-]+"""), "_").trim('_').ifBlank { "acoustiq_track" }
}

/**
 * Shared MediaStore helper saving exported artwork to Pictures/AcoustiQ or files to Downloads/AcoustiQ.
 */
internal fun saveBytesToPublicFolder(
    context: Context,
    bytes: ByteArray,
    fileName: String,
    mimeType: String,
    isImage: Boolean,
): String? = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val subFolder = if (isImage) {
            "${Environment.DIRECTORY_PICTURES}/AcoustiQ"
        } else {
            "${Environment.DIRECTORY_DOWNLOADS}/AcoustiQ"
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, subFolder)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val collection = if (isImage) {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        } else {
            MediaStore.Downloads.EXTERNAL_CONTENT_URI
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(collection, values) ?: return@runCatching null
        try {
            resolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
            } ?: return@runCatching null
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (t: Throwable) {
            resolver.delete(uri, null, null)
            throw t
        }
        "$subFolder/$fileName"
    } else {
        @Suppress("DEPRECATION")
        val baseDir = Environment.getExternalStoragePublicDirectory(
            if (isImage) Environment.DIRECTORY_PICTURES else Environment.DIRECTORY_DOWNLOADS,
        )
        val targetDir = File(baseDir, "AcoustiQ").apply { mkdirs() }
        val outFile = File(targetDir, fileName)
        outFile.writeBytes(bytes)
        "${targetDir.name}/$fileName"
    }
}.getOrNull()
