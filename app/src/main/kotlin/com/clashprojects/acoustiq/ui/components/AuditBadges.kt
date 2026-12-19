package com.clashprojects.acoustiq.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.forensics.AuditLibraryScanMode
import com.clashprojects.acoustiq.forensics.AuditVerdictKind
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors

/**
 * Crisp sharp-edged squircle status icon paired with tabular score percentage.
 */
@Composable
fun AuditStatusBadge(
    kind: AuditVerdictKind,
    score: Int,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    val tint = when (kind) {
        AuditVerdictKind.GENUINE -> colors.genuineEmerald
        AuditVerdictKind.SUSPICIOUS, AuditVerdictKind.UNCLEAR -> colors.suspiciousAmber
        AuditVerdictKind.FAKE, AuditVerdictKind.ERROR -> colors.fakeCoral
    }
    val text = if (kind == AuditVerdictKind.ERROR) "ERR" else "$score%"

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(modifier = Modifier.size(16.dp)) {
            val strokeW = 1.5.dp.toPx()
            val inset = strokeW * 0.6f
            drawRoundRect(
                color = tint,
                topLeft = Offset(inset, inset),
                size = Size(size.width - inset * 2f, size.height - inset * 2f),
                cornerRadius = CornerRadius(4.dp.toPx()),
                style = Stroke(width = strokeW),
            )
            val w = size.width
            val h = size.height
            val markStroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Butt, join = StrokeJoin.Miter)
            when (kind) {
                AuditVerdictKind.GENUINE -> {
                    val path = Path().apply {
                        moveTo(w * 0.27f, h * 0.52f)
                        lineTo(w * 0.43f, h * 0.67f)
                        lineTo(w * 0.74f, h * 0.34f)
                    }
                    drawPath(path, tint, style = markStroke)
                }

                AuditVerdictKind.FAKE, AuditVerdictKind.ERROR -> {
                    drawLine(tint, Offset(w * 0.33f, h * 0.33f), Offset(w * 0.67f, h * 0.67f), strokeWidth = markStroke.width, cap = StrokeCap.Butt)
                    drawLine(tint, Offset(w * 0.67f, h * 0.33f), Offset(w * 0.33f, h * 0.67f), strokeWidth = markStroke.width, cap = StrokeCap.Butt)
                }

                AuditVerdictKind.SUSPICIOUS, AuditVerdictKind.UNCLEAR -> {
                    drawLine(tint, Offset(w * 0.5f, h * 0.26f), Offset(w * 0.5f, h * 0.56f), strokeWidth = markStroke.width, cap = StrokeCap.Butt)
                    val dot = 1.8.dp.toPx()
                    drawRect(
                        color = tint,
                        topLeft = Offset(w * 0.5f - dot / 2f, h * 0.64f),
                        size = Size(dot, dot),
                    )
                }
            }
        }
        Text(
            text = text,
            style = AcoustiQTypography.MonoTelemetry.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
            color = tint,
            maxLines = 1,
        )
    }
}

/**
 * Compact flat single-color fill tag (no border, no icon) showing how tracks were scanned.
 */
@Composable
fun ScanModeBadge(
    mode: AuditLibraryScanMode,
    modifier: Modifier = Modifier,
) {
    if (mode == AuditLibraryScanMode.NONE) return
    val colors = LocalAcoustiQColors.current
    val isDark = colors.canvas.red < 0.2f
    val (label, bg, fg) = when (mode) {
        AuditLibraryScanMode.FULL -> if (isDark) {
            Triple("Full Scan", Color(0xFF163827), Color(0xFF6EE7A8))
        } else {
            Triple("Full Scan", Color(0xFFE1F5EB), Color(0xFF146C43))
        }

        AuditLibraryScanMode.QUICK -> if (isDark) {
            Triple("Quick Scan", Color(0xFF3D2B10), Color(0xFFFCD34D))
        } else {
            Triple("Quick Scan", Color(0xFFFEF3C7), Color(0xFF92400E))
        }

        AuditLibraryScanMode.MIXED -> if (isDark) {
            Triple("Mixed", Color(0xFF262830), Color(0xFFC6C9D2))
        } else {
            Triple("Mixed", Color(0xFFE7E9EF), Color(0xFF374151))
        }

        AuditLibraryScanMode.NONE -> return
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(5.dp))
            .background(bg)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 12.sp,
            color = fg,
            maxLines = 1,
        )
    }
}
