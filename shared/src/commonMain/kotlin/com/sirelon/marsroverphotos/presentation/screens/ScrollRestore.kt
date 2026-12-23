package com.sirelon.marsroverphotos.presentation.screens

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.withTimeoutOrNull

internal const val SCROLL_RESTORE_TIMEOUT_MS = 3000L

/** Longer than the animation that brings the nav bar and the ad back after the viewer closes. */
private const val CHROME_RETURN_MS = 1_000L

/**
 * Keeps the item at [index] whole while the nav bar and the ad slot slide back in under the grid.
 * They shrink the grid from below, which would cover a restored photo in the bottom row.
 */
internal suspend fun LazyGridState.keepAboveReturningChrome(index: Int) {
    withTimeoutOrNull(CHROME_RETURN_MS) {
        snapshotFlow { layoutInfo.viewportSize.height }.collect {
            val item = layoutInfo.visibleItemsInfo.find { it.index == index } ?: return@collect
            val visibleBottom = layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding
            val covered = item.offset.y + item.size.height - visibleBottom
            if (covered > 0) scrollBy(covered.toFloat())
        }
    }
}
