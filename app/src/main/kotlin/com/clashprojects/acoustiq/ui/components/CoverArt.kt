package com.clashprojects.acoustiq.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.clashprojects.acoustiq.online.MediaOverrideStore
import com.clashprojects.acoustiq.ui.theme.AcoustiQPaletteResolver
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Shrinks a control slightly while a finger rests on it. */
@Composable
fun Modifier.pressScale(interactionSource: InteractionSource, pressedScale: Float = 0.96f): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale = animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 520f),
        label = "pressScale",
    )
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

/** File-backed artist photo paired with a revision so Coil busts stale cache on refresh. */
data class ArtistArtworkModel(
    val file: java.io.File,
    val artistKey: String,
    val revision: Int = 0,
)

/** Cover, playlist, or artist image over a neutral placeholder. [model] is anything the artwork loader takes. */
@Composable
fun CoverArt(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
    fallbackIcon: ImageVector = Icons.Rounded.Album,
) {
    val colors = LocalAcoustiQColors.current
    val context = LocalContext.current
    val coverRevs by MediaOverrideStore.coverRevisions.collectAsStateWithLifecycle()
    val effectiveModel = if (model is TrackArtworkModel) {
        val rev = coverRevs[model.trackId] ?: model.revision
        if (rev != model.revision) model.copy(revision = rev) else model
    } else {
        model
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(colors.surfaceElevated),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = fallbackIcon,
            contentDescription = null,
            tint = colors.textSecondary.copy(alpha = 0.6f),
            modifier = Modifier.fillMaxSize(0.38f),
        )
        if (effectiveModel != null) {
            val request = if (effectiveModel is ArtistArtworkModel) {
                ImageRequest.Builder(context)
                    .data(effectiveModel.file)
                    .memoryCacheKey("artist_${effectiveModel.artistKey}_${effectiveModel.revision}")
                    .diskCacheKey("artist_${effectiveModel.artistKey}_${effectiveModel.revision}")
                    .build()
            } else {
                effectiveModel
            }
            AsyncImage(
                model = request,
                imageLoader = remember(context) { TrackArtworkLoader.get(context) },
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Main colour of a cover, transparent until it is known. */
@Composable
fun rememberCoverTint(model: Any?): State<Color> {
    val context = LocalContext.current
    val seed by produceState<Color?>(initialValue = null, model) {
        value = if (model == null) null else {
            val requestData = if (model is ArtistArtworkModel) model.file else model
            val request = ImageRequest.Builder(context)
                .data(requestData)
                .size(96)
                .allowHardware(false)
                // A thumbnail this small must not replace the full cover in memory.
                .memoryCachePolicy(CachePolicy.DISABLED)
                .build()
            val drawable = TrackArtworkLoader.get(context).execute(request).drawable
            withContext(Dispatchers.Default) { AcoustiQPaletteResolver.extractCoverSeedColor(drawable?.toBitmap()) }
        }
    }
    return animateColorAsState(
        targetValue = seed ?: Color.Transparent,
        animationSpec = tween(420),
        label = "coverTint",
    )
}

/** Album, track, or playlist tile for shelves and grids. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CoverTile(
    title: String,
    subtitle: String,
    model: Any?,
    onClick: () -> Unit,
    onHold: () -> Unit,
    modifier: Modifier = Modifier,
    detail: String? = null,
    shape: Shape = RoundedCornerShape(14.dp),
    fallbackIcon: ImageVector = Icons.Rounded.Album,
    centered: Boolean = false,
) {
    val colors = LocalAcoustiQColors.current
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val hold = {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        onHold()
    }
    Column(
        modifier = modifier
            .pressScale(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .onSecondaryClick(title) { hold() }
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
                onLongClick = hold,
            ),
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        CoverArt(
            model = model,
            contentDescription = null,
            shape = shape,
            fallbackIcon = fallbackIcon,
            modifier = Modifier
                .padding(bottom = 7.dp)
                .fillMaxWidth()
                .aspectRatio(1f),
        )
        Text(
            text = title,
            style = AcoustiQTypography.RowTitle.copy(fontSize = 14.sp, lineHeight = 18.sp),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (subtitle.isNotEmpty()) {
            Text(
                text = subtitle,
                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.5.sp, lineHeight = 16.sp),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (detail != null) {
            Text(
                text = detail,
                style = AcoustiQTypography.MonoBadge,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Heading of a shelf or list section, with an optional link to the full list. */
@Composable
fun SectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    val colors = LocalAcoustiQColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = AcoustiQTypography.SectionTitle,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        if (actionLabel != null) {
            PillButton(label = actionLabel, onClick = onAction)
        }
    }
}

/** Small rounded button used in headers. */
@Composable
fun PillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    filled: Boolean = false,
) {
    val colors = LocalAcoustiQColors.current
    val interaction = remember { MutableInteractionSource() }
    val content = if (filled) colors.onAccent else colors.textPrimary
    Row(
        modifier = modifier
            .pressScale(interaction)
            .clip(CircleShape)
            .background(if (filled) colors.accent else colors.surfaceElevated)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, tint = content, modifier = Modifier.size(16.dp))
        }
        Text(
            text = label,
            style = AcoustiQTypography.DockLabel.copy(fontSize = 12.5.sp, lineHeight = 16.sp),
            color = content,
            maxLines = 1,
        )
    }
}
