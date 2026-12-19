package com.clashprojects.acoustiq.forensics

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
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class DuplicateFilter(val label: String) {
    ALL("All"),
    EXACT("Exact"),
    SIMILAR("Similar"),
}

data class DuplicateGroupUi(
    val group: DuplicateGroup,
    val tracksByPath: Map<String, AudioTrack>,
    val auditByPath: Map<String, TrackAuditRecord>,
) {
    val key: String get() = group.key
    val copyCount: Int get() = group.items.size
    val extraCount: Int get() = (group.items.size - 1).coerceAtLeast(0)
    val extraTracks: List<AudioTrack>
        get() = group.items
            .filter { !it.isUserKept }
            .mapNotNull { tracksByPath[it.info.filePath] }
    val representativeTrack: AudioTrack?
        get() = tracksByPath[group.userKeepPath] ?: group.items.firstNotNullOfOrNull { tracksByPath[it.info.filePath] }
}

data class DuplicateSummary(
    val groupCount: Int = 0,
    val exactCount: Int = 0,
    val similarCount: Int = 0,
    val extraCount: Int = 0,
    val reclaimableMb: Float = 0f,
)

/**
 * Coordinates instant duplicate detection across the indexed library, enriched with cached
 * Audit purity scores and MD5 checksums, plus safe Keep selection and extra-copy cleanup.
 */
class DuplicateRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _groups = MutableStateFlow<List<DuplicateGroupUi>>(emptyList())
    val groups: StateFlow<List<DuplicateGroupUi>> = _groups.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _hasScanned = MutableStateFlow(false)
    val hasScanned: StateFlow<Boolean> = _hasScanned.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private var scanJob: Job? = null
    private val userKeepOverrides = LinkedHashMap<String, String>()

    fun scan(
        tracks: List<AudioTrack>,
        auditRecords: Map<String, TrackAuditRecord>,
    ) {
        scanJob?.cancel()
        _isScanning.value = true
        scanJob = scope.launch {
            val found = withContext(Dispatchers.Default) {
                computeGroups(tracks, auditRecords, userKeepOverrides.toMap())
            }
            _groups.value = found
            _hasScanned.value = true
            _isScanning.value = false
        }
    }

    fun selectKeepCopy(groupKey: String, filePath: String) {
        userKeepOverrides[groupKey] = filePath
        _groups.value = _groups.value.map { entry ->
            if (entry.key == groupKey) {
                entry.copy(group = entry.group.withUserSelection(filePath))
            } else {
                entry
            }
        }
    }

    fun computeSummary(items: List<DuplicateGroupUi> = _groups.value): DuplicateSummary {
        var exact = 0
        var similar = 0
        var extras = 0
        var totalMb = 0.0
        for (entry in items) {
            if (entry.group.isMd5Identical) exact++ else similar++
            extras += entry.extraCount
            totalMb += entry.group.wastedMb
        }
        return DuplicateSummary(
            groupCount = items.size,
            exactCount = exact,
            similarCount = similar,
            extraCount = extras,
            reclaimableMb = totalMb.toFloat(),
        )
    }

    fun postCleanupMessage(deletedCount: Int, freedMb: Float) {
        if (deletedCount <= 0) {
            _actionMessage.value = "Could not delete selected files."
            return
        }
        val noun = if (deletedCount == 1) "extra copy" else "extra copies"
        _actionMessage.value = "Removed $deletedCount $noun · freed ${formatMb(freedMb)}"
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    companion object {
        fun buildFlacInfoForDuplicate(
            track: AudioTrack,
            auditRecord: TrackAuditRecord?,
        ): FlacInfo {
            val path = track.filePath.ifBlank { track.uri }
            val fileName = File(path).name.ifBlank { track.title }
            val sizeMb = (track.fileSizeBytes / (1024.0 * 1024.0)).toFloat().coerceAtLeast(0f)
            val durationSec = track.durationMs / 1000.0
            val mins = (durationSec / 60.0).toInt()
            val secs = (durationSec % 60.0).roundToInt()

            val status = when {
                !track.format.isLossless -> ForensicStatus.UNTESTED
                auditRecord == null -> ForensicStatus.UNTESTED
                auditRecord.verdictKind == AuditVerdictKind.GENUINE -> ForensicStatus.GENUINE
                auditRecord.verdictKind == AuditVerdictKind.SUSPICIOUS ||
                    auditRecord.verdictKind == AuditVerdictKind.UNCLEAR -> ForensicStatus.SUSPICIOUS
                auditRecord.verdictKind == AuditVerdictKind.FAKE -> ForensicStatus.FAKE
                else -> ForensicStatus.UNVERIFIED
            }

            return FlacInfo(
                filePath = path,
                fileName = fileName,
                fileSizeMb = sizeMb,
                title = track.title.ifBlank { fileName },
                artist = track.artist.ifBlank { "Unknown Artist" },
                album = track.album.ifBlank { "Unknown Album" },
                albumArtist = track.albumArtist,
                sampleRate = track.sampleRate,
                bitDepth = if (track.format.isLossless) track.bitDepth.coerceAtLeast(16) else 0,
                channels = 2,
                durationSec = durationSec,
                durationStr = String.format(Locale.US, "%dm %02ds", mins, secs),
                bitrateKbps = track.bitrateKbps,
                hasCover = track.hasCover,
                cutoffKhz = (auditRecord?.cutoffHz ?: auditRecord?.reachHz ?: 0f) / 1000.0,
                maxKhz = track.sampleRate / 2000.0,
                score = if (track.format.isLossless) (auditRecord?.purityScore ?: 0) else 0,
                verdict = if (track.format.isLossless) track.format.label else "Lossy",
                status = status,
                isFake24 = auditRecord != null && auditRecord.statedBitDepth > auditRecord.effectiveBitDepth,
                hasLyrics = track.hasLrcSidecar,
                audioMd5 = track.audioMd5?.takeIf { it.isNotBlank() } ?: auditRecord?.audioMd5?.takeIf { it.isNotBlank() },
            )
        }

        fun computeGroups(
            tracks: List<AudioTrack>,
            auditRecords: Map<String, TrackAuditRecord>,
            overrides: Map<String, String>,
        ): List<DuplicateGroupUi> {
            val tracksByPath = LinkedHashMap<String, AudioTrack>(tracks.size)
            val auditByPath = LinkedHashMap<String, TrackAuditRecord>()
            val infos = ArrayList<FlacInfo>(tracks.size)

            for (track in tracks) {
                val path = track.filePath.ifBlank { track.uri }
                if (tracksByPath.containsKey(path)) continue
                tracksByPath[path] = track
                val audit = auditRecords[path] ?: auditRecords[track.uri]
                if (audit != null) auditByPath[path] = audit
                infos += buildFlacInfoForDuplicate(track, audit)
            }

            return DuplicateDetector.findDuplicates(infos)
                .map { rawGroup ->
                    val overridePath = overrides[rawGroup.key]
                    val group = if (overridePath != null && rawGroup.items.any { it.info.filePath == overridePath }) {
                        rawGroup.withUserSelection(overridePath)
                    } else {
                        rawGroup
                    }
                    DuplicateGroupUi(
                        group = group,
                        tracksByPath = tracksByPath,
                        auditByPath = auditByPath,
                    )
                }
                .sortedWith(
                    compareByDescending<DuplicateGroupUi> { it.group.wastedMb }
                        .thenBy { it.group.title.lowercase(Locale.US) },
                )
        }

        fun formatMb(mb: Float): String {
            val tenths = (mb * 10f).roundToInt().coerceAtLeast(0)
            return "${tenths / 10}.${abs(tenths % 10)} MB"
        }
    }
}
