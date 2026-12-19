package com.clashprojects.acoustiq.forensics

import android.content.Context
import android.os.SystemClock
import com.clashprojects.acoustiq.library.AudioFormat
import com.clashprojects.acoustiq.library.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Coordinates batch lossless auditing (`Inspect -> Audit`), persistent on-device cache,
 * single-track re-auditing, and direct CSV report exports to Downloads/AcoustiQ.
 */
class AuditRepository(
    context: Context,
    private val inspectRepository: InspectRepository,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val cacheFile = File(appContext.filesDir, CACHE_FILE_NAME)

    private val _records = MutableStateFlow<Map<String, TrackAuditRecord>>(emptyMap())
    val records: StateFlow<Map<String, TrackAuditRecord>> = _records.asStateFlow()

    private val _runState = MutableStateFlow<AuditRunState>(AuditRunState.Idle)
    val runState: StateFlow<AuditRunState> = _runState.asStateFlow()

    private val _sourceLabel = MutableStateFlow("Library")
    val sourceLabel: StateFlow<String> = _sourceLabel.asStateFlow()

    private val _lossySkipped = MutableStateFlow(0)
    val lossySkipped: StateFlow<Int> = _lossySkipped.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private var auditJob: Job? = null

    init {
        scope.launch {
            val loaded = withContext(Dispatchers.IO) { readCacheFromDisk() }
            if (loaded != null) {
                _sourceLabel.value = loaded.sourceLabel
                _lossySkipped.value = loaded.lossySkipped
                _records.value = loaded.records
            }
        }
    }

    fun startLibraryAudit(
        allTracks: List<AudioTrack>,
        mode: AuditScanMode,
        forceRescan: Boolean = false,
    ) {
        val lossless = allTracks.filter { it.format.isLossless }
        val skipped = (allTracks.size - lossless.size).coerceAtLeast(0)
        runAuditBatch(
            losslessTracks = lossless,
            lossySkippedCount = skipped,
            label = "Library",
            mode = mode,
            forceRescan = forceRescan,
        )
    }

    fun startFolderAudit(
        dir: File,
        label: String,
        mode: AuditScanMode,
        forceRescan: Boolean = false,
    ) {
        auditJob?.cancel()
        _actionMessage.value = null
        auditJob = scope.launch {
            val discovered = withContext(Dispatchers.IO) { scanDirectoryAudio(dir) }
            if (discovered.lossless.isEmpty()) {
                _actionMessage.value = "No lossless audio files found in $label."
                _runState.value = AuditRunState.Idle
                return@launch
            }
            runAuditBatchInternal(
                losslessTracks = discovered.lossless,
                lossySkippedCount = discovered.lossyCount,
                label = label,
                mode = mode,
                forceRescan = forceRescan,
            )
        }
    }

    fun cancelAudit() {
        auditJob?.cancel()
        auditJob = null
        _runState.value = AuditRunState.Idle
    }

    fun rescanSingleTrack(track: AudioTrack, mode: AuditScanMode) {
        if (_runState.value is AuditRunState.Scanning) return
        val key = AuditHelpers.trackKey(track)
        _actionMessage.value = null
        _runState.value = AuditRunState.Scanning(
            sourceLabel = _sourceLabel.value,
            mode = mode,
            completedCount = 0,
            totalCount = 1,
            currentTitle = track.title,
            currentArtist = track.artist,
            etaSeconds = mode.estSecondsPerTrack.roundToInt().coerceAtLeast(1),
        )
        auditJob = scope.launch {
            val record = analyzeSingle(track, key, mode)
            val updated = _records.value.toMutableMap()
            updated[key] = record
            _records.value = updated
            withContext(Dispatchers.IO) {
                writeCacheToDisk(updated, _sourceLabel.value, _lossySkipped.value)
            }
            _runState.value = AuditRunState.Idle
        }
    }

    fun removeRecordForTrack(track: AudioTrack) {
        val key = AuditHelpers.trackKey(track)
        if (!_records.value.containsKey(key)) return
        val updated = _records.value.toMutableMap().apply { remove(key) }
        _records.value = updated
        scope.launch {
            withContext(Dispatchers.IO) {
                writeCacheToDisk(updated, _sourceLabel.value, _lossySkipped.value)
            }
        }
    }

    fun exportCsv() {
        val list = _records.value.values.sortedWith(
            compareBy<TrackAuditRecord> {
                when (it.verdictKind) {
                    AuditVerdictKind.FAKE, AuditVerdictKind.ERROR -> 0
                    AuditVerdictKind.SUSPICIOUS, AuditVerdictKind.UNCLEAR -> 1
                    AuditVerdictKind.GENUINE -> 2
                }
            }.thenBy { it.purityScore }.thenBy { it.title.lowercase(Locale.US) },
        )
        if (list.isEmpty()) {
            _actionMessage.value = "Run an audit before saving a CSV report."
            return
        }
        scope.launch {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
            val fileName = "AcoustiQ_Audit_$stamp.csv"
            val csvBytes = withContext(Dispatchers.Default) {
                AuditHelpers.buildCsv(list).toByteArray(Charsets.UTF_8)
            }
            val savedPath = withContext(Dispatchers.IO) {
                saveBytesToPublicFolder(
                    context = appContext,
                    bytes = csvBytes,
                    fileName = fileName,
                    mimeType = "text/csv",
                    isImage = false,
                )
            }
            _actionMessage.value = if (savedPath != null) {
                "Saved report to $savedPath"
            } else {
                "Could not save CSV report to Downloads."
            }
        }
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    private fun runAuditBatch(
        losslessTracks: List<AudioTrack>,
        lossySkippedCount: Int,
        label: String,
        mode: AuditScanMode,
        forceRescan: Boolean,
    ) {
        auditJob?.cancel()
        _actionMessage.value = null
        if (losslessTracks.isEmpty()) {
            _sourceLabel.value = label
            _lossySkipped.value = lossySkippedCount
            _actionMessage.value = "No lossless audio files found in $label."
            return
        }
        auditJob = scope.launch {
            runAuditBatchInternal(losslessTracks, lossySkippedCount, label, mode, forceRescan)
        }
    }

    private suspend fun runAuditBatchInternal(
        losslessTracks: List<AudioTrack>,
        lossySkippedCount: Int,
        label: String,
        mode: AuditScanMode,
        forceRescan: Boolean,
    ) {
        _sourceLabel.value = label
        _lossySkipped.value = lossySkippedCount

        val existing = _records.value
        val activeKeys = losslessTracks.mapTo(HashSet()) { AuditHelpers.trackKey(it) }
        val updated = LinkedHashMap<String, TrackAuditRecord>()
        for ((k, v) in existing) {
            if (k in activeKeys) updated[k] = v
        }

        val total = losslessTracks.size
        var completed = 0
        var elapsedTotalMs = 0L
        var newlyScanned = 0

        for (track in losslessTracks) {
            val key = AuditHelpers.trackKey(track)
            val cached = updated[key]
            if (!forceRescan && cached != null && cached.isCacheValidFor(track, mode)) {
                completed++
                continue
            }

            val remaining = (total - completed).coerceAtLeast(1)
            val avgPerTrackSec = if (newlyScanned > 0) {
                (elapsedTotalMs / 1000.0) / newlyScanned
            } else {
                mode.estSecondsPerTrack
            }
            _runState.value = AuditRunState.Scanning(
                sourceLabel = label,
                mode = mode,
                completedCount = completed,
                totalCount = total,
                currentTitle = track.title,
                currentArtist = track.artist,
                etaSeconds = (avgPerTrackSec * remaining).roundToInt().coerceAtLeast(1),
            )

            val trackStart = SystemClock.elapsedRealtime()
            val record = analyzeSingle(track, key, mode)
            elapsedTotalMs += (SystemClock.elapsedRealtime() - trackStart).coerceAtLeast(1L)
            newlyScanned++

            updated[key] = record
            completed++
            _records.value = updated.toMap()

            if (newlyScanned % 5 == 0) {
                val snapshot = updated.toMap()
                withContext(Dispatchers.IO) {
                    writeCacheToDisk(snapshot, label, lossySkippedCount)
                }
            }
        }

        val finalSnapshot = updated.toMap()
        _records.value = finalSnapshot
        withContext(Dispatchers.IO) {
            writeCacheToDisk(finalSnapshot, label, lossySkippedCount)
        }
        if (newlyScanned == 0 && total > 0) {
            _actionMessage.value = "All $total tracks are already up to date"
        } else if (newlyScanned > 0) {
            val noun = if (newlyScanned == 1) "track" else "tracks"
            _actionMessage.value = "Audited $newlyScanned $noun (${mode.label})"
        }
        _runState.value = AuditRunState.Idle
    }

    private suspend fun analyzeSingle(
        track: AudioTrack,
        key: String,
        mode: AuditScanMode,
    ): TrackAuditRecord {
        val report = when (mode) {
            AuditScanMode.QUICK -> WholeTrackDecoder.analyzeTrackQuick(appContext, track)
            AuditScanMode.FULL -> WholeTrackDecoder.analyzeTrack(appContext, track) { _, _, _ -> }
        }
        if (report != null && mode == AuditScanMode.FULL) {
            inspectRepository.cacheReport(track, report)
        }
        return if (report != null) {
            TrackAuditRecord(
                key = key,
                trackId = track.id,
                title = report.title,
                artist = report.artist,
                album = report.album,
                filePath = report.filePath,
                uri = report.uri,
                formatLabel = report.formatLabel,
                sampleRate = report.sampleRate,
                statedBitDepth = report.statedBitDepth,
                effectiveBitDepth = report.effectiveBitDepth,
                bitrateKbps = report.bitrateKbps,
                fileSizeBytes = report.fileSizeBytes,
                dateModified = track.dateModified,
                purityScore = report.purityScore,
                cutoffHz = report.cutoffHz,
                reachHz = report.reachHz,
                verdictKind = AuditHelpers.mapVerdictKind(report.verdictKind),
                verdictTitle = report.verdictTitle,
                verdictDetail = report.verdictDetail,
                audioMd5 = report.audioMd5,
                scanMode = mode,
                auditedAtMs = System.currentTimeMillis(),
            )
        } else {
            TrackAuditRecord(
                key = key,
                trackId = track.id,
                title = track.title.ifBlank { "Unknown Track" },
                artist = track.artist.ifBlank { "Unknown Artist" },
                album = track.album.ifBlank { "Unknown Album" },
                filePath = track.filePath,
                uri = track.uri,
                formatLabel = track.format.label,
                sampleRate = track.sampleRate,
                statedBitDepth = track.bitDepth,
                effectiveBitDepth = track.bitDepth,
                bitrateKbps = track.bitrateKbps,
                fileSizeBytes = track.fileSizeBytes,
                dateModified = track.dateModified,
                purityScore = 0,
                cutoffHz = null,
                reachHz = 0f,
                verdictKind = AuditVerdictKind.ERROR,
                verdictTitle = "Could Not Read File",
                verdictDetail = "The audio stream could not be decoded. It may be damaged or unsupported.",
                audioMd5 = track.audioMd5,
                scanMode = mode,
                auditedAtMs = System.currentTimeMillis(),
            )
        }
    }

    private data class FolderDiscovery(
        val lossless: List<AudioTrack>,
        val lossyCount: Int,
    )

    private fun scanDirectoryAudio(dir: File): FolderDiscovery {
        if (!dir.exists() || !dir.isDirectory) return FolderDiscovery(emptyList(), 0)
        val lossless = ArrayList<AudioTrack>()
        var lossyCount = 0
        runCatching {
            dir.walkTopDown().maxDepth(6).forEach { f ->
                if (!f.isFile) return@forEach
                val ext = f.name.substringAfterLast('.', "").lowercase(Locale.US)
                if (ext !in AudioFormat.SUPPORTED_EXTENSIONS) return@forEach
                val fmt = AudioFormat.fromMimeAndPath(null, f.name)
                when {
                    fmt == AudioFormat.OTHER -> Unit
                    fmt.isLossless -> lossless += inspectRepository.buildTrackFromFile(f)
                    else -> lossyCount++
                }
            }
        }
        return FolderDiscovery(lossless, lossyCount)
    }

    private data class CachedAuditPayload(
        val sourceLabel: String,
        val lossySkipped: Int,
        val records: Map<String, TrackAuditRecord>,
    )

    private fun readCacheFromDisk(): CachedAuditPayload? = runCatching {
        if (!cacheFile.isFile) return@runCatching null
        val root = JSONObject(cacheFile.readText(Charsets.UTF_8))
        val source = root.optString("sourceLabel", "Library")
        val skipped = root.optInt("lossySkipped", 0)
        val arr = root.optJSONArray("records") ?: JSONArray()
        val map = LinkedHashMap<String, TrackAuditRecord>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val key = o.optString("key")
            if (key.isBlank()) continue
            val kind = runCatching { AuditVerdictKind.valueOf(o.optString("verdictKind")) }
                .getOrDefault(AuditVerdictKind.UNCLEAR)
            val mode = runCatching { AuditScanMode.valueOf(o.optString("scanMode")) }
                .getOrDefault(AuditScanMode.QUICK)
            map[key] = TrackAuditRecord(
                key = key,
                trackId = o.optLong("trackId", 0L),
                title = o.optString("title"),
                artist = o.optString("artist"),
                album = o.optString("album"),
                filePath = o.optString("filePath"),
                uri = o.optString("uri"),
                formatLabel = o.optString("formatLabel", "FLAC"),
                sampleRate = o.optInt("sampleRate", 44_100),
                statedBitDepth = o.optInt("statedBitDepth", 16),
                effectiveBitDepth = o.optInt("effectiveBitDepth", 16),
                bitrateKbps = o.optInt("bitrateKbps", 0),
                fileSizeBytes = o.optLong("fileSizeBytes", 0L),
                dateModified = o.optLong("dateModified", 0L),
                purityScore = o.optInt("purityScore", 0),
                cutoffHz = if (o.isNull("cutoffHz")) null else o.optDouble("cutoffHz").toFloat(),
                reachHz = o.optDouble("reachHz", 0.0).toFloat(),
                verdictKind = kind,
                verdictTitle = o.optString("verdictTitle"),
                verdictDetail = o.optString("verdictDetail"),
                audioMd5 = o.optString("audioMd5").takeIf { it.isNotBlank() },
                scanMode = mode,
                auditedAtMs = o.optLong("auditedAtMs", 0L),
            )
        }
        CachedAuditPayload(source, skipped, map)
    }.getOrNull()

    private fun writeCacheToDisk(
        records: Map<String, TrackAuditRecord>,
        sourceLabel: String,
        lossySkipped: Int,
    ) {
        runCatching {
            val arr = JSONArray()
            for (r in records.values) {
                arr.put(
                    JSONObject().apply {
                        put("key", r.key)
                        put("trackId", r.trackId)
                        put("title", r.title)
                        put("artist", r.artist)
                        put("album", r.album)
                        put("filePath", r.filePath)
                        put("uri", r.uri)
                        put("formatLabel", r.formatLabel)
                        put("sampleRate", r.sampleRate)
                        put("statedBitDepth", r.statedBitDepth)
                        put("effectiveBitDepth", r.effectiveBitDepth)
                        put("bitrateKbps", r.bitrateKbps)
                        put("fileSizeBytes", r.fileSizeBytes)
                        put("dateModified", r.dateModified)
                        put("purityScore", r.purityScore)
                        if (r.cutoffHz != null) put("cutoffHz", r.cutoffHz.toDouble()) else put("cutoffHz", JSONObject.NULL)
                        put("reachHz", r.reachHz.toDouble())
                        put("verdictKind", r.verdictKind.name)
                        put("verdictTitle", r.verdictTitle)
                        put("verdictDetail", r.verdictDetail)
                        put("audioMd5", r.audioMd5.orEmpty())
                        put("scanMode", r.scanMode.name)
                        put("auditedAtMs", r.auditedAtMs)
                    },
                )
            }
            val root = JSONObject().apply {
                put("sourceLabel", sourceLabel)
                put("lossySkipped", lossySkipped)
                put("records", arr)
            }
            val tmp = File(cacheFile.parentFile, "$CACHE_FILE_NAME.tmp")
            tmp.writeText(root.toString(), Charsets.UTF_8)
            tmp.renameTo(cacheFile)
        }
    }

    companion object {
        private const val CACHE_FILE_NAME = "audit_results_v1.json"
    }
}
