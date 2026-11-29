package com.sirelon.marsroverphotos.presentation.ui

import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/**
 * The vertical extent of gesture exclusion the system takes into account (see
 * `View.setSystemGestureExclusionRects`). A platform limit, not a design value.
 */
private val SystemGestureExclusionLimit = 200.dp

@Composable
actual fun Modifier.excludeFromSystemGestures(): Modifier {
    val limit = with(LocalDensity.current) { SystemGestureExclusionLimit.toPx() }
    return systemGestureExclusion { coordinates ->
        val height = coordinates.size.height.toFloat()
        // The middle of the element is where a thumb starts a swipe.
        val band = minOf(height, limit)
        val top = (height - band) / 2
        // From one edge of the window to the other, not of the element: the system decides on
        // "back" where the finger lands, and that is in the margin between the element and the edge.
        val left = -coordinates.localToRoot(Offset.Zero).x
        val right = left + coordinates.findRootCoordinates().size.width
        Rect(left = left, top = top, right = right, bottom = top + band)
    }
}
