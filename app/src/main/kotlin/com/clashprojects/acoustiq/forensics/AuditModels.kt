package com.clashprojects.acoustiq.forensics

import com.clashprojects.acoustiq.library.AudioTrack
import java.util.Locale
import kotlin.math.roundToInt

enum class AuditScanMode(val label: String, val subtitle: String, val estSecondsPerTrack: Double) {
    QUICK("Quick Scan", "5 slices · ~0.5s / song", 0.5),
    FULL("Full Scan", "Whole song · ~8s / song", 8.0),
}

enum class AuditFilter(val label: String) {
    ALL("All"),
    GENUINE("Genuine"),
    SUSPICIOUS("Suspect"),
    FAKE("Fake"),
}

enum class AuditVerdictKind {
    GENUINE,
    SUSPICIOUS,
    FAKE,
    UNCLEAR,
    ERROR,
}

data class TrackAuditRecord(
    val key: String,
    val trackId: Long,
    val title: String,
    val artist: String,
    val album: String,
    val filePath: String,
    val uri: String,
    val formatLabel: String,
    val sampleRate: Int,
    val statedBitDepth: Int,
    val effectiveBitDepth: Int,
    val bitrateKbps: Int,
    val fileSizeBytes: Long,
    val dateModified: Long,
    val purityScore: Int,
    val cutoffHz: Float?,
    val reachHz: Float,
    val verdictKind: AuditVerdictKind,
    val verdictTitle: String,
    val verdictDetail: String,
    val audioMd5: String?,
    val scanMode: AuditScanMode,
    val auditedAtMs: Long,
) {
    fun matchesFilter(filter: AuditFilter): Boolean = when (filter) {
        AuditFilter.ALL -> true
        AuditFilter.GENUINE -> verdictKind == AuditVerdictKind.GENUINE
        AuditFilter.SUSPICIOUS -> verdictKind == AuditVerdictKind.SUSPICIOUS || verdictKind == AuditVerdictKind.UNCLEAR
        AuditFilter.FAKE -> verdictKind == AuditVerdictKind.FAKE || verdictKind == AuditVerdictKind.ERROR
    }

    fun isCacheValidFor(track: AudioTrack, requestedMode: AuditScanMode): Boolean {
        val sameFile = dateModified == track.dateModified && fileSizeBytes == track.fileSizeBytes
        if (!sameFile) return false
        // Full Scan cache satisfies both Quick and Full requests; Quick never skips a requested Full scan.
        return requestedMode == AuditScanMode.QUICK || scanMode == AuditScanMode.FULL
    }
}

enum class AuditLibraryScanMode {
    NONE,
    QUICK,
    FULL,
    MIXED,
}

data class AuditRescanContext(
    val alreadyScanned: Int,
    val toScan: Int,
    val staleCount: Int,
)

data class AuditSummary(
    val auditedCount: Int,
    val genuineCount: Int,
    val suspiciousCount: Int,
    val fakeCount: Int,
    val avgScore: Int?,
    val lossySkippedCount: Int,
    val sourceLabel: String,
    val overallScanMode: AuditLibraryScanMode,
)

sealed interface AuditRunState {
    data object Idle : AuditRunState

    data class Scanning(
        val sourceLabel: String,
        val mode: AuditScanMode,
        val completedCount: Int,
        val totalCount: Int,
        val currentTitle: String,
        val currentArtist: String,
        val etaSeconds: Int,
    ) : AuditRunState {
        val progress: Float
            get() = if (totalCount > 0) (completedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f) else 0f
    }
}

/**
 * Pure Kotlin helpers for Audit key generation, summary stats, and CSV spreadsheet output.
 */
object AuditHelpers {

    fun trackKey(track: AudioTrack): String =
        if (track.filePath.isNotBlank()) track.filePath else track.uri

    fun mapVerdictKind(kind: TrackVerdictKind): AuditVerdictKind = when (kind) {
        TrackVerdictKind.GENUINE -> AuditVerdictKind.GENUINE
        TrackVerdictKind.SUSPICIOUS -> AuditVerdictKind.SUSPICIOUS
        TrackVerdictKind.FAKE -> AuditVerdictKind.FAKE
        TrackVerdictKind.UNCLEAR -> AuditVerdictKind.UNCLEAR
        TrackVerdictKind.LOSSY_EXPECTED -> AuditVerdictKind.UNCLEAR
    }

