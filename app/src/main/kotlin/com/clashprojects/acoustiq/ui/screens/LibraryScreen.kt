package com.clashprojects.acoustiq.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.clashprojects.acoustiq.ui.chrome.bottomChromePadding
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue
import kotlin.math.sign

enum class LibrarySubTab(val label: String) {
    TRACKS("Tracks"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    GENRES("Genres"),
    FOLDERS("Folders"),
    PLAYLISTS("Playlists"),
}

/**
 * Frame of the Library tab: one list per sub-tab that swipes sideways, under a header whose title scrolls away
 * while the sub-tabs stay. [page] draws the list of a sub-tab and has to use the given padding.
 */
@Composable
fun LibraryScreen(
    subTab: LibrarySubTab,
    onSelectSubTab: (LibrarySubTab) -> Unit,
    listStates: Map<LibrarySubTab, LazyListState>,
    subtitle: (LibrarySubTab) -> String,
    topInset: Dp,
    page: @Composable (LibrarySubTab, LazyListState, PaddingValues) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val scope = rememberCoroutineScope()
    val tabs = LibrarySubTab.entries
    val pagerState = rememberPagerState(initialPage = subTab.ordinal) { tabs.size }
    val padding = PaddingValues(top = topInset + TITLE_HEIGHT + TABS_HEIGHT, bottom = bottomChromePadding)

    LaunchedEffect(pagerState.currentPage) { onSelectSubTab(tabs[pagerState.currentPage]) }

    Box(modifier = Modifier.fillMaxSize()) {
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize(), key = { it }) { index ->
            page(tabs[index], listStates.getValue(tabs[index]), padding)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(topInset + TITLE_HEIGHT + TABS_HEIGHT)
                .graphicsLayer {
                    val limit = TITLE_HEIGHT.toPx()
                    val swipe = pagerState.currentPageOffsetFraction
                    val here = listStates.getValue(tabs[pagerState.currentPage]).scrolledPx(limit)
                    val next = tabs.getOrNull(pagerState.currentPage + swipe.sign.toInt())
                    // Between two pages the header moves with the finger, from one scroll position to the other.
                    translationY = -if (next == null) here
                    else lerp(here, listStates.getValue(next).scrolledPx(limit), swipe.absoluteValue)
                }
                .background(colors.canvas)
                // Keeps a tap between the sub-tabs from reaching the row scrolled underneath.
                .pointerInput(Unit) {},
        ) {
            Column(
                modifier = Modifier
                    .padding(start = 20.dp, end = 76.dp, top = topInset + 10.dp)
                    .graphicsLayer {
                        val limit = TITLE_HEIGHT.toPx()
                        val scrolled = listStates.getValue(tabs[pagerState.currentPage]).scrolledPx(limit)
                        alpha = (1f - 1.6f * scrolled / limit).coerceIn(0f, 1f)
                    },
            ) {
                Text(text = "Library", style = AcoustiQTypography.ScreenTitle, color = colors.textPrimary, maxLines = 1)
                Text(
                    text = subtitle(tabs[pagerState.currentPage]),
                    style = AcoustiQTypography.RowSubtitle,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            SubTabs(
                tabs = tabs,
                selected = pagerState.targetPage,
                onSelect = { index -> scope.launch { pagerState.animateScrollToPage(index) } },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .height(TABS_HEIGHT),
            )
        }
    }
}

/** How far the top of the list has moved up, at most [limit]. */
private fun LazyListState.scrolledPx(limit: Float): Float {
    val visible = layoutInfo.visibleItemsInfo
    return when {
        visible.isNotEmpty() -> visible.first().let { if (it.index == 0) -it.offset.toFloat() else limit }
        firstVisibleItemIndex > 0 -> limit
        else -> firstVisibleItemScrollOffset.toFloat()
    }.coerceIn(0f, limit)
}

@Composable
private fun SubTabs(
    tabs: List<LibrarySubTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rowState = rememberLazyListState()
    LaunchedEffect(selected) { rowState.animateScrollToItem((selected - 1).coerceAtLeast(0)) }
    LazyRow(
        state = rowState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(tabs, key = { _, tab -> tab }) { index, tab ->
            ChoiceChip(label = tab.label, selected = index == selected, onClick = { onSelect(index) })
        }
    }
}

/** One of several exclusive choices. [quiet] is for a second row of choices under the main one. */
@Composable
fun ChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    quiet: Boolean = false,
) {
    val colors = LocalAcoustiQColors.current
    val fill by animateColorAsState(
        targetValue = when {
            selected && quiet -> colors.surfaceElevated
            selected -> colors.accent
            quiet -> Color.Transparent
            else -> colors.surface
        },
        label = "chipFill",
    )
    val ink by animateColorAsState(
        targetValue = when {
            selected && quiet -> colors.textPrimary
            selected -> colors.onAccent
            else -> colors.textSecondary
        },
        label = "chipInk",
    )
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(fill)
            .semantics { this.selected = selected }
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = if (quiet) 12.dp else 16.dp, vertical = if (quiet) 7.dp else 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = AcoustiQTypography.DockLabel.copy(fontSize = 13.sp, lineHeight = 17.sp),
            color = ink,
            maxLines = 1,
        )
    }
}

private val TITLE_HEIGHT = 74.dp
private val TABS_HEIGHT = 54.dp
