package com.sirelon.marsroverphotos.presentation.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * Navigation destinations for the app.
 */
@Serializable
sealed interface AppDestination : NavKey {
    sealed interface DialogDestination : AppDestination

    /**
     * A destination that owns the whole window: the nav bar/rail, ad slot, Ukraine banner and the
     * status-bar inset all animate out while it is on top. Declaring the marker here is what
     * registers a screen as fullscreen — [AppNavigation] has no per-destination list to update.
     */
    sealed interface FullscreenDestination : AppDestination

    @Serializable
    enum class ImagesSource {
        DIRECT_IDS,
        FAVORITES,
        POPULAR,

        /** Infinite rover feed — the detail pager shares the list's paged stream. */
        ROVER_FEED,
    }

    @Serializable
    data object Rovers : AppDestination

    @Serializable
    data class Photos(val roverId: Long, val camera: String? = null) : AppDestination

    @Serializable
    data class Images(
        val photoIds: List<String> = emptyList(),
        val selectedId: String? = null,
        val source: ImagesSource = ImagesSource.DIRECT_IDS,
        /** Set for [ImagesSource.ROVER_FEED] — the rover whose shared feed the pager scrolls. */
        val roverId: Long? = null,
        /** Legacy single-camera filter for [ImagesSource.ROVER_FEED]. */
        val camera: String? = null,
        /** Active camera filters for [ImagesSource.ROVER_FEED] when opened from Photos. */
        val cameras: Set<String> = emptySet(),
    ) : FullscreenDestination

    /** Dig: a deck of random raw photos to keep or skip. A top-level tab. */
    @Serializable
    data object Dig : AppDestination

    @Serializable
    data object Favorite : AppDestination

    @Serializable
    data object Popular : AppDestination

    @Serializable
    data class Mission(val roverId: Long) : AppDestination

    @Serializable
    data object About : AppDestination

    @Serializable
    data object Ukraine : AppDestination

    /**
     * Dialog destination: the "jump to a date" (sol rovers) or "jump to a page" (page rovers) sheet
     * over [Photos]. [from] is where the feed stood when the sheet opened; the choice goes back to
     * the feed as a [DateJumpResult].
     */
    @Serializable
    data class PhotosDateJumpPicker(val roverId: Long, val from: Position) : DialogDestination {
        @Serializable
        sealed interface Position {
            /** Top-visible sol of a sol-paged feed. */
            @Serializable
            data class Sol(val sol: Long) : Position

            /** Top-visible page of a page-paged feed, and the feed's photo count (0 while unknown). */
            @Serializable
            data class Page(val page: Int, val totalPhotos: Int) : Position
        }
    }

    /**
     * Dialog destination: the filters sheet (camera, date, appearance) over [Photos]. [cameras] and
     * [sol] are the feed's state when the sheet opened; the camera choice goes back to the feed as a
     * [CameraFilterResult]. Sol rovers only.
     */
    @Serializable
    data class PhotosFilters(val roverId: Long, val cameras: Set<String>, val sol: Long) : DialogDestination

    /** Full-screen scrollable list of all past releases. */
    @Serializable
    data object AllVersions : AppDestination

    /** "Support the developer": the purchasable tiers that unlock ad-free. Reached from About. */
    @Serializable
    data object Support : AppDestination

    /** Full-screen story-style pager for a single release. */
    @Serializable
    data class WhatsNewStory(val version: String, val page: Int = 0) : FullscreenDestination
}
