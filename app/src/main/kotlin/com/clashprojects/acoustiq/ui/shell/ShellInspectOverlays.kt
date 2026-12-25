package com.clashprojects.acoustiq.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.clashprojects.acoustiq.forensics.AuditScanMode
import com.clashprojects.acoustiq.forensics.DuplicateRepository
import com.clashprojects.acoustiq.forensics.ExportPreviewState
import com.clashprojects.acoustiq.forensics.IntegrityVerifyState
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.playback.PlaybackController
import com.clashprojects.acoustiq.ui.chrome.AcoustiQTab
import com.clashprojects.acoustiq.ui.components.AnimatedNullableOverlay
import com.clashprojects.acoustiq.ui.components.AnimatedOverlayPresence
import com.clashprojects.acoustiq.ui.components.AuditSpectrogramOverlay
import com.clashprojects.acoustiq.ui.components.AuditTrackDetailSheet
import com.clashprojects.acoustiq.ui.components.ConfirmActionDialog
import com.clashprojects.acoustiq.ui.components.ContextMenuAction
import com.clashprojects.acoustiq.ui.components.CoverExportPreviewSheet
import com.clashprojects.acoustiq.ui.components.DuplicateCompareOverlay
import com.clashprojects.acoustiq.ui.components.ExactVsSimilarGuideOverlay
import com.clashprojects.acoustiq.ui.components.HeldContextMenu
import com.clashprojects.acoustiq.ui.components.HeldPreviewHeader
import com.clashprojects.acoustiq.ui.components.InspectFolderFileSheet
import com.clashprojects.acoustiq.ui.components.InspectSearchSheet
import com.clashprojects.acoustiq.ui.components.IntegrityResultSheet
import com.clashprojects.acoustiq.ui.components.LyricsExportPreviewSheet
import com.clashprojects.acoustiq.ui.components.MeasurementGuideOverlay
import com.clashprojects.acoustiq.ui.components.ScanModeGuideOverlay
import com.clashprojects.acoustiq.ui.components.StartAuditSheet
import com.clashprojects.acoustiq.ui.components.toArtworkModel
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import kotlinx.coroutines.launch

