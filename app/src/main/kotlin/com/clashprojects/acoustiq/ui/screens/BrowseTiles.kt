package com.clashprojects.acoustiq.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.library.GenreSummary
import com.clashprojects.acoustiq.library.SmartCollection
import com.clashprojects.acoustiq.ui.components.CoverArt
import com.clashprojects.acoustiq.ui.components.pressScale
import com.clashprojects.acoustiq.ui.components.rememberCoverTint
import com.clashprojects.acoustiq.ui.components.toArtworkModel
import com.clashprojects.acoustiq.ui.theme.AcoustiQIcons
import com.clashprojects.acoustiq.ui.theme.AcoustiQPaletteResolver
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors

val SmartCollection.icon: ImageVector
    get() = when (this) {
        SmartCollection.MOST_PLAYED -> AcoustiQIcons.FlameOutline
        SmartCollection.RECENTLY_PLAYED -> Icons.Rounded.History
        SmartCollection.RECENTLY_ADDED -> Icons.Rounded.LibraryAdd
        SmartCollection.HI_RES -> Icons.Rounded.GraphicEq
        SmartCollection.NEVER_PLAYED -> AcoustiQIcons.PlayOffOutline
    }

/** Wide tile with an icon, a name, and a count. */
@Composable
fun ShortcutTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shortTitle: String? = null,
) {
    val colors = LocalAcoustiQColors.current
    val interaction = remember { MutableInteractionSource() }
    val measurer = rememberTextMeasurer()
    val titleStyle = AcoustiQTypography.RowTitle.copy(fontSize = 14.sp)
    Row(
        modifier = modifier
            .pressScale(interaction)
            .height(64.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(colors.surface)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(start = 10.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = colors.accent, modifier = Modifier.size(21.dp))
        }
        BoxWithConstraints(modifier = Modifier.weight(1f)) {
            val maxPx = constraints.maxWidth
            // Fall back to shortTitle only when the full label physically overflows this tile.
            val displayTitle = remember(title, shortTitle, titleStyle, maxPx, measurer) {
                if (shortTitle != null && maxPx > 0) {
                    val width = measurer.measure(title, style = titleStyle, maxLines = 1, softWrap = false).size.width
                    if (width > maxPx) shortTitle else title
                } else {
                    title
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = displayTitle,
                    style = titleStyle,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = AcoustiQTypography.MonoBadge,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Genre card, washed with the colour of a cover from that genre. */
@Composable
fun GenreTile(
    genre: GenreSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    val cover = remember(genre) { genre.tracks.firstOrNull { it.hasCover }?.toArtworkModel() }
    val tint by rememberCoverTint(cover)
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .pressScale(interaction)
            .height(92.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(colors.surface)
            .drawBehind { drawRect(tint.copy(alpha = tint.alpha * AcoustiQPaletteResolver.MAX_DYNAMIC_TINT_FRACTION)) }
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
    ) {
        CoverArt(
            model = cover,
            contentDescription = null,
            shape = RoundedCornerShape(10.dp),
            fallbackIcon = Icons.Rounded.MusicNote,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 12.dp, y = 14.dp)
                .graphicsLayer { rotationZ = 18f }
                .size(70.dp),
        )
        Column(modifier = Modifier.padding(start = 14.dp, top = 12.dp, end = 72.dp)) {
            Text(
                text = genre.name,
                style = AcoustiQTypography.RowTitle,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = countLabel(genre.tracks.size, "track"),
                style = AcoustiQTypography.MonoBadge,
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
    }
}

/** Grid inside a list: rows of [columns] equal cells, padded to the page edge. */
fun <T> LazyListScope.gridRows(
    items: List<T>,
    columns: Int,
    key: (T) -> Any,
    spacing: Dp = 12.dp,
    cell: @Composable (T, Modifier) -> Unit,
) {
    itemsIndexed(items.chunked(columns), key = { _, row -> key(row.first()) }) { _, row ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = spacing),
            horizontalArrangement = Arrangement.spacedBy(spacing),
        ) {
            row.forEach { cell(it, Modifier.weight(1f)) }
            repeat(columns - row.size) { Spacer(modifier = Modifier.weight(1f)) }
        }
    }
}
