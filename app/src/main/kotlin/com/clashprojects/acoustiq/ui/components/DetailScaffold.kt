package com.clashprojects.acoustiq.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.ui.chrome.bottomChromePadding
import com.clashprojects.acoustiq.ui.theme.AcoustiQPaletteResolver
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import com.clashprojects.acoustiq.ui.theme.LocalWindowWidthClass

/** Height of the bar that stays on top of a detail page, below the status bar. */
val DetailBarHeight = 56.dp

/**
 * Detail page frame: the cover colour washes in behind the header and scrolls away with it, while the
 * back button stays put and the title joins it once the header is gone. Item 0 has to be the header.
 */
@Composable
fun DetailScaffold(
    title: String,
    listState: LazyListState,
    topInset: Dp,
    onBack: () -> Unit,
    tint: State<Color>? = null,
    titleRevealOffset: Dp = 250.dp,
    trailing: @Composable () -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val density = LocalDensity.current
    val barReveal = remember(listState, density, titleRevealOffset) {
        val start = with(density) { titleRevealOffset.toPx() }
        val span = with(density) { 56.dp.toPx() }
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else ((listState.firstVisibleItemScrollOffset - start) / span).coerceIn(0f, 1f)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val wash = tint?.value ?: return@drawBehind
                if (wash.alpha <= 0f || listState.firstVisibleItemIndex > 0) return@drawBehind
                val top = -listState.firstVisibleItemScrollOffset.toFloat()
                val bottom = top + 480.dp.toPx()
                if (bottom <= 0f) return@drawBehind
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to wash.copy(alpha = wash.alpha * AcoustiQPaletteResolver.MAX_DYNAMIC_TINT_FRACTION),
                        1f to wash.copy(alpha = 0f),
                        startY = top,
                        endY = bottom,
                    ),
                    size = Size(size.width, bottom),
                )
            },
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomChromePadding),
            content = content,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind { drawRect(colors.canvas.copy(alpha = 0.96f * barReveal.value)) }
                // Keeps a tap on the bar from reaching the row scrolled underneath.
                .pointerInput(Unit) {}
                .padding(top = topInset)
                .height(DetailBarHeight)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BarIconButton(icon = Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", onClick = onBack)
            Text(
                text = title,
                style = AcoustiQTypography.RowTitle.copy(fontSize = 17.sp),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp)
                    .graphicsLayer {
                        alpha = barReveal.value
                        translationY = (1f - barReveal.value) * 8.dp.toPx()
                    },
            )
            trailing()
        }
    }
}

/** Round button for a page bar. Flat, because the bar is part of the layer the glass chrome blurs. */
@Composable
fun BarIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(44.dp)
            .pressScale(interaction, pressedScale = 0.88f)
            .clip(CircleShape)
            // Soft tonal fill stays visible on pure black AMOLED and calm on coloured washes.
            .background(colors.textPrimary.copy(alpha = if (colors.isDark) 0.10f else 0.06f))
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = colors.textPrimary,
            modifier = Modifier.size(22.dp),
        )
    }
}

