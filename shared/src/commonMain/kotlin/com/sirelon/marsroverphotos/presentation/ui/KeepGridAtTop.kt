package com.sirelon.marsroverphotos.presentation.ui

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect

/**
 * Keeps a grid that rests at its top there when a header item arrives late. A keyed grid holds on
 * to its first visible item, so an item inserted above it would land off screen.
 *
 * [headers] says which header items are present; a change to any of them re-applies the top. A grid
 * the user has scrolled is left alone. Runs in the apply phase, before the grid measures the change.
 */
@Composable
fun KeepGridAtTop(gridState: LazyGridState, vararg headers: Any?) {
    DisposableEffect(gridState, *headers) {
        if (gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0) {
            gridState.requestScrollToItem(0)
        }
        onDispose {}
    }
}
