package com.clashprojects.acoustiq.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.SmartCollection
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import com.clashprojects.acoustiq.ui.theme.LocalWindowWidthClass

/** Atmospheric color recipes for system collection covers (zero inner icon boxes). */
enum class CollectionArtTheme(
    val darkOrbA: Color,
    val darkBase: Color,
    val darkOrbB: Color,
    val darkOrbC: Color,
    val lightOrbA: Color,
    val lightBase: Color,
    val lightOrbB: Color,
    val orbAFraction: Offset,
    val orbBFraction: Offset,
) {
    LIKED(
        darkOrbA = Color(0xFF446276).copy(alpha = 0.56f),
        darkBase = Color(0xFF111317),
        darkOrbB = Color(0xFF92444E).copy(alpha = 0.52f),
        darkOrbC = Color(0xFF2B2D3A).copy(alpha = 0.36f),
        lightOrbA = Color(0xFFB6CAD8).copy(alpha = 0.62f),
        lightBase = Color(0xFFF2EFF0),
        lightOrbB = Color(0xFFE8B2B8).copy(alpha = 0.54f),
        orbAFraction = Offset(0.16f, 0.12f),
        orbBFraction = Offset(0.84f, 0.22f),
    ),
    MOST_PLAYED(
        darkOrbA = Color(0xFFA8542A).copy(alpha = 0.52f),
        darkBase = Color(0xFF120C0B),
        darkOrbB = Color(0xFF702A36).copy(alpha = 0.48f),
        darkOrbC = Color(0xFF4A201C).copy(alpha = 0.42f),
        lightOrbA = Color(0xFFEBA880).copy(alpha = 0.62f),
        lightBase = Color(0xFFF7EFEA),
        lightOrbB = Color(0xFFE2AAB2).copy(alpha = 0.50f),
        orbAFraction = Offset(0.24f, 0.08f),
        orbBFraction = Offset(0.86f, 0.24f),
    ),
    RECENTLY_PLAYED(
        darkOrbA = Color(0xFF38689A).copy(alpha = 0.50f),
        darkBase = Color(0xFF0B0F16),
        darkOrbB = Color(0xFF2C4876).copy(alpha = 0.44f),
        darkOrbC = Color(0xFF1D3048).copy(alpha = 0.36f),
        lightOrbA = Color(0xFFA2C2E4).copy(alpha = 0.58f),
        lightBase = Color(0xFFECF1F8),
        lightOrbB = Color(0xFFB0C4E4).copy(alpha = 0.48f),
        orbAFraction = Offset(0.22f, 0.10f),
        orbBFraction = Offset(0.84f, 0.28f),
    ),
    RECENTLY_ADDED(
        darkOrbA = Color(0xFF307660).copy(alpha = 0.48f),
        darkBase = Color(0xFF0A1210),
        darkOrbB = Color(0xFF244E56).copy(alpha = 0.44f),
        darkOrbC = Color(0xFF183834).copy(alpha = 0.36f),
        lightOrbA = Color(0xFF9AD2BE).copy(alpha = 0.56f),
        lightBase = Color(0xFFEBF5F2),
        lightOrbB = Color(0xFFA2CAD0).copy(alpha = 0.46f),
        orbAFraction = Offset(0.80f, 0.10f),
        orbBFraction = Offset(0.20f, 0.24f),
    ),
    HI_RES(
        darkOrbA = Color(0xFF5C52A8).copy(alpha = 0.50f),
        darkBase = Color(0xFF0C0C15),
        darkOrbB = Color(0xFF3E5494).copy(alpha = 0.46f),
        darkOrbC = Color(0xFF2C2958).copy(alpha = 0.38f),
        lightOrbA = Color(0xFFBAB4EC).copy(alpha = 0.58f),
        lightBase = Color(0xFFEFEFF8),
        lightOrbB = Color(0xFFACBEE8).copy(alpha = 0.50f),
        orbAFraction = Offset(0.30f, 0.08f),
        orbBFraction = Offset(0.82f, 0.22f),
    ),
    NEVER_PLAYED(
        darkOrbA = Color(0xFF4C6880).copy(alpha = 0.46f),
        darkBase = Color(0xFF0B0E12),
        darkOrbB = Color(0xFF3E4A62).copy(alpha = 0.44f),
        darkOrbC = Color(0xFF242E3C).copy(alpha = 0.42f),
        lightOrbA = Color(0xFFA4BAD0).copy(alpha = 0.56f),
        lightBase = Color(0xFFEDF1F6),
        lightOrbB = Color(0xFFB2BAD0).copy(alpha = 0.48f),
        orbAFraction = Offset(0.18f, 0.10f),
        orbBFraction = Offset(0.84f, 0.26f),
    ),
    PLAYLIST(
        darkOrbA = Color(0xFF5D466A).copy(alpha = 0.48f),
        darkBase = Color(0xFF100E13),
        darkOrbB = Color(0xFF414568).copy(alpha = 0.42f),
        darkOrbC = Color(0xFF2B2234).copy(alpha = 0.36f),
        lightOrbA = Color(0xFFD5C6DC).copy(alpha = 0.56f),
        lightBase = Color(0xFFF1EEF3),
        lightOrbB = Color(0xFFC2C6DE).copy(alpha = 0.46f),
        orbAFraction = Offset(0.20f, 0.10f),
        orbBFraction = Offset(0.82f, 0.24f),
    ),
}