/** Pickers, reports, and confirmations opened from the Inspect tab. */
@Composable
internal fun ShellState.InspectOverlays(
    controller: PlaybackController,
    tracks: List<AudioTrack>,
    onOpenSystemFiles: () -> Unit,
    onPlayTracks: (List<AudioTrack>, Int, Boolean) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val scope = rememberCoroutineScope()

    AnimatedOverlayPresence(visible = showInspectSearchSheet) {
        InspectSearchSheet(
            tracks = tracks,
            onSelectTrack = { picked ->
                controller.inspectRepository.inspectTrack(picked)
            },
            onDismiss = { showInspectSearchSheet = false },
        )
    }

    AnimatedOverlayPresence(visible = showInspectFolderSheet) {
        InspectFolderFileSheet(
            onPickFile = { file ->
                val picked = controller.inspectRepository.buildTrackFromFile(file)
                controller.inspectRepository.inspectTrack(picked)
            },
            onOpenSystemFiles = onOpenSystemFiles,
            onDismiss = { showInspectFolderSheet = false },
        )
    }

    val inspectIntegrityState by controller.inspectRepository.integrityState.collectAsStateWithLifecycle()
    val inspectExportPreview by controller.inspectRepository.exportPreview.collectAsStateWithLifecycle()

    AnimatedNullableOverlay(
        value = (inspectIntegrityState as? IntegrityVerifyState.Complete)?.result,
    ) { result ->
        IntegrityResultSheet(
            result = result,
            onDismiss = { controller.inspectRepository.dismissIntegrityResult() },
        )
    }

    AnimatedNullableOverlay(
        value = inspectExportPreview as? ExportPreviewState.Cover,
    ) { cover ->
        CoverExportPreviewSheet(
            preview = cover,
            onSave = { controller.inspectRepository.confirmCoverExport(cover) },
            onDismiss = { controller.inspectRepository.dismissExportPreview() },
        )
    }

    AnimatedNullableOverlay(
        value = inspectExportPreview as? ExportPreviewState.Lyrics,
    ) { lyrics ->
        LyricsExportPreviewSheet(
            preview = lyrics,
            onSave = { controller.inspectRepository.confirmLyricsExport(lyrics) },
            onDismiss = { controller.inspectRepository.dismissExportPreview() },
        )
    }

    AnimatedOverlayPresence(visible = showInspectGuideModal) {
        MeasurementGuideOverlay(onDismiss = { showInspectGuideModal = false })
    }

    val auditLosslessTracks = remember(tracks) { tracks.filter { it.format.isLossless } }
    val auditLossyCount = (tracks.size - auditLosslessTracks.size).coerceAtLeast(0)
    val auditRecordsForSheets by controller.auditRepository.records.collectAsStateWithLifecycle()
    val duplicateGroups by controller.duplicateRepository.groups.collectAsStateWithLifecycle()
    val tracksByAuditKey = remember(tracks) {
        tracks.associateBy { if (it.filePath.isNotBlank()) it.filePath else it.uri }
    }

    // Auto-scan duplicates in the background whenever the tab is viewed or tracks/audit cache update
    LaunchedEffect(inspectSubTab, tracks, auditRecordsForSheets) {
        if (selectedTab == AcoustiQTab.INSPECT && inspectSubTab == InspectSubTab.DUPLICATES) {
            controller.duplicateRepository.scan(tracks, auditRecordsForSheets)
        }
    }
    LaunchedEffect(selectedTab) {
        if (selectedTab == AcoustiQTab.INSPECT && inspectSubTab == InspectSubTab.DUPLICATES) {
            controller.duplicateRepository.scan(tracks, auditRecordsForSheets)
        }
    }

    AnimatedOverlayPresence(visible = showStartAuditSheet) {
        StartAuditSheet(
            libraryLosslessTracks = auditLosslessTracks,
            libraryLossyCount = auditLossyCount,
            existingRecords = auditRecordsForSheets,
            onStartLibrary = { mode ->
                controller.auditRepository.startLibraryAudit(tracks, mode = mode, forceRescan = false)
            },
            onForceRescanAll = { mode ->
                controller.auditRepository.startLibraryAudit(tracks, mode = mode, forceRescan = true)
            },
            onStartFolder = { dir, label, mode ->
                controller.auditRepository.startFolderAudit(dir, label, mode = mode, forceRescan = false)
            },
            onPickCustomFolder = { mode ->
                auditCustomFolderMode = mode
            },
            onOpenModeGuide = { showAuditModeGuide = true },
            onDismiss = { showStartAuditSheet = false },
        )
    }

    AnimatedOverlayPresence(visible = showAuditModeGuide) {
        ScanModeGuideOverlay(onDismiss = { showAuditModeGuide = false })
    }

    AnimatedNullableOverlay(value = auditCustomFolderMode) { mode ->
        InspectFolderFileSheet(
            onPickFile = {},
            onOpenSystemFiles = {},
            onSelectFolder = { folder ->
                controller.auditRepository.startFolderAudit(
                    dir = folder,
                    label = folder.name.ifBlank { "Folder" },
                    mode = mode,
                    forceRescan = false,
                )
            },
            onDismiss = { auditCustomFolderMode = null },
        )
    }

    AnimatedNullableOverlay(value = selectedAuditRecord) { record ->
        val matchingTrack = tracksByAuditKey[record.key]
        val targetTrack = matchingTrack ?: record.filePath.takeIf { it.isNotBlank() }?.let { path ->
            controller.inspectRepository.buildTrackFromFile(java.io.File(path))
        }
        AuditTrackDetailSheet(
            record = record,
            matchingTrack = matchingTrack,
            onOpenSpectrogram = { auditSpectrogramRecord = record },
            onRescan = { mode ->
                if (targetTrack != null) {
                    controller.auditRepository.rescanSingleTrack(targetTrack, mode)
                }
            },
            onDelete = {
                if (matchingTrack != null) {
                    trackPendingDelete = matchingTrack
                } else if (targetTrack != null) {
                    trackPendingDelete = targetTrack
                }
            },
            onDismiss = { selectedAuditRecord = null },
        )
    }

    AnimatedNullableOverlay(value = auditSpectrogramRecord) { record ->
        val matchingTrack = tracksByAuditKey[record.key]
        val targetTrack = matchingTrack ?: record.filePath.takeIf { it.isNotBlank() }?.let { path ->
            controller.inspectRepository.buildTrackFromFile(java.io.File(path))
        }
        AuditSpectrogramOverlay(
            record = record,
            targetTrack = targetTrack,
            inspectRepository = controller.inspectRepository,
            onDismiss = { auditSpectrogramRecord = null },
            onOpenFullReport = { cachedReport ->
                auditSpectrogramRecord = null
                selectedAuditRecord = null
                if (targetTrack != null) {
                    if (cachedReport != null) {
                        controller.inspectRepository.cacheReport(targetTrack, cachedReport)
                    }
                    controller.inspectRepository.inspectTrack(targetTrack)
                    inspectSubTab = InspectSubTab.TRACK
                    dockScrollState.expand()
                }
            },
        )
    }

    AnimatedNullableOverlay(value = heldAuditRecord) { record ->
        val matchingTrack = tracksByAuditKey[record.key]
        val targetTrack = matchingTrack ?: record.filePath.takeIf { it.isNotBlank() }?.let { path ->
            controller.inspectRepository.buildTrackFromFile(java.io.File(path))
        }
        val oppositeMode = if (record.scanMode == AuditScanMode.QUICK) AuditScanMode.FULL else AuditScanMode.QUICK
        HeldContextMenu(
            header = HeldPreviewHeader(
                title = record.title,
                subtitle = record.artist,
                trailingLabel = "${record.purityScore}%",
                artworkModel = matchingTrack?.toArtworkModel(),
                fallbackIcon = Icons.Rounded.MusicNote,
            ),
            quickActions = listOf(
                ContextMenuAction(
                    icon = Icons.Rounded.PlayArrow,
                    label = "Play",
                    onClick = {
                        if (matchingTrack != null) {
                            val idx = tracks.indexOfFirst { it.id == matchingTrack.id }.coerceAtLeast(0)
                            onPlayTracks(tracks, idx, false)
                        } else if (targetTrack != null) {
                            onPlayTracks(listOf(targetTrack), 0, false)
                        }
                    },
                ),
                ContextMenuAction(
                    icon = Icons.Rounded.GraphicEq,
                    label = "Spectrogram",
                    onClick = { auditSpectrogramRecord = record },
                ),
            ),
            listActions = listOf(
                ContextMenuAction(
                    icon = if (oppositeMode == AuditScanMode.QUICK) Icons.Rounded.Bolt else Icons.Rounded.GraphicEq,
                    label = oppositeMode.label,
                    subtitle = if (oppositeMode == AuditScanMode.FULL) "Check whole track and cache chart" else "Fast 5-slice check",
                    onClick = {
                        if (targetTrack != null) {
                            controller.auditRepository.rescanSingleTrack(targetTrack, oppositeMode)
                        }
                    },
                ),
                ContextMenuAction(
                    icon = Icons.Rounded.DeleteOutline,
                    label = "Delete file",
                    tint = colors.fakeCoral,
                    onClick = {
                        if (matchingTrack != null) {
                            trackPendingDelete = matchingTrack
                        } else if (targetTrack != null) {
                            trackPendingDelete = targetTrack
                        }
                    },
                ),
            ),
            onDismiss = { heldAuditRecord = null },
        )
    }

    AnimatedOverlayPresence(visible = showDuplicatesGuide) {
        ExactVsSimilarGuideOverlay(onDismiss = { showDuplicatesGuide = false })
    }

    val activeDuplicateEntry = selectedDuplicateGroupKey?.let { key ->
        duplicateGroups.firstOrNull { it.key == key }
    }
    AnimatedNullableOverlay(value = activeDuplicateEntry) { entry ->
        DuplicateCompareOverlay(
            entry = entry,
            onSelectKeep = { path ->
                controller.duplicateRepository.selectKeepCopy(entry.key, path)
            },
            onRequestDeleteExtras = {
                val extras = entry.extraTracks
                if (extras.isNotEmpty()) {
                    val noun = if (extras.size == 1) "copy" else "copies"
                    val freed = DuplicateRepository.formatMb(entry.group.wastedMb)
                    pendingDuplicateDelete = extras to "Remove ${extras.size} extra $noun ($freed) for \"${entry.group.title}\"?"
                }
            },
            onDismiss = { selectedDuplicateGroupKey = null },
        )
    }

    pendingDuplicateDelete?.let { (extrasToDelete, messageTitle) ->
        val count = extrasToDelete.size
        val totalMb = extrasToDelete.sumOf { it.fileSizeBytes / (1024.0 * 1024.0) }.toFloat()
        ConfirmActionDialog(
            title = if (count == 1) "Remove 1 extra copy?" else "Remove $count extra copies?",
            message = "$messageTitle\nThis deletes ${if (count == 1) "1 file" else "$count files"} (${DuplicateRepository.formatMb(totalMb)}) from your device. Every copy marked Keep stays untouched.",
            confirmLabel = if (count == 1) "Delete File" else "Delete $count Files",
            destructive = true,
            onConfirm = {
                selectedDuplicateGroupKey = null
                scope.launch {
                    var deleted = 0
                    var freedBytes = 0L
                    for (track in extrasToDelete) {
                        if (controller.deleteTrackAsync(track)) {
                            controller.auditRepository.removeRecordForTrack(track)
                            deleted++
                            freedBytes += track.fileSizeBytes.coerceAtLeast(0L)
                        }
                    }
                    val freedMb = (freedBytes / (1024.0 * 1024.0)).toFloat()
                    controller.duplicateRepository.postCleanupMessage(deleted, freedMb)
                }
            },
            onDismiss = { pendingDuplicateDelete = null },
        )
    }
}
