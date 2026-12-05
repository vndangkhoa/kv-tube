package com.kvtube.android.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kvtube.android.ui.adaptive.DeviceFormFactor
import com.kvtube.android.ui.adaptive.LocalSidebarWidthDp
import com.kvtube.android.ui.adaptive.LocalWidthClass
import com.kvtube.android.ui.adaptive.LocalWindowState
import com.kvtube.android.ui.adaptive.WidthClass
import com.kvtube.android.ui.adaptive.WindowState
import kotlin.math.roundToInt

/** Narrower cap for text-heavy screens (settings, comments, lists of rows). */
const val MaxReadableWidthDp = 760

/** Navigation rail width shown next to the content on unfolded foldables and collapsed tablets. */
const val NavRailWidthDp = 80

/** Expanded collapsible sidebar width on Tablet landscape & Desktop. */
const val SidebarExpandedWidthDp = 252

/** Horizontal content padding + grid gutter used by dense wide grids. */
const val WideGridPaddingDp = 16
const val WideGridSpacingDp = 16

/** Grid content may grow wider than the default centred cap so cards fill their columns. */
const val MaxGridContentWidthDp = 2400

/** Width available to content (minus rail/sidebar when shown) and horizontal padding. */
private fun availableGridWidthDp(windowWidthDp: Int, navChromeWidthDp: Int): Int =
    (windowWidthDp - navChromeWidthDp - 2 * WideGridPaddingDp).coerceAtLeast(320)

/**
 * Column count for video-card grids:
 * - Compact phone (< 600dp): 1 column
 * - Foldable / Medium (600–839dp): strictly 2 even columns (divides cleanly across fold)
 * - Tablet / Desktop (>= 840dp): 3–5 columns sized by ~300dp target width minus sidebar/rail
 */
fun videoGridColumnCount(windowState: WindowState, navChromeWidthDp: Int): Int = when {
    windowState.widthClass == WidthClass.Compact -> 1
    windowState.widthClass == WidthClass.Medium || windowState.formFactor == DeviceFormFactor.Foldable -> 2
    else -> {
        val avail = availableGridWidthDp(windowState.widthDp, navChromeWidthDp)
        (avail / 310f).toInt().coerceIn(3, 5)
    }
}

fun videoGridColumnCount(windowState: WindowState): Int =
    videoGridColumnCount(
        windowState = windowState,
        navChromeWidthDp = if (windowState.useNavigationRail) NavRailWidthDp else 0
    )

/** Backwards-compatible overload keyed on widthClass + windowWidthDp. */
fun videoGridColumnCount(widthClass: WidthClass, windowWidthDp: Int): Int = when (widthClass) {
    WidthClass.Compact -> 1
    WidthClass.Medium -> 2
    WidthClass.Expanded -> {
        val avail = availableGridWidthDp(windowWidthDp, navChromeWidthDp = if (widthClass.isWide) NavRailWidthDp else 0)
        (avail / 310f).toInt().coerceIn(3, 5)
    }
}

/** [GridCells] for video grids, tuned to the current window state and sidebar width. */
@Composable
fun rememberVideoGridCells(): GridCells {
    val windowState = LocalWindowState.current
    val sidebarWidthDp = LocalSidebarWidthDp.current
    val effectiveChrome = if (sidebarWidthDp > 0) sidebarWidthDp else if (windowState.useNavigationRail) NavRailWidthDp else 0
    return remember(windowState.widthClass, windowState.widthDp, windowState.formFactor, effectiveChrome) {
        GridCells.Fixed(videoGridColumnCount(windowState, effectiveChrome))
    }
}

/**
 * Column count for grids of compact horizontal rows (thumbnail + text), e.g. history & downloads:
 * Compact 1; Medium 2; Expanded 2..4.
 */
fun rowGridColumnCount(windowState: WindowState, navChromeWidthDp: Int): Int = when (windowState.widthClass) {
    WidthClass.Compact -> 1
    WidthClass.Medium -> 2
    WidthClass.Expanded -> {
        val avail = availableGridWidthDp(windowState.widthDp, navChromeWidthDp)
        (avail / 360f).toInt().coerceIn(2, 4)
    }
}

fun rowGridColumnCount(windowState: WindowState): Int =
    rowGridColumnCount(
        windowState = windowState,
        navChromeWidthDp = if (windowState.useNavigationRail) NavRailWidthDp else 0
    )

fun rowGridColumnCount(widthClass: WidthClass, windowWidthDp: Int): Int =
    if (widthClass.isCompact) 1
    else (availableGridWidthDp(windowWidthDp, navChromeWidthDp = if (widthClass.isWide) NavRailWidthDp else 0).toFloat() / 360f)
        .roundToInt().coerceIn(2, 4)

@Composable
fun rememberRowGridCells(): GridCells {
    val windowState = LocalWindowState.current
    val sidebarWidthDp = LocalSidebarWidthDp.current
    val effectiveChrome = if (sidebarWidthDp > 0) sidebarWidthDp else if (windowState.useNavigationRail) NavRailWidthDp else 0
    return remember(windowState.widthClass, windowState.widthDp, effectiveChrome) {
        GridCells.Fixed(rowGridColumnCount(windowState, effectiveChrome))
    }
}

/** Horizontal gap between video-grid cells: 16dp on wide windows, [compact] on phones. */
@Composable
fun gridHorizontalSpacing(compact: Dp = 12.dp): Dp =
    if (LocalWidthClass.current.isWide) WideGridSpacingDp.dp else compact

/** Vertical gap between video-grid rows (cards carry their own bottom padding). */
@Composable
fun gridVerticalSpacing(compact: Dp = 16.dp): Dp =
    if (LocalWidthClass.current.isWide) 12.dp else compact

/** Horizontal content padding of video grids: 16dp on every size class. */
const val GridContentPaddingDp = 16

/**
 * Fills the available space but caps the content at [maxWidth] and centres it
 * horizontally (TopCenter) so grids/lists don't stretch endlessly on huge windows.
 */
@Composable
fun CenteredContent(
    modifier: Modifier = Modifier,
    maxWidth: Dp = MaxGridContentWidthDp.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = maxWidth)
                .fillMaxSize(),
            content = content
        )
    }
}
