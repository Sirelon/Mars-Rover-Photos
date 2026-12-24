package com.sirelon.marsroverphotos.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import com.sirelon.marsroverphotos.data.database.entities.MarsImage
import com.sirelon.marsroverphotos.domain.models.PhotoInteraction
import com.sirelon.marsroverphotos.data.paging.FeedMode
import com.sirelon.marsroverphotos.data.paging.ImagesSearchPagingSource
import com.sirelon.marsroverphotos.data.LastViewedPhotoStore
import com.sirelon.marsroverphotos.data.paging.RoverFeedPager
import com.sirelon.marsroverphotos.data.paging.pageQuery
import com.sirelon.marsroverphotos.data.paging.usesPageFeed
import com.sirelon.marsroverphotos.domain.models.mission.RoverMissionData
import com.sirelon.marsroverphotos.domain.repositories.ImagesRepository
import com.sirelon.marsroverphotos.domain.repositories.RoversRepository
import com.sirelon.marsroverphotos.platform.ImageOperationResult
import com.sirelon.marsroverphotos.platform.ImageOperations
import com.sirelon.marsroverphotos.platform.Tracker
import com.sirelon.marsroverphotos.platform.WallpaperResult
import com.sirelon.marsroverphotos.presentation.review.ReviewPrompter
import com.sirelon.marsroverphotos.presentation.navigation.AppDestination
import com.sirelon.marsroverphotos.presentation.navigation.ScreenNames
import com.sirelon.marsroverphotos.utils.Logger
import com.sirelon.marsroverphotos.utils.nasaImageOrigUrl
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/**
 * ViewModel for the fullscreen image viewer.
 *
 * Delivers the pager content as a single [PagingData] stream regardless of source:
 *  - [AppDestination.ImagesSource.ROVER_FEED] shares the list's [RoverFeedPager] stream, so the
 *    pager can swipe infinitely in both directions (loading adjacent days) in sync with the list.
 *  - All other sources wrap their finite list as a single static page via [PagingData.from].
 *
 * Created on 22.08.2020 18:59 for Mars-Rover-Photos.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ImageViewModel(
    private val imagesRepository: ImagesRepository,
    private val roversRepository: RoversRepository,
    private val imageOperations: ImageOperations,
    private val roverFeedPager: RoverFeedPager,
    private val lastViewedPhotoStore: LastViewedPhotoStore,
    private val tracker: Tracker,
    private val reviewPrompter: ReviewPrompter,
) : ViewModel() {

    private val idsEmitter = MutableStateFlow<List<String>>(emptyList())
    private val sourceEmitter = MutableStateFlow(AppDestination.ImagesSource.DIRECT_IDS)
    private val uiEventEmitter = Channel<UiEvent>(capacity = Channel.BUFFERED)
    private val hideUiEmitter = MutableStateFlow(false)
    private val zoomTracked = mutableSetOf<String>()

    /** Flow of UI events (photo saved, errors, etc.). */
    val uiEvent: Flow<UiEvent> = uiEventEmitter.receiveAsFlow()

    /** Whether this platform offers "Set as wallpaper" (not on desktop). */
    val canSetWallpaper: StateFlow<Boolean> = MutableStateFlow(imageOperations.canSetWallpaper).asStateFlow()

    /** Whether to hide UI chrome (toolbar, controls). */
    val hideUi: StateFlow<Boolean> = hideUiEmitter

    /** Paged images for the pager — see class doc for per-source behavior. */
    val pagedImages: Flow<PagingData<MarsImage>> =
        combine(idsEmitter, sourceEmitter) { ids, source -> ids to source }
            .flatMapLatest { (ids, source) ->
                when (source) {
                    AppDestination.ImagesSource.ROVER_FEED -> roverFeedPager.pagedFlow

                    AppDestination.ImagesSource.DIRECT_IDS ->
                        if (ids.isEmpty()) {
                            flowOf(PagingData.empty())
                        } else {
                            imagesRepository.loadImages(ids).map { PagingData.from(it) }
                        }

                    AppDestination.ImagesSource.FAVORITES ->
                        imagesRepository.loadFavoriteImages().map { PagingData.from(it) }

                    AppDestination.ImagesSource.POPULAR ->
                        imagesRepository.loadPopularImages().map { PagingData.from(it) }
                }
            }

    /** Set the source + ids to display. */
    fun setImageSource(
        source: AppDestination.ImagesSource,
        ids: List<String>,
        selectedId: String?,
        roverId: Long?,
        camera: String?,
        cameras: Set<String>,
    ) {
        sourceEmitter.value = source
        idsEmitter.value = ids
        if (source == AppDestination.ImagesSource.ROVER_FEED) {
            restoreRoverFeedIfNeeded(
                roverId = roverId,
                selectedId = selectedId,
                camera = camera,
                cameras = cameras,
            )
        }
    }

    private fun restoreRoverFeedIfNeeded(
        roverId: Long?,
        selectedId: String?,
        camera: String?,
        cameras: Set<String>,
    ) {
        if (roverId == null) return

        val current = roverFeedPager.currentParams

        if (roverId.usesPageFeed()) {
            if (current?.roverId == roverId && current.mode is FeedMode.Page) return
            viewModelScope.launch {
                // Anchor at the page containing the photo being viewed (MarsImage.order encodes
                // its global API index); if it isn't cached, fall back to a random page like the
                // list's default behavior.
                val anchorPage = selectedId
                    ?.let { imagesRepository.loadImages(listOf(it)).first().firstOrNull()?.order }
                    ?.let { it / ImagesSearchPagingSource.PAGE_SIZE + 1 }
                roverFeedPager.setFeed(
                    roverId = roverId,
                    mode = FeedMode.Page(roverId.pageQuery(), anchorPage = anchorPage),
                )
            }
            return
        }

        val effectiveCameras = if (cameras.isNotEmpty()) cameras else if (camera != null) setOf(camera) else emptySet()
        if (current?.roverId == roverId && current.solMode?.cameras == effectiveCameras) return

        viewModelScope.launch {
            val rover = roversRepository.loadRoverById(roverId) ?: return@launch
            val selectedSol = selectedId
                ?.let { imagesRepository.loadImages(listOf(it)).first().firstOrNull()?.sol }
            // Same bounds the list feed uses: a mission whose first images come well after
            // landing must not have the viewer scan back through the empty sols before them.
            val minSol = RoverMissionData.getMinSol(rover.id)
            val maxSol = rover.maxSol.coerceAtLeast(minSol + 1)
            val anchorSol = selectedSol ?: (rover.maxSol - 1).coerceAtLeast(minSol)
            roverFeedPager.setFeed(
                roverId = rover.id,
                mode = FeedMode.Sol(
                    anchorSol = anchorSol.coerceIn(minSol, maxSol),
                    minSol = minSol,
                    maxSol = maxSol,
                    cameras = effectiveCameras,
                ),
            )
        }
    }

    /**
     * Set favorite to an explicit [favorite] state (the UI tracks the desired value, so this
     * stays correct across repeated taps even though the paged item isn't reactively updated).
     * [ImagesRepository.setFavorite] ensures the row exists first for not-yet-cached feed photos.
     */
    val favoriteOverrides get() = roverFeedPager.favoriteOverrides

    fun setFavorite(image: MarsImage, favorite: Boolean) {
        val previous = roverFeedPager.favoriteOverrides[image.id]
        roverFeedPager.favoriteOverrides[image.id] = favorite
        viewModelScope.launch {
            try {
                imagesRepository.setFavorite(image, favorite)
                tracker.trackFavorite(image, from = ScreenNames.PHOTO_DETAIL, fav = favorite)
                if (favorite) reviewPrompter.onDelightAction()
            } catch (e: Exception) {
                // The write failed, so the heart must not keep showing the state that was never saved.
                if (previous == null) roverFeedPager.favoriteOverrides.remove(image.id)
                else roverFeedPager.favoriteOverrides[image.id] = previous
                Logger.e("ImageViewModel", e) { "Error setting favorite for image ${image.id}" }
            }
        }
    }

    /** Save an image to device storage. */
    fun saveImage(photo: MarsImage) {
        val fullResPhoto = photo.copy(imageUrl = nasaImageOrigUrl(photo.imageUrl))
        viewModelScope.launch {
            when (val result = imageOperations.saveImage(fullResPhoto)) {
                is ImageOperationResult.Success -> {
                    Logger.d("ImageViewModel") { "Image saved: ${result.openUri}" }
                    tracker.trackSave(photo)
                    imagesRepository.recordInteraction(photo, PhotoInteraction.Saved)
                    reviewPrompter.onDelightAction()
                    uiEventEmitter.send(UiEvent.PhotoSaved(result.openUri))
                }
                is ImageOperationResult.Error -> {
                    Logger.e("ImageViewModel", null) { "Error saving image: ${result.error}" }
                    uiEventEmitter.send(UiEvent.PhotoSaveError(result.error))
                }
            }
        }
    }

    /** Offer the full-resolution photo as the wallpaper; see [ImageOperations.setAsWallpaper]. */
    fun setAsWallpaper(photo: MarsImage) {
        val fullResPhoto = photo.copy(imageUrl = nasaImageOrigUrl(photo.imageUrl))
        viewModelScope.launch {
            when (val result = imageOperations.setAsWallpaper(fullResPhoto)) {
                WallpaperResult.Opened, WallpaperResult.SavedToPhotos -> {
                    tracker.trackEvent("set_wallpaper", mapOf("photo_id" to photo.id))
                    reviewPrompter.onDelightAction()
                    if (result == WallpaperResult.SavedToPhotos) uiEventEmitter.send(UiEvent.WallpaperSavedToPhotos)
                }
                is WallpaperResult.Error -> {
                    Logger.e("ImageViewModel", null) { "Error setting wallpaper: ${result.error}" }
                    uiEventEmitter.send(UiEvent.WallpaperError(result.error))
                }
            }
        }
    }

    /** Share an image via platform share mechanisms. */
    fun shareMarsImage(marsImage: MarsImage) {
        val fullResImage = marsImage.copy(imageUrl = nasaImageOrigUrl(marsImage.imageUrl))
        viewModelScope.launch {
            when (val result = imageOperations.shareImage(fullResImage)) {
                is ImageOperationResult.Success -> {
                    Logger.d("ImageViewModel") { "Image shared successfully" }
                    // The chosen target app isn't reported back by the KMP share sheet.
                    tracker.trackShare(marsImage, packageName = null)
                    imagesRepository.recordInteraction(marsImage, PhotoInteraction.Shared)
                    reviewPrompter.onDelightAction()
                }
                is ImageOperationResult.Error -> {
                    Logger.e("ImageViewModel", null) { "Error sharing image: ${result.error}" }
                    uiEventEmitter.send(UiEvent.ShareError(result.error))
                }
            }
        }
    }

    /** The photo the pager is closest to snapping to — drives the title and scroll restore. */
    fun onShown(marsPhoto: MarsImage, page: Int) {
        Logger.d("ImageViewModel") { "Photo shown: ${marsPhoto.id} at page $page" }
        // Remember the photo currently on screen so the originating list can restore its scroll
        // position to it when the viewer closes (the photo the user swiped to, not the one tapped).
        // The rover feed shares its pager; other sources (Favorites/Popular) use the shared store.
        if (sourceEmitter.value == AppDestination.ImagesSource.ROVER_FEED) {
            roverFeedPager.setLastViewedPhotoId(marsPhoto.id)
        } else {
            lastViewedPhotoStore.set(marsPhoto.id)
        }
    }

    /** The photo the pager actually settled on — the honest signal for a "seen" event. */
    fun onSeen(marsPhoto: MarsImage) {
        tracker.trackSeen(marsPhoto)
        imagesRepository.recordInteraction(marsPhoto, PhotoInteraction.Seen)
    }

    /**
     * Pinch-zoom on a photo. Logged once per photo per viewer session — the gesture emits a scale
     * on every frame, so an unguarded call would flood analytics.
     */
    fun onZoomed(photo: MarsImage) {
        if (zoomTracked.add(photo.id)) {
            tracker.trackScale(photo)
            imagesRepository.recordInteraction(photo, PhotoInteraction.Zoomed)
        }
    }

    /** Toggle UI visibility (toolbar, controls). */
    fun onTap() {
        hideUiEmitter.value = !hideUiEmitter.value
        tracker.trackClick("tap_fullscreen_photo")
    }
}

/**
 * Sealed class for UI events.
 */
sealed class UiEvent {
    /** Photo was saved successfully; [openUri] opens it, null when it cannot be opened. */
    data class PhotoSaved(val openUri: String?) : UiEvent()

    /** Error occurred while saving photo. */
    data class PhotoSaveError(val errorMessage: String) : UiEvent()

    /** Error occurred while sharing photo. */
    data class ShareError(val errorMessage: String) : UiEvent()

    /** iOS saved the photo to Photos for the user to set as wallpaper there. */
    data object WallpaperSavedToPhotos : UiEvent()

    /** Error occurred while preparing the wallpaper. */
    data class WallpaperError(val errorMessage: String) : UiEvent()
}