/** Header of a detail page: large cover, name, one line of facts, and the two play buttons. */
@Composable
fun DetailHero(
    title: String,
    facts: String,
    model: Any?,
    topInset: Dp,
    listState: LazyListState,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onSubtitleClick: (() -> Unit)? = null,
    description: String = "",
    circular: Boolean = false,
    fallbackIcon: ImageVector = Icons.Rounded.Album,
    onCoverClick: (() -> Unit)? = null,
    customCover: (@Composable () -> Unit)? = null,
    onPlay: (() -> Unit)? = null,
    onShuffle: (() -> Unit)? = null,
) {
    val wide = LocalWindowWidthClass.current.isTabletOrWide
    val coverShape = if (circular) CircleShape else RoundedCornerShape(22.dp)
    val cover: @Composable () -> Unit = {
        if (customCover != null) {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        val scrolled = if (listState.firstVisibleItemIndex > 0) size.height
                        else listState.firstVisibleItemScrollOffset.toFloat()
                        val progress = (scrolled / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
                        translationY = scrolled * 0.28f
                        alpha = 1f - progress * 0.85f
                        scaleX = 1f - progress * 0.12f
                        scaleY = scaleX
                    }
                    .then(if (onCoverClick != null) Modifier.clickable(onClick = onCoverClick) else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                customCover()
            }
        } else {
            CoverArt(
                model = model,
                contentDescription = title,
                shape = coverShape,
                fallbackIcon = fallbackIcon,
                modifier = Modifier
                    .graphicsLayer {
                        // The cover lags behind the scroll and fades, so the list seems to slide over it.
                        val scrolled = if (listState.firstVisibleItemIndex > 0) size.height
                        else listState.firstVisibleItemScrollOffset.toFloat()
                        val progress = (scrolled / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
                        translationY = scrolled * 0.28f
                        alpha = 1f - progress * 0.85f
                        scaleX = 1f - progress * 0.12f
                        scaleY = scaleX
                    }
                    .size(if (circular) 184.dp else 224.dp)
                    .shadow(elevation = 18.dp, shape = coverShape, spotColor = Color.Black.copy(alpha = 0.6f))
                    .then(if (onCoverClick != null) Modifier.clickable(onClick = onCoverClick) else Modifier),
            )
        }
    }
    val text: @Composable (Modifier, Alignment.Horizontal, TextAlign) -> Unit = { textModifier, alignment, textAlign ->
        HeroText(title, subtitle, onSubtitleClick, description, facts, alignment, textAlign, textModifier)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = topInset + if (wide) DetailBarHeight else 40.dp, bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        if (wide) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(28.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                cover()
                text(Modifier.weight(1f), Alignment.Start, TextAlign.Start)
            }
        } else {
            cover()
            text(Modifier.fillMaxWidth(), Alignment.CenterHorizontally, TextAlign.Center)
        }
        if (onPlay != null && onShuffle != null) {
            PlayShuffleRow(onPlay = onPlay, onShuffle = onShuffle)
        }
    }
}

@Composable
private fun HeroText(
    title: String,
    subtitle: String?,
    onSubtitleClick: (() -> Unit)?,
    description: String,
    facts: String,
    alignment: Alignment.Horizontal,
    textAlign: TextAlign,
    modifier: Modifier,
) {
    val colors = LocalAcoustiQColors.current
    Column(
        modifier = modifier,
        horizontalAlignment = alignment,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = title,
            style = AcoustiQTypography.ScreenTitle.copy(fontSize = 27.sp, lineHeight = 33.sp),
            color = colors.textPrimary,
            textAlign = textAlign,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = AcoustiQTypography.RowTitle.copy(fontSize = 16.sp),
                color = colors.accent,
                textAlign = textAlign,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (onSubtitleClick != null) {
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onSubtitleClick)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                } else {
                    Modifier
                },
            )
        }
        if (description.isNotBlank()) {
            Text(
                text = description,
                style = AcoustiQTypography.RowSubtitle,
                color = colors.textSecondary,
                textAlign = textAlign,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = facts,
            style = AcoustiQTypography.MonoBadge.copy(fontSize = 12.5.sp, lineHeight = 17.sp),
            color = colors.textSecondary,
            textAlign = textAlign,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun PlayShuffleRow(
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .widthIn(max = 460.dp)
            .fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        WideButton(Icons.Rounded.PlayArrow, "Play", filled = true, onClick = onPlay, modifier = Modifier.weight(1f))
        WideButton(Icons.Rounded.Shuffle, "Shuffle", filled = false, onClick = onShuffle, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun WideButton(
    icon: ImageVector,
    label: String,
    filled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    val interaction = remember { MutableInteractionSource() }
    val content = if (filled) colors.onAccent else colors.textPrimary
    Row(
        modifier = modifier
            .pressScale(interaction)
            .height(50.dp)
            .clip(RoundedCornerShape(17.dp))
            .background(if (filled) colors.accent else colors.textPrimary.copy(alpha = 0.10f))
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = content, modifier = Modifier.size(21.dp))
        Text(text = label, style = AcoustiQTypography.RowTitle, color = content, maxLines = 1)
    }
}
