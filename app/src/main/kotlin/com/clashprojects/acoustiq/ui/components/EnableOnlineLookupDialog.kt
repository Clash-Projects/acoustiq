package com.clashprojects.acoustiq.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors

/** Single shared opt-in dialog shown before leaving offline mode for online lookups. */
@Composable
fun EnableOnlineLookupDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text(
                text = "Turn on online lookup?",
                style = AcoustiQTypography.RowTitle.copy(fontSize = 17.sp),
                color = colors.textPrimary,
            )
        },
        text = {
            Text(
                text = "Fetching artwork, lyrics, and artist details uses the internet and temporarily steps outside offline mode.",
                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 13.5.sp, lineHeight = 20.sp),
                color = colors.textSecondary,
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Stay offline", color = colors.textSecondary)
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Enable", color = colors.accent, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}