    fun computeSummary(
        records: Collection<TrackAuditRecord>,
        lossySkippedCount: Int,
        sourceLabel: String,
    ): AuditSummary {
        var genuine = 0
        var suspicious = 0
        var fake = 0
        var scoreSum = 0
        var scoredCount = 0
        var quickCount = 0
        var fullCount = 0

        for (r in records) {
            when (r.verdictKind) {
                AuditVerdictKind.GENUINE -> genuine++
                AuditVerdictKind.SUSPICIOUS, AuditVerdictKind.UNCLEAR -> suspicious++
                AuditVerdictKind.FAKE, AuditVerdictKind.ERROR -> fake++
            }
            if (r.verdictKind != AuditVerdictKind.ERROR) {
                scoreSum += r.purityScore
                scoredCount++
            }
            when (r.scanMode) {
                AuditScanMode.QUICK -> quickCount++
                AuditScanMode.FULL -> fullCount++
            }
        }
        val overallMode = when {
            quickCount == 0 && fullCount == 0 -> AuditLibraryScanMode.NONE
            quickCount > 0 && fullCount == 0 -> AuditLibraryScanMode.QUICK
            fullCount > 0 && quickCount == 0 -> AuditLibraryScanMode.FULL
            else -> AuditLibraryScanMode.MIXED
        }
        val avg = if (scoredCount > 0) (scoreSum.toFloat() / scoredCount).roundToInt() else null
        return AuditSummary(
            auditedCount = records.size,
            genuineCount = genuine,
            suspiciousCount = suspicious,
            fakeCount = fake,
            avgScore = avg,
            lossySkippedCount = lossySkippedCount,
            sourceLabel = sourceLabel,
            overallScanMode = overallMode,
        )
    }

    fun computeRescanContext(
        losslessTracks: List<AudioTrack>,
        existing: Map<String, TrackAuditRecord>,
        requestedMode: AuditScanMode,
    ): AuditRescanContext {
        var already = 0
        var toScan = 0
        var stale = 0
        for (track in losslessTracks) {
            val cached = existing[trackKey(track)]
            if (cached != null && cached.isCacheValidFor(track, requestedMode)) {
                already++
            } else {
                toScan++
                if (cached != null) stale++
            }
        }
        return AuditRescanContext(alreadyScanned = already, toScan = toScan, staleCount = stale)
    }

    fun formatEstimate(trackCount: Int, mode: AuditScanMode): String {
        if (trackCount <= 0) return "No lossless tracks found"
        val totalSec = (trackCount * mode.estSecondsPerTrack).roundToInt().coerceAtLeast(1)
        return when {
            totalSec < 60 -> "About $totalSec seconds for $trackCount tracks"
            totalSec < 120 -> "About 1 minute for $trackCount tracks"
            else -> {
                val mins = (totalSec / 60f).roundToInt()
                "About $mins minutes for $trackCount tracks"
            }
        }
    }

    fun buildCsv(records: List<TrackAuditRecord>): String = buildString {
        appendLine("Title,Artist,Album,Format,Sample Rate Hz,Bit Depth,True Depth,Score %,Verdict,Cutoff kHz,Scan Mode,Audio MD5,Path")
        for (r in records) {
            val cutoffStr = r.cutoffHz?.let { String.format(Locale.US, "%.1f", it / 1000f) } ?: ""
            appendLine(
                listOf(
                    csvCell(r.title),
                    csvCell(r.artist),
                    csvCell(r.album),
                    csvCell(r.formatLabel),
                    r.sampleRate.toString(),
                    r.statedBitDepth.toString(),
                    r.effectiveBitDepth.toString(),
                    r.purityScore.toString(),
                    csvCell(r.verdictKind.name),
                    cutoffStr,
                    csvCell(r.scanMode.label),
                    csvCell(r.audioMd5.orEmpty()),
                    csvCell(r.filePath.ifBlank { r.uri }),
                ).joinToString(","),
            )
        }
    }

    private fun csvCell(raw: String): String {
        val escaped = raw.replace("\"", "\"\"")
        return "\"$escaped\""
    }
}
