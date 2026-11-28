package com.sirelon.marsroverphotos.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.sirelon.marsroverphotos.data.LastViewedPhotoStore
import com.sirelon.marsroverphotos.data.database.entities.MarsImage
import com.sirelon.marsroverphotos.domain.repositories.FavoriteSortOrder
import com.sirelon.marsroverphotos.domain.repositories.ImagesRepository
import com.sirelon.marsroverphotos.domain.repositories.RoverCount
import com.sirelon.marsroverphotos.domain.repositories.RoversRepository
import com.sirelon.marsroverphotos.platform.Tracker
import com.sirelon.marsroverphotos.presentation.navigation.ScreenNames
import com.sirelon.marsroverphotos.utils.Logger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class FavoriteImagesViewModel(
    private val imagesRepository: ImagesRepository,
    private val roversRepository: RoversRepository,
    private val tracker: Tracker,
    private val lastViewedPhotoStore: LastViewedPhotoStore,
) : ViewModel() {

    data class RoverChip(val roverId: Long?, val name: String, val count: Int)
    data class FavoriteStats(val savedCount: Int, val roverCount: Int, val cameraCount: Int)

    private val _sortOrder = MutableStateFlow(FavoriteSortOrder.Recent)
    val sortOrder: StateFlow<FavoriteSortOrder> = _sortOrder.asStateFlow()

    private val _roverFilter = MutableStateFlow<Long?>(null)
    val roverFilter: StateFlow<Long?> = _roverFilter.asStateFlow()

    fun onSortChange(order: FavoriteSortOrder) {
        _sortOrder.value = order
    }

    fun onRoverFilterChange(roverId: Long?) {
        _roverFilter.value = roverId
    }

    // Drives the grid — paged, switches paging source when sort or rover filter changes.
    @OptIn(ExperimentalCoroutinesApi::class)
    val favoritePagedFlow: Flow<PagingData<MarsImage>> = combine(_sortOrder, _roverFilter) { sort, rover ->
        sort to rover
    }.flatMapLatest { (sort, rover) ->
        imagesRepository.loadFavoritePaged(sort, rover)
    }.cachedIn(viewModelScope)

    val roverChips: StateFlow<List<RoverChip>> = combine(
        imagesRepository.loadFavoriteRoverCounts(),
        roversRepository.getRovers()
    ) { counts, rovers ->
        val roverMap = rovers.associateBy { it.id }
        buildList {
            add(RoverChip(null, "All", counts.sumOf { it.count }))
            counts.sortedBy { roverMap[it.roverId]?.name ?: "" }
                .forEach { rc: RoverCount ->
                    val name = roverMap[rc.roverId]?.name ?: return@forEach
                    add(RoverChip(rc.roverId, name, rc.count))
                }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), listOf(RoverChip(null, "All", 0)))

    val stats: StateFlow<FavoriteStats?> = imagesRepository.loadFavoriteCounts()
        .map { FavoriteStats(savedCount = it.saved, roverCount = it.roverCount, cameraCount = it.cameraCount) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Returns the 0-based index of [targetId] in the current sort+filter view, or -1 if not found. */
    suspend fun findScrollIndex(targetId: String): Int =
        imagesRepository.loadFavoriteIndex(targetId, sortOrder.value, roverFilter.value)

    fun consumeLastViewedPhotoId(): String? = lastViewedPhotoStore.consume()

    fun track(event: String) {
        tracker.trackClick(event)
    }

    fun updateFavForImage(image: MarsImage) {
        viewModelScope.launch {
            try {
                imagesRepository.updateFavForImage(item = image)
                // updateFavForImage toggles, so the state it just wrote is the inverse of what we
                // were handed. Logged after the write so a failure doesn't report a favorite.
                tracker.trackFavorite(image, from = ScreenNames.FAVORITE, fav = !image.favorite)
            } catch (e: Exception) {
                Logger.e("FavoriteImagesViewModel", e) {
                    "Error updating favorite for image ${image.id}"
                }
            }
        }
    }
}
