package com.clashprojects.acoustiq.ui.shell

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.clashprojects.acoustiq.forensics.DuplicateGroupUi
import com.clashprojects.acoustiq.forensics.TrackAuditRecord
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.playback.PlaybackController
import com.clashprojects.acoustiq.ui.chrome.bottomChromePadding
import com.clashprojects.acoustiq.ui.screens.InspectAuditView
import com.clashprojects.acoustiq.ui.screens.InspectDuplicatesView
import com.clashprojects.acoustiq.ui.screens.InspectTrackView
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors

@Composable
internal fun InspectTabContent(
    controller: PlaybackController,
    tracks: List<AudioTrack>,
    subTab: InspectSubTab,
    onSelectSubTab: (InspectSubTab) -> Unit,
    scrollState: ScrollState,
    auditListState: LazyListState,
    duplicatesListState: LazyListState,
    topInset: Dp,
    onOpenSearchPicker: () -> Unit,
    onOpenFolderPicker: () -> Unit,
    onOpenSystemFiles: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenStartAudit: () -> Unit,
    onSelectAuditRecord: (TrackAuditRecord) -> Unit,
    onHoldAuditRecord: (TrackAuditRecord) -> Unit,
    onOpenDuplicatesGuide: () -> Unit,
    onOpenDuplicateGroup: (DuplicateGroupUi) -> Unit,
    onRemoveAllDuplicates: (List<AudioTrack>, String) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val trackState by controller.inspectRepository.trackState.collectAsStateWithLifecycle()
    val integrityState by controller.inspectRepository.integrityState.collectAsStateWithLifecycle()
    val auditRecords by controller.auditRepository.records.collectAsStateWithLifecycle()
    val auditRunState by controller.auditRepository.runState.collectAsStateWithLifecycle()
    val auditSourceLabel by controller.auditRepository.sourceLabel.collectAsStateWithLifecycle()
    val auditLossySkipped by controller.auditRepository.lossySkipped.collectAsStateWithLifecycle()
    val duplicateGroups by controller.duplicateRepository.groups.collectAsStateWithLifecycle()
    val duplicatesScanning by controller.duplicateRepository.isScanning.collectAsStateWithLifecycle()
    val duplicatesHasScanned by controller.duplicateRepository.hasScanned.collectAsStateWithLifecycle()
    val losslessCount = remember(tracks) { tracks.count { it.format.isLossless } }
    val lossyCount = (tracks.size - losslessCount).coerceAtLeast(0)
    val tracksByAuditKey = remember(tracks) {
        tracks.associateBy { if (it.filePath.isNotBlank()) it.filePath else it.uri }
    }

    val headerBlock: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 72.dp, top = 10.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Inspect",
                    style = AcoustiQTypography.ScreenTitle,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (lossyCount > 0) {
                        "$losslessCount lossless · $lossyCount lossy skipped"
                    } else {
                        "$losslessCount lossless"
                    },
                    style = AcoustiQTypography.MonoBadge,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceElevated)
                    .border(0.5.dp, colors.hairline, CircleShape)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                InspectSubTab.entries.forEach { tab ->
                    val active = subTab == tab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (active) colors.accent else colors.surfaceElevated)
                            .clickable { onSelectSubTab(tab) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = tab.label,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (active) colors.onAccent else colors.textSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }

    if (subTab == InspectSubTab.AUDIT) {
        InspectAuditView(
            listState = auditListState,
            topInset = topInset,
            records = auditRecords,
            tracksByKey = tracksByAuditKey,
            runState = auditRunState,
            sourceLabel = auditSourceLabel,
            lossySkipped = auditLossySkipped,
            libraryLosslessCount = losslessCount,
            onOpenStartSheet = onOpenStartAudit,
            onCancelScan = { controller.auditRepository.cancelAudit() },
            onSaveCsv = { controller.auditRepository.exportCsv() },
            onSelectRecord = onSelectAuditRecord,
            onHoldRecord = onHoldAuditRecord,
            headerContent = headerBlock,
        )
        return
    }

    if (subTab == InspectSubTab.DUPLICATES) {
        val dupSummary = remember(duplicateGroups) {
            controller.duplicateRepository.computeSummary(duplicateGroups)
        }
        InspectDuplicatesView(
            listState = duplicatesListState,
            topInset = topInset,
            groups = duplicateGroups,
            summary = dupSummary,
            isScanning = duplicatesScanning,
            hasScanned = duplicatesHasScanned,
            onRescan = { controller.duplicateRepository.scan(tracks, auditRecords) },
            onOpenGuide = onOpenDuplicatesGuide,
            onOpenGroup = onOpenDuplicateGroup,
            onRemoveAll = {
                val allExtras = duplicateGroups.flatMap { it.extraTracks }
                val label = if (dupSummary.groupCount == 1) {
                    "Cleaning 1 duplicate group."
                } else {
                    "Cleaning across ${dupSummary.groupCount} duplicate groups."
                }
                onRemoveAllDuplicates(allExtras, label)
            },
            headerContent = headerBlock,
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(top = topInset, bottom = bottomChromePadding),
    ) {
        headerBlock()

        when (subTab) {
            InspectSubTab.TRACK -> InspectTrackView(
                state = trackState,
                integrityState = integrityState,
                onOpenSearchPicker = onOpenSearchPicker,
                onOpenFolderPicker = onOpenFolderPicker,
                onOpenSystemFiles = onOpenSystemFiles,
                onCancelScan = { controller.inspectRepository.cancelTrackScan() },
                onRescan = { track -> controller.inspectRepository.inspectTrack(track, forceRescan = true) },
                onVerifyIntegrity = { controller.inspectRepository.verifyActiveIntegrity() },
                onPreviewCover = { track -> controller.inspectRepository.prepareCoverPreview(track) },
                onPreviewLyrics = { track -> controller.inspectRepository.prepareLyricsPreview(track) },
                onOpenGuide = onOpenGuide,
            )

            InspectSubTab.DUPLICATES -> Unit
            InspectSubTab.AUDIT -> Unit
        }
    }
}
