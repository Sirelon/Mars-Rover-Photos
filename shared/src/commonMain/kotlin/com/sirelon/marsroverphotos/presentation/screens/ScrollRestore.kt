package com.sirelon.marsroverphotos.presentation.screens

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.withTimeoutOrNull

internal const val SCROLL_RESTORE_TIMEOUT_MS = 3000L

/** Longer than the animation that brings the nav bar and the ad back after the viewer closes. */
private const val CHROME_RETURN_MS = 1_000L

/**
 * Keeps the item at [index] whole while the nav bar and the ad slot slide back in under the grid.
 * They shrink the grid from below, which would cover a restored photo in the bottom row. Stops as
 * soon as the user scrolls.
 */
internal suspend fun LazyGridState.keepAboveReturningChrome(index: Int) {
    // A shrinking viewport leaves the scroll position alone, so any other position is the user's.
    var restored = scrollPosition()
    withTimeoutOrNull(CHROME_RETURN_MS) {
        snapshotFlow { layoutInfo.viewportSize.height }
            .takeWhile { !isScrollInProgress && scrollPosition() == restored }
            .collect {
                // On skipped frames the chrome arrives at once and covers the whole item.
                if (layoutInfo.visibleItemsInfo.none { it.index == index }) scrollToItem(index)
                val covered = coveredHeight(index)
                if (covered > 0) scrollBy(covered.toFloat())
                restored = scrollPosition()
            }
    }
}

private fun LazyGridState.scrollPosition() = firstVisibleItemIndex to firstVisibleItemScrollOffset

/** How much of the item at [index] is below the visible part of the grid, in pixels. */
private fun LazyGridState.coveredHeight(index: Int): Int {
    val item = layoutInfo.visibleItemsInfo.find { it.index == index } ?: return 0
    return item.offset.y + item.size.height - (layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding)
}