fun SmartCollection.artTheme(): CollectionArtTheme = when (this) {
    SmartCollection.MOST_PLAYED -> CollectionArtTheme.MOST_PLAYED
    SmartCollection.RECENTLY_PLAYED -> CollectionArtTheme.RECENTLY_PLAYED
    SmartCollection.RECENTLY_ADDED -> CollectionArtTheme.RECENTLY_ADDED
    SmartCollection.HI_RES -> CollectionArtTheme.HI_RES
    SmartCollection.NEVER_PLAYED -> CollectionArtTheme.NEVER_PLAYED
}

/** Paints a calm layered radial wash matching [theme] with zero bitmap overhead. */
@Composable
fun CollectionArtBackground(
    theme: CollectionArtTheme,
    isDark: Boolean,
    fadeToCanvas: Color? = null,
    modifier: Modifier = Modifier,
) {
    val orbA = if (isDark) theme.darkOrbA else theme.lightOrbA
    val base = if (isDark) theme.darkBase else theme.lightBase
    val orbB = if (isDark) theme.darkOrbB else theme.lightOrbB
    Canvas(modifier = modifier) {
        drawRect(base)
        val maxDim = size.maxDimension.coerceAtLeast(1f)
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(orbA, Color.Transparent),
                center = Offset(size.width * theme.orbAFraction.x, size.height * theme.orbAFraction.y),
                radius = maxDim * 0.96f,
            ),
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(orbB, Color.Transparent),
                center = Offset(size.width * theme.orbBFraction.x, size.height * theme.orbBFraction.y),
                radius = maxDim * 0.90f,
            ),
        )
        if (isDark) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(theme.darkOrbC, Color.Transparent),
                    center = Offset(size.width * 0.50f, size.height * 0.42f),
                    radius = maxDim * 0.88f,
                ),
            )
        }
        if (fadeToCanvas != null) {
            // Ease-out stops prevent a visible seam above the track list on dark OLED screens.
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.24f to fadeToCanvas.copy(alpha = 0.10f),
                    0.50f to fadeToCanvas.copy(alpha = 0.36f),
                    0.76f to fadeToCanvas.copy(alpha = 0.76f),
                    1f to fadeToCanvas,
                ),
            )
        }
    }
}

/** Full-cover atmospheric square with a bare centered icon (zero inner icon box). */
@Composable
fun CollectionArtTile(
    theme: CollectionArtTheme,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(11.dp),
    iconFraction: Float = 0.50f,
) {
    val colors = LocalAcoustiQColors.current
    val ink = if (colors.isDark) Color.White.copy(alpha = 0.94f) else Color(0xFF0F1218).copy(alpha = 0.88f)
    Box(
        modifier = modifier.clip(shape),
        contentAlignment = Alignment.Center,
    ) {
        CollectionArtBackground(
            theme = theme,
            isDark = colors.isDark,
            modifier = Modifier.fillMaxSize(),
        )
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = ink,
            modifier = Modifier.fillMaxSize(iconFraction),
        )
    }
}

