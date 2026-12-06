package com.sirelon.marsroverphotos.presentation.navigation

/**
 * Results the Photos dialogs send back to the feed through Nav3's `ResultEventBus`. The feed
 * collects them with `ResultEffect` under the same keys.
 *
 * The keys name the rover, so a result reaches the feed it was picked for and not another rover's
 * feed further down the back stack.
 */
sealed interface DateJumpResult {
    data class Sol(val sol: Long) : DateJumpResult

    /** 1-based API page. */
    data class Page(val page: Int) : DateJumpResult

    companion object {
        fun key(roverId: Long): String = "photos-$roverId/date-jump"
    }
}

data class CameraFilterResult(val cameras: Set<String>) {
    companion object {
        fun key(roverId: Long): String = "photos-$roverId/camera-filter"
    }
}
