package com.clashprojects.acoustiq.library

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.ContextCompat
import com.clashprojects.acoustiq.forensics.FlacParser
import com.clashprojects.acoustiq.library.db.AudioTrackDao
import com.clashprojects.acoustiq.library.db.AudioTrackEntity
import com.clashprojects.acoustiq.library.db.TrackStamp
import com.clashprojects.acoustiq.playback.MediaDurationResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

sealed class ScanState {
    data object Idle : ScanState()
    data class Scanning(val found: Int) : ScanState()
    data class Done(val added: Int, val updated: Int, val removed: Int) : ScanState()
    data class Error(val message: String) : ScanState()
}

/**
 * MediaStore-backed multi-format audio indexer.
 *
 * Scans device audio via [MediaStore.Audio.Media], applies smart non-music filtering
 * (ringtones, alarms, notifications, short SFX clips), detects `.lrc` sidecars, and
 * performs incremental diff-upserts into Room to keep playlist references intact.
 */
class MediaStoreIndexer(
    context: Context,
    private val trackDao: AudioTrackDao,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val appContext = context.applicationContext
    private val scanMutex = Mutex()
    private var scanJob: Job? = null

    private val _scanState = MutableStateFlow<ScanState>(ScanState.Idle)
    val scanState: StateFlow<ScanState> = _scanState.asStateFlow()

    fun hasAudioPermission(): Boolean {
        val permission = requiredAudioPermission()
        return ContextCompat.checkSelfPermission(appContext, permission) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun triggerScan(): Job {
        scanJob?.cancel()
        val job = scope.launch {
            scanNow()
        }
        scanJob = job
        return job
    }

    suspend fun scanNow(): ScanState = scanMutex.withLock {
        if (!hasAudioPermission()) {
            val error = ScanState.Error("Permission not granted")
            _scanState.value = error
            Log.w(TAG, "Scan aborted: ${requiredAudioPermission()} not granted")
            return error
        }

        _scanState.value = ScanState.Scanning(found = 0)
        return try {
            val existingById = trackDao.getAllTrackStamps().associateBy { it.id }
            val scannedTracks = queryMediaStore(existingById)

            val scannedIds = scannedTracks.mapTo(HashSet(scannedTracks.size)) { it.id }
            val removedIds = existingById.keys.filterNot { it in scannedIds }

            val nowSec = System.currentTimeMillis() / 1000L
            val toUpsert = ArrayList<AudioTrackEntity>()
            var addedCount = 0
            var updatedCount = 0

            for (track in scannedTracks) {
                val prev = existingById[track.id]
                val needsHeaderProbe = prev == null ||
                    prev.dateModified != track.dateModified ||
                    prev.sampleRate <= 0 ||
                    prev.bitDepth <= 0 ||
                    prev.durationMs <= 0L

                if (prev == null) {
                    addedCount++
                    val enriched = enrichTrackSpecs(track)
                    toUpsert += AudioTrackEntity.fromDomain(enriched, indexedAtSeconds = nowSec)
                } else if (needsHeaderProbe || prev.hasLrcSidecar != track.hasLrcSidecar) {
                    updatedCount++
                    val enriched = if (needsHeaderProbe) {
                        enrichTrackSpecs(track)
                    } else {
                        track.copy(
                            sampleRate = prev.sampleRate,
                            bitDepth = prev.bitDepth,
                            genre = prev.genre,
                            year = prev.year,
                            audioMd5 = prev.audioMd5,
                            hasCover = prev.hasCover,
                        )
                    }
                    val preserved = enriched.copy(
                        isLiked = prev.isLiked,
                        playCount = prev.playCount,
                        totalListenedMs = prev.totalListenedMs,
                        skipCount = prev.skipCount,
                        lastPlayedAtMs = prev.lastPlayedAtMs,
                    )
                    toUpsert += AudioTrackEntity.fromDomain(preserved, indexedAtSeconds = nowSec)
                }
            }

            if (toUpsert.isNotEmpty()) {
                toUpsert.chunked(UPSERT_BATCH_SIZE).forEach { batch ->
                    trackDao.upsertAll(batch)
                }
            }
            if (removedIds.isNotEmpty()) {
                removedIds.chunked(DELETE_BATCH_SIZE).forEach { batch ->
                    trackDao.deleteByIds(batch)
                }
            }

            val done = ScanState.Done(
                added = addedCount,
                updated = updatedCount,
                removed = removedIds.size,
            )
            _scanState.value = done
            Log.i(
                TAG,
                "scan done — ${scannedTracks.size} indexed (added=$addedCount, updated=$updatedCount, removed=${removedIds.size})",
            )
            done
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val message = t.message ?: "MediaStore scan failed"
            val error = ScanState.Error(message)
            _scanState.value = error
            Log.e(TAG, "MediaStore scan failed", t)
            error
        }
    }

    private suspend fun queryMediaStore(existingById: Map<Long, TrackStamp>): List<AudioTrack> {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val columns = buildProjection()
        val results = mutableListOf<AudioTrack>()

        appContext.contentResolver.query(
            collection,
            columns,
            null,
            null,
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC",
        )?.use { cursor ->
            val cols = ColumnIndices.from(cursor)

            while (cursor.moveToNext()) {
                currentCoroutineContext().ensureActive()
                val track = readRow(cursor, cols) ?: continue
                results += track
                if (results.size % PROGRESS_STEP == 0) {
                    _scanState.value = ScanState.Scanning(found = results.size)
                }
            }
        }
        return results
    }

    private fun buildProjection(): Array<String> {
        val cols = mutableListOf(
            MediaStore.Audio.Media._ID,
            @Suppress("DEPRECATION") MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_MODIFIED,
            MediaStore.Audio.Media.IS_MUSIC,
            MediaStore.Audio.Media.IS_ALARM,
            MediaStore.Audio.Media.IS_NOTIFICATION,
            MediaStore.Audio.Media.IS_RINGTONE,
            MediaStore.Audio.Media.IS_PODCAST,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            cols += MediaStore.Audio.Media.RELATIVE_PATH
            cols += MediaStore.Audio.Media.IS_AUDIOBOOK
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            cols += MediaStore.Audio.Media.ALBUM_ARTIST
            cols += MediaStore.Audio.Media.DISC_NUMBER
            cols += MediaStore.Audio.Media.CD_TRACK_NUMBER
            cols += MediaStore.Audio.Media.BITRATE
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            cols += MediaStore.Audio.Media.IS_RECORDING
        }
        return cols.toTypedArray()
    }

    private fun readRow(cursor: Cursor, c: ColumnIndices): AudioTrack? {
        if (c.id < 0) return null
        val id = cursor.getLong(c.id)
        val filePath = cursor.stringOrNull(c.data).orEmpty()
        val displayName = cursor.stringOrNull(c.displayName)
            ?: filePath.substringAfterLast('/').takeIf { it.isNotBlank() }
            ?: return null
        val relPath = cursor.stringOrNull(c.relativePath)

        val ext = displayName.substringAfterLast('.', "").lowercase()
        val mimeType = cursor.stringOrNull(c.mimeType)
        if (ext !in AudioFormat.SUPPORTED_EXTENSIONS && !mimeType.orEmpty().startsWith("audio/")) {
            return null
        }

        val durationMs = cursor.longOrDefault(c.duration, 0L)
        val fileSizeBytes = cursor.longOrDefault(c.size, 0L)

        val filterPath = filePath.ifBlank { "${relPath.orEmpty()}/$displayName" }
        val rejectedByFlags = isNonMusicAudio(
            path = filterPath,
            durationMs = durationMs,
            fileSizeBytes = fileSizeBytes,
            isMusic = cursor.boolOrNull(c.isMusic),
            isAlarm = cursor.boolOrFalse(c.isAlarm),
            isNotification = cursor.boolOrFalse(c.isNotification),
            isRingtone = cursor.boolOrFalse(c.isRingtone),
            isPodcast = cursor.boolOrFalse(c.isPodcast),
            isAudiobook = cursor.boolOrFalse(c.isAudiobook),
            isRecording = cursor.boolOrFalse(c.isRecording),
        )
        if (rejectedByFlags) return null

        val format = AudioFormat.fromMimeAndPath(mimeType, filePath.ifBlank { displayName })
        if (format == AudioFormat.OTHER && ext !in AudioFormat.SUPPORTED_EXTENSIONS) {
            return null
        }

        val folderPath = resolveFolderPath(filePath, relPath)
        val rawTrack = cursor.intOrNull(c.cdTrackNumber) ?: cursor.intOrNull(c.track)
        val rawDisc = cursor.intOrNull(c.discNumber)
        val (discNumber, trackNumber) = unpackDiscAndTrack(rawTrack, rawDisc)

        val rawTitle = cursor.stringOrNull(c.title).orEmpty().trim()
        val title = rawTitle.ifEmpty { displayName.substringBeforeLast('.') }
        val artist = cursor.stringOrNull(c.artist).orEmpty()
            .takeUnless { it == "<unknown>" }.orEmpty().ifBlank { "Unknown Artist" }
        val albumArtist = cursor.stringOrNull(c.albumArtist).orEmpty()
            .takeUnless { it == "<unknown>" }.orEmpty().ifBlank { artist }
        val album = cursor.stringOrNull(c.album).orEmpty()
            .takeUnless { it == "<unknown>" }.orEmpty().ifBlank { "Unknown Album" }

        val albumId = cursor.longOrDefault(c.albumId, 0L)
        val artworkUri = if (albumId > 0L) {
            ContentUris.withAppendedId(ALBUM_ART_URI, albumId).toString()
        } else {
            null
        }

        val bitrateBps = cursor.intOrNull(c.bitrate) ?: 0
        val bitrateKbps = when {
            bitrateBps > 0 -> bitrateBps / 1000
            durationMs > 0L && fileSizeBytes > 0L -> ((fileSizeBytes * 8L) / durationMs).toInt()
            else -> 0
        }

        val lrcCandidate = findLrcSidecar(filePath)
        val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)

        return AudioTrack(
            id = id,
            uri = contentUri.toString(),
            filePath = filePath.ifBlank { contentUri.toString() },
            title = title,
            artist = artist,
            albumArtist = albumArtist,
            album = album,
            trackNumber = trackNumber,
            discNumber = discNumber,
            durationMs = durationMs,
            sampleRate = 0,
            bitDepth = 0,
            bitrateKbps = bitrateKbps,
            format = format,
            fileSizeBytes = fileSizeBytes,
            dateModified = cursor.longOrDefault(c.dateModified, 0L),
            folderPath = folderPath,
            albumId = albumId,
            artworkUri = artworkUri,
            hasCover = false,
            hasLrcSidecar = lrcCandidate != null,
            lrcPath = lrcCandidate,
            audioMd5 = null,
        )
    }

    private fun enrichTrackSpecs(track: AudioTrack): AudioTrack {
        var sampleRate = track.sampleRate
        var bitDepth = track.bitDepth
        var durationMs = track.durationMs
        var hasCover = track.hasCover
        var audioMd5 = track.audioMd5
        var bitrateKbps = track.bitrateKbps
        var genre = track.genre
        var year = track.year

        val path = track.filePath
        if (durationMs <= 0L) {
            val probedDuration = runCatching {
                MediaDurationResolver.resolveDurationMs(appContext, path, track.uri)
            }.getOrDefault(0L)
            if (probedDuration > 0L) {
                durationMs = probedDuration
                if (bitrateKbps <= 0 && track.fileSizeBytes > 0L) {
                    bitrateKbps = ((track.fileSizeBytes * 8L) / durationMs).toInt()
                }
            }
        }
        if (track.format == AudioFormat.FLAC && path.isNotBlank() && !path.startsWith("content://")) {
            val file = File(path)
            if (file.isFile) {
                val flacInfo = runCatching {
                    FlacParser.parseMetadataSync(file = file, filePath = path, readCoverBytes = false)
                }.getOrNull()
                if (flacInfo != null && flacInfo.error == null) {
                    if (flacInfo.sampleRate > 0) sampleRate = flacInfo.sampleRate
                    if (flacInfo.bitDepth > 0) bitDepth = flacInfo.bitDepth
                    if (flacInfo.bitrateKbps > 0) bitrateKbps = flacInfo.bitrateKbps
                    hasCover = flacInfo.hasCover
                    audioMd5 = flacInfo.audioMd5
                }
            }
        }

        if (sampleRate <= 0 || bitDepth <= 0) {
            val extractor = MediaExtractor()
            try {
                if (track.uri.startsWith("content://")) {
                    extractor.setDataSource(appContext, Uri.parse(track.uri), null)
                } else if (path.isNotBlank() && File(path).isFile) {
                    extractor.setDataSource(path)
                }
                for (i in 0 until extractor.trackCount) {
                    val fmt = extractor.getTrackFormat(i)
                    val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                    if (!mime.startsWith("audio/")) continue
                    if (sampleRate <= 0 && fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        sampleRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    }
                    if (bitDepth <= 0) {
                        bitDepth = when {
                            fmt.containsKey("bits-per-sample") ->
                                fmt.getInteger("bits-per-sample").coerceIn(8, 32)
                            fmt.containsKey(MediaFormat.KEY_PCM_ENCODING) -> when (fmt.getInteger(MediaFormat.KEY_PCM_ENCODING)) {
                                android.media.AudioFormat.ENCODING_PCM_24BIT_PACKED -> 24
                                android.media.AudioFormat.ENCODING_PCM_32BIT,
                                android.media.AudioFormat.ENCODING_PCM_FLOAT -> 32
                                else -> 16
                            }
                            else -> 16
                        }
                    }
                    break
                }
            } catch (_: Exception) {
                // Keep defaults when container cannot be probed
            } finally {
                runCatching { extractor.release() }
            }
        }

        if (genre.isBlank() || year <= 0 || !hasCover) {
            val retriever = MediaMetadataRetriever()
            try {
                if (track.uri.startsWith("content://")) {
                    retriever.setDataSource(appContext, Uri.parse(track.uri))
                } else if (path.isNotBlank() && File(path).isFile) {
                    retriever.setDataSource(path)
                }
                if (genre.isBlank()) {
                    genre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
                        ?.trim()
                        .orEmpty()
                }
                if (year <= 0) {
                    val rawYear = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)?.trim()
                    year = rawYear?.take(4)?.toIntOrNull()?.takeIf { it in 1900..2100 } ?: 0
                }
                if (!hasCover) {
                    hasCover = retriever.embeddedPicture != null
                }
            } catch (_: Exception) {
                // Ignore retriever errors on exotic files
            } finally {
                runCatching { retriever.release() }
            }
        }

        return track.copy(
            durationMs = durationMs,
            sampleRate = sampleRate,
            bitDepth = bitDepth,
            bitrateKbps = bitrateKbps,
            hasCover = hasCover,
            audioMd5 = audioMd5,
            genre = genre,
            year = year,
        )
    }

    private fun resolveFolderPath(filePath: String, relPath: String?): String {
        if (filePath.isNotBlank()) {
            val parent = filePath.substringBeforeLast('/', "")
            if (parent.isNotBlank()) return parent
        }
        val rel = relPath.orEmpty().replace('\\', '/').trim('/')
        return if (rel.isNotBlank()) "/storage/emulated/0/$rel" else "/storage/emulated/0/Music"
    }

    private fun findLrcSidecar(filePath: String): String? {
        if (filePath.isBlank() || filePath.startsWith("content://")) return null
        val dotIdx = filePath.lastIndexOf('.')
        if (dotIdx <= filePath.lastIndexOf('/')) return null
        val lrcPath = filePath.substring(0, dotIdx) + ".lrc"
        return lrcPath.takeIf { runCatching { File(it).isFile }.getOrDefault(false) }
    }

    private class ColumnIndices(
        val id: Int,
        val data: Int,
        val displayName: Int,
        val title: Int,
        val artist: Int,
        val album: Int,
        val albumId: Int,
        val track: Int,
        val duration: Int,
        val mimeType: Int,
        val size: Int,
        val dateModified: Int,
        val isMusic: Int,
        val isAlarm: Int,
        val isNotification: Int,
        val isRingtone: Int,
        val isPodcast: Int,
        val relativePath: Int,
        val isAudiobook: Int,
        val albumArtist: Int,
        val discNumber: Int,
        val cdTrackNumber: Int,
        val bitrate: Int,
        val isRecording: Int,
    ) {
        companion object {
            fun from(cursor: Cursor): ColumnIndices = ColumnIndices(
                id = cursor.getColumnIndex(MediaStore.Audio.Media._ID),
                data = cursor.getColumnIndex(@Suppress("DEPRECATION") MediaStore.Audio.Media.DATA),
                displayName = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME),
                title = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE),
                artist = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST),
                album = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM),
                albumId = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID),
                track = cursor.getColumnIndex(MediaStore.Audio.Media.TRACK),
                duration = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION),
                mimeType = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE),
                size = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE),
                dateModified = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED),
                isMusic = cursor.getColumnIndex(MediaStore.Audio.Media.IS_MUSIC),
                isAlarm = cursor.getColumnIndex(MediaStore.Audio.Media.IS_ALARM),
                isNotification = cursor.getColumnIndex(MediaStore.Audio.Media.IS_NOTIFICATION),
                isRingtone = cursor.getColumnIndex(MediaStore.Audio.Media.IS_RINGTONE),
                isPodcast = cursor.getColumnIndex(MediaStore.Audio.Media.IS_PODCAST),
                relativePath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else -1,
                isAudiobook = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.IS_AUDIOBOOK)
                } else -1,
                albumArtist = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ARTIST)
                } else -1,
                discNumber = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.DISC_NUMBER)
                } else -1,
                cdTrackNumber = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.CD_TRACK_NUMBER)
                } else -1,
                bitrate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.BITRATE)
                } else -1,
                isRecording = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.IS_RECORDING)
                } else -1,
            )
        }
    }

    companion object {
        private const val TAG = "MediaStoreIndexer"
        private const val MIN_MUSIC_DURATION_MS = 30_000L
        private const val MIN_MUSIC_SIZE_BYTES = 500_000L
        private const val PROGRESS_STEP = 25
        private const val UPSERT_BATCH_SIZE = 200
        private const val DELETE_BATCH_SIZE = 200
        private val ALBUM_ART_URI: Uri = Uri.parse("content://media/external/audio/albumart")

        private val NON_MUSIC_TOKENS = listOf(
            "/ringtones/",
            "/notifications/",
            "/alarms/",
            "/dcim/",
            "/podcasts/",
            "/audiobooks/",
            "/recordings/",
            "/voice recorder/",
            "/voicerecorder/",
            "/soundrecorder/",
            "/call recordings/",
            "/callrecordings/",
            "/whatsapp audio/",
            "/whatsapp voice notes/",
            "/telegram audio/",
        )

        fun requiredAudioPermission(): String =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Manifest.permission.READ_MEDIA_AUDIO
            } else {
                Manifest.permission.READ_EXTERNAL_STORAGE
            }

        internal fun isNonMusicAudio(
            path: String,
            durationMs: Long,
            fileSizeBytes: Long,
            isMusic: Boolean?,
            isAlarm: Boolean,
            isNotification: Boolean,
            isRingtone: Boolean,
            isPodcast: Boolean,
            isAudiobook: Boolean,
            isRecording: Boolean,
        ): Boolean {
            if (isMusic == false || isAlarm || isNotification || isRingtone || isPodcast || isAudiobook || isRecording) {
                return true
            }
            val norm = "/" + path.replace('\\', '/').lowercase().trimStart('/')
            if (NON_MUSIC_TOKENS.any { token -> norm.contains(token) }) return true
            if (durationMs in 1 until MIN_MUSIC_DURATION_MS) return true
            if (fileSizeBytes in 1 until MIN_MUSIC_SIZE_BYTES && durationMs <= 0L) return true
            return false
        }

        internal fun unpackDiscAndTrack(rawTrack: Int?, explicitDisc: Int?): Pair<Int, Int> {
            val safeExplicitDisc = explicitDisc?.takeIf { it > 0 }
            val safeTrack = rawTrack?.takeIf { it > 0 } ?: return (safeExplicitDisc ?: 1) to 0
            return if (safeExplicitDisc == null && safeTrack >= 1000) {
                val disc = (safeTrack / 1000).coerceAtLeast(1)
                val track = safeTrack % 1000
                disc to track
            } else {
                (safeExplicitDisc ?: 1) to safeTrack
            }
        }
    }
}

private fun Cursor.stringOrNull(col: Int): String? =
    if (col >= 0 && !isNull(col)) getString(col) else null

private fun Cursor.intOrNull(col: Int): Int? =
    if (col >= 0 && !isNull(col)) getInt(col) else null

private fun Cursor.longOrDefault(col: Int, default: Long): Long =
    if (col >= 0 && !isNull(col)) getLong(col) else default

private fun Cursor.boolOrNull(col: Int): Boolean? =
    if (col >= 0 && !isNull(col)) getInt(col) != 0 else null

private fun Cursor.boolOrFalse(col: Int): Boolean =
    col >= 0 && !isNull(col) && getInt(col) != 0
