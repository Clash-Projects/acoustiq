package com.clashprojects.acoustiq.forensics

import com.clashprojects.acoustiq.library.AudioFormat
import com.clashprojects.acoustiq.library.AudioTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuditHelpersTest {

    private fun sampleRecord(
        key: String,
        kind: AuditVerdictKind,
        score: Int,
        mode: AuditScanMode = AuditScanMode.QUICK,
        modified: Long = 100L,
        size: Long = 10_000L,
        cutoff: Float? = null,
    ) = TrackAuditRecord(
        key = key,
        trackId = key.hashCode().toLong(),
        title = "Song $key",
        artist = "Artist",
        album = "Album",
        filePath = "/music/$key.flac",
        uri = "file:///music/$key.flac",
        formatLabel = "FLAC",
        sampleRate = 44_100,
        statedBitDepth = 16,
        effectiveBitDepth = 16,
        bitrateKbps = 900,
        fileSizeBytes = size,
        dateModified = modified,
        purityScore = score,
        cutoffHz = cutoff,
        reachHz = 21_900f,
        verdictKind = kind,
        verdictTitle = kind.name,
        verdictDetail = "detail",
        audioMd5 = "0123456789abcdef0123456789abcdef",
        scanMode = mode,
        auditedAtMs = 1_000L,
    )

    private fun sampleTrack(modified: Long = 100L, size: Long = 10_000L) = AudioTrack(
        id = 1L,
        uri = "file:///music/a.flac",
        filePath = "/music/a.flac",
        title = "Song a",
        artist = "Artist",
        albumArtist = "",
        album = "Album",
        trackNumber = 1,
        discNumber = 1,
        durationMs = 180_000L,
        sampleRate = 44_100,
        bitDepth = 16,
        bitrateKbps = 900,
        format = AudioFormat.FLAC,
        fileSizeBytes = size,
        dateModified = modified,
        folderPath = "/music",
    )

    @Test
    fun computeSummaryAggregatesCountsAndAverageExcludingErrors() {
        val records = listOf(
            sampleRecord("a", AuditVerdictKind.GENUINE, 98),
            sampleRecord("b", AuditVerdictKind.SUSPICIOUS, 62),
            sampleRecord("c", AuditVerdictKind.FAKE, 10, cutoff = 16_300f),
            sampleRecord("d", AuditVerdictKind.ERROR, 0),
        )
        val summary = AuditHelpers.computeSummary(records, lossySkippedCount = 12, sourceLabel = "Library")
        assertEquals(4, summary.auditedCount)
        assertEquals(1, summary.genuineCount)
        assertEquals(1, summary.suspiciousCount)
        assertEquals(2, summary.fakeCount)
        assertEquals(57, summary.avgScore)
        assertEquals(12, summary.lossySkippedCount)
    }

    @Test
    fun emptySummaryReturnsNullAverage() {
        val summary = AuditHelpers.computeSummary(emptyList(), lossySkippedCount = 0, sourceLabel = "Library")
        assertEquals(0, summary.auditedCount)
        assertNull(summary.avgScore)
    }

    @Test
    fun cacheValidationRespectsFileStampAndScanMode() {
        val track = sampleTrack(modified = 500L, size = 20_000L)
        val quick = sampleRecord("a", AuditVerdictKind.GENUINE, 99, mode = AuditScanMode.QUICK, modified = 500L, size = 20_000L)
        val full = sampleRecord("a", AuditVerdictKind.GENUINE, 99, mode = AuditScanMode.FULL, modified = 500L, size = 20_000L)
        val stale = sampleRecord("a", AuditVerdictKind.GENUINE, 99, mode = AuditScanMode.FULL, modified = 400L, size = 20_000L)

        assertTrue(quick.isCacheValidFor(track, AuditScanMode.QUICK))
        assertFalse(quick.isCacheValidFor(track, AuditScanMode.FULL))
        assertTrue(full.isCacheValidFor(track, AuditScanMode.QUICK))
        assertTrue(full.isCacheValidFor(track, AuditScanMode.FULL))
        assertFalse(stale.isCacheValidFor(track, AuditScanMode.QUICK))
    }

    @Test
    fun buildCsvEscapesQuotesAndIncludesCutoffKhz() {
        val record = sampleRecord("a", AuditVerdictKind.FAKE, 10, cutoff = 16_300f).copy(
            title = "Song \"Quoted\", Vol 1",
        )
        val csv = AuditHelpers.buildCsv(listOf(record))
        val lines = csv.trim().lines()
        assertEquals(2, lines.size)
        assertTrue(lines[0].startsWith("Title,Artist,Album,Format"))
        assertTrue(lines[1].contains("\"Song \"\"Quoted\"\", Vol 1\""))
        assertTrue(lines[1].contains(",16.3,"))
    }

    @Test
    fun computeSummaryTracksOverallScanMode() {
        val empty = AuditHelpers.computeSummary(emptyList(), 0, "Library")
        assertEquals(AuditLibraryScanMode.NONE, empty.overallScanMode)

        val quickOnly = AuditHelpers.computeSummary(
            listOf(sampleRecord("a", AuditVerdictKind.GENUINE, 99, AuditScanMode.QUICK)),
            0,
            "Library",
        )
        assertEquals(AuditLibraryScanMode.QUICK, quickOnly.overallScanMode)

        val fullOnly = AuditHelpers.computeSummary(
            listOf(sampleRecord("a", AuditVerdictKind.GENUINE, 99, AuditScanMode.FULL)),
            0,
            "Library",
        )
        assertEquals(AuditLibraryScanMode.FULL, fullOnly.overallScanMode)

        val mixed = AuditHelpers.computeSummary(
            listOf(
                sampleRecord("a", AuditVerdictKind.GENUINE, 99, AuditScanMode.QUICK),
                sampleRecord("b", AuditVerdictKind.GENUINE, 97, AuditScanMode.FULL),
            ),
            0,
            "Library",
        )
        assertEquals(AuditLibraryScanMode.MIXED, mixed.overallScanMode)
    }

    @Test
    fun computeRescanContextDistinguishesCachedNewStaleAndUpgrade() {
        val trackA = sampleTrack(modified = 500L, size = 20_000L)
        val trackB = sampleTrack(modified = 500L, size = 20_000L).copy(id = 2L, filePath = "/music/b.flac", uri = "file:///music/b.flac")
        val trackC = sampleTrack(modified = 600L, size = 21_000L).copy(id = 3L, filePath = "/music/c.flac", uri = "file:///music/c.flac")

        val existing = mapOf(
            "/music/a.flac" to sampleRecord("a", AuditVerdictKind.GENUINE, 98, AuditScanMode.QUICK, modified = 500L, size = 20_000L),
            "/music/c.flac" to sampleRecord("c", AuditVerdictKind.FAKE, 15, AuditScanMode.FULL, modified = 400L, size = 21_000L),
        )

        val quickCtx = AuditHelpers.computeRescanContext(listOf(trackA, trackB, trackC), existing, AuditScanMode.QUICK)
        assertEquals(1, quickCtx.alreadyScanned)
        assertEquals(2, quickCtx.toScan)
        assertEquals(1, quickCtx.staleCount)

        val fullCtx = AuditHelpers.computeRescanContext(listOf(trackA, trackB, trackC), existing, AuditScanMode.FULL)
        assertEquals(0, fullCtx.alreadyScanned)
        assertEquals(3, fullCtx.toScan)
        assertEquals(2, fullCtx.staleCount)
    }
}
