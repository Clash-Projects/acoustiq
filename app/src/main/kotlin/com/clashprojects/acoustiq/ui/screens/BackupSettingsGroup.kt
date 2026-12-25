package com.clashprojects.acoustiq.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.clashprojects.acoustiq.library.LibraryRepository
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Saves likes, history, and playlists to a file the user picks, and merges such a file back in. */
@Composable
internal fun BackupSettingsGroup(onMessage: (String) -> Unit) {
    val context = LocalContext.current
    val colors = LocalAcoustiQColors.current
    val scope = rememberCoroutineScope()
    val library = remember(context) { LibraryRepository.getInstance(context) }

    fun run(failure: String, work: suspend () -> String) {
        scope.launch {
            val message = try {
                work()
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalArgumentException) {
                e.message ?: failure
            } catch (_: Exception) {
                failure
            }
            onMessage(message)
        }
    }

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            run("Could not write the backup") {
                library.writeBackup(uri)
                "Backup saved"
            }
        }
    }
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            run("Could not read the backup") {
                val (found, total) = library.restoreBackup(uri)
                if (found == total) "Backup restored" else "Restored $found of $total tracks. The rest are not in your library."
            }
        }
    }

    SettingsGroupLabel("Backup")
    SettingsGroupCard {
        SettingsLinkRow(
            title = "Back up library",
            subtitle = "Save likes, listening history, and playlists to a file",
            onClick = { saveLauncher.launch("AcoustiQ ${LocalDate.now()}.json") },
        )
        HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
        SettingsLinkRow(
            title = "Restore library",
            subtitle = "Merge a backup into this library. Nothing is removed.",
            // Some file apps report backups as plain or unknown files.
            onClick = { openLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
        )
    }
}