/** Full-bleed atmospheric header for Liked Songs and automatic smart collections. */
@Composable
fun CollectionBleedHero(
    title: String,
    facts: String,
    theme: CollectionArtTheme,
    icon: ImageVector,
    topInset: Dp,
    listState: LazyListState,
    modifier: Modifier = Modifier,
    description: String = "",
    onPlay: (() -> Unit)? = null,
    onShuffle: (() -> Unit)? = null,
) {
    val colors = LocalAcoustiQColors.current
    val wide = LocalWindowWidthClass.current.isTabletOrWide
    val ink = if (colors.isDark) Color.White.copy(alpha = 0.94f) else Color(0xFF0F1218).copy(alpha = 0.88f)

    Box(modifier = modifier.fillMaxWidth()) {
        CollectionArtBackground(
            theme = theme,
            isDark = colors.isDark,
            fadeToCanvas = colors.canvas,
            modifier = Modifier.matchParentSize(),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = topInset + DetailBarHeight + if (wide) 8.dp else 16.dp,
                    bottom = 18.dp,
                ),
            horizontalAlignment = if (wide) Alignment.Start else Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            if (wide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = ink,
                        modifier = Modifier
                            .size(124.dp)
                            .graphicsLayer {
                                val scrolled = if (listState.firstVisibleItemIndex > 0) size.height
                                else listState.firstVisibleItemScrollOffset.toFloat()
                                val progress = (scrolled / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
                                translationY = scrolled * 0.24f
                                alpha = 1f - progress * 0.85f
                                scaleX = 1f - progress * 0.10f
                                scaleY = scaleX
                            },
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = title,
                            style = AcoustiQTypography.ScreenTitle.copy(fontSize = 30.sp, lineHeight = 36.sp),
                            color = colors.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (description.isNotBlank()) {
                            Text(
                                text = description,
                                style = AcoustiQTypography.RowSubtitle,
                                color = colors.textSecondary,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = facts,
                            style = AcoustiQTypography.MonoBadge.copy(fontSize = 12.5.sp, lineHeight = 17.sp),
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = ink,
                    modifier = Modifier
                        .padding(vertical = 12.dp)
                        .size(116.dp)
                        .graphicsLayer {
                            val scrolled = if (listState.firstVisibleItemIndex > 0) size.height
                            else listState.firstVisibleItemScrollOffset.toFloat()
                            val progress = (scrolled / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
                            translationY = scrolled * 0.26f
                            alpha = 1f - progress * 0.85f
                            scaleX = 1f - progress * 0.12f
                            scaleY = scaleX
                        },
                )
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = title,
                        style = AcoustiQTypography.ScreenTitle.copy(fontSize = 28.sp, lineHeight = 34.sp),
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (description.isNotBlank()) {
                        Text(
                            text = description,
                            style = AcoustiQTypography.RowSubtitle,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = facts,
                        style = AcoustiQTypography.MonoBadge.copy(fontSize = 12.5.sp, lineHeight = 17.sp),
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (onPlay != null && onShuffle != null) {
                PlayShuffleRow(onPlay = onPlay, onShuffle = onShuffle)
            }
        }
    }
}

/** Up to three covers fanned out like a hand of cards, the first one in front. */
@Composable
fun CoverFan(
    covers: List<Any?>,
    modifier: Modifier = Modifier,
    cardSize: Dp = 100.dp,
    stepOffset: Dp = 21.dp,
) {
    val fanWidth = cardSize + stepOffset * (covers.size.coerceAtLeast(1) - 1) + 12.dp
    Box(
        modifier = modifier.size(width = fanWidth, height = cardSize + 32.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        for (i in covers.indices.reversed()) {
            CoverArt(
                model = covers[i],
                contentDescription = null,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .offset(x = stepOffset * i)
                    .graphicsLayer {
                        rotationZ = i * 7f
                        scaleX = 1f - i * 0.12f
                        scaleY = scaleX
                    }
                    .shadow(elevation = (12 - i * 3).dp, shape = RoundedCornerShape(16.dp))
                    .size(cardSize),
            )
        }
    }
}

/** User playlist cover: custom photo first, then 2x2 collage (or single cover), then calm system art. */
@Composable
fun PlaylistCollageArt(
    tracks: List<AudioTrack>,
    customCoverUri: String?,
    fallbackIcon: ImageVector,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
) {
    val colors = LocalAcoustiQColors.current
    val context = LocalContext.current
    val cleanCustom = customCoverUri?.takeIf { it.isNotBlank() }
    val imageLoader = remember(context) { TrackArtworkLoader.get(context) }

    if (cleanCustom != null) {
        CoverArt(
            model = cleanCustom,
            contentDescription = null,
            shape = shape,
            fallbackIcon = fallbackIcon,
            modifier = modifier,
        )
        return
    }

    val collageModels = remember(tracks) {
        tracks.filter { it.hasCover }
            .distinctBy { it.albumId.takeIf { id -> id > 0L } ?: it.id }
            .take(4)
            .map { it.toArtworkModel() }
    }

    when {
        collageModels.size >= 4 -> {
            Column(
                modifier = modifier
                    .clip(shape)
                    .background(colors.canvas),
                verticalArrangement = Arrangement.spacedBy(1.5.dp),
            ) {
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(1.5.dp),
                ) {
                    AsyncImage(
                        model = collageModels[0],
                        imageLoader = imageLoader,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                    AsyncImage(
                        model = collageModels[1],
                        imageLoader = imageLoader,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(1.5.dp),
                ) {
                    AsyncImage(
                        model = collageModels[2],
                        imageLoader = imageLoader,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                    AsyncImage(
                        model = collageModels[3],
                        imageLoader = imageLoader,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
        }
        collageModels.isNotEmpty() -> {
            CoverArt(
                model = collageModels.first(),
                contentDescription = null,
                shape = shape,
                fallbackIcon = fallbackIcon,
                modifier = modifier,
            )
        }
        else -> {
            CollectionArtTile(
                theme = CollectionArtTheme.PLAYLIST,
                icon = fallbackIcon,
                shape = shape,
                modifier = modifier,
            )
        }
    }
}
