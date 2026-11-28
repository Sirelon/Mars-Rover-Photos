package com.sirelon.marsroverphotos.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.insertSeparators
import androidx.paging.map as pagingMap
import com.sirelon.marsroverphotos.data.database.entities.MarsImage
import com.sirelon.marsroverphotos.data.paging.FeedMode
import com.sirelon.marsroverphotos.data.paging.ImagesSearchPagingSource
import com.sirelon.marsroverphotos.data.paging.RoverFeedPager
import com.sirelon.marsroverphotos.data.paging.pageQuery
import com.sirelon.marsroverphotos.data.paging.usesPageFeed
import com.sirelon.marsroverphotos.domain.models.CURIOSITY_ID
import com.sirelon.marsroverphotos.domain.models.EducationalFact
import com.sirelon.marsroverphotos.domain.models.Rover
import com.sirelon.marsroverphotos.domain.repositories.FactsRepository
import com.sirelon.marsroverphotos.domain.repositories.ImagesRepository
import com.sirelon.marsroverphotos.domain.models.mission.RoverMissionData
import com.sirelon.marsroverphotos.domain.repositories.PhotosRepository
import com.sirelon.marsroverphotos.domain.repositories.RoversRepository
import com.sirelon.marsroverphotos.domain.settings.AppSettings
import com.sirelon.marsroverphotos.platform.Tracker
import com.sirelon.marsroverphotos.presentation.models.GridItem
import com.sirelon.marsroverphotos.presentation.navigation.ScreenNames
import com.sirelon.marsroverphotos.presentation.screens.feedModeParam
import com.sirelon.marsroverphotos.utils.Logger
import com.sirelon.marsroverphotos.utils.RoverDateUtil
import com.sirelon.marsroverphotos.utils.formatDisplayDate
import kotlin.time.Clock
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.random.Random

/**
 * ViewModel for the photos screen — an infinite bidirectional feed paged by sol (sol mode) or
 * by API page number anchored at a random page (page mode for Spirit/Opportunity).
 *
 * The feed lives in the shared [RoverFeedPager]. This ViewModel:
 *  - selects [FeedMode] per rover,
 *  - layers date-section headers and educational facts (sol mode only),
 *  - tracks the top-visible sol for the floating header and pickers (sol mode only).
 *
 * Created on 21.02.2021 20:25 for Mars-Rover-Photos.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PhotosViewModel(
    private val roversRepository: RoversRepository,
    private val photosRepository: PhotosRepository,
    private val factsRepository: FactsRepository,
    private val appSettings: AppSettings,
    private val roverFeedPager: RoverFeedPager,
    private val imagesRepository: ImagesRepository,
    private val tracker: Tracker,
) : ViewModel() {

    private val roverIdEmitter = MutableStateFlow<Long?>(null)
    private val cameraFilterEmitter = MutableStateFlow<Set<String>>(emptySet())

    /** Top-visible sol — drives the floating header chip and the Sol/Earth pickers (sol mode only). */
    private val visibleSolEmitter = MutableStateFlow<Long?>(null)

    private val visiblePageEmitter = MutableStateFlow(1)

    /** Top-visible API page — drives the floating chip and the page picker (page mode only). */
    val visiblePage: StateFlow<Int> = visiblePageEmitter.asStateFlow()

    /**
     * Fires every time the feed is re-anchored (date/sol picker, randomize, go-to-latest, camera
     * filter change). The grid collects this to scroll back to item 0 so the user actually sees
     * the newly anchored sol — otherwise the previous scroll offset keeps the old day on screen.
     */
    private val _scrollToTopEvents = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val scrollToTopEvents: SharedFlow<Unit> = _scrollToTopEvents.asSharedFlow()

    /**
     * Fires once for each feed refresh that Room's saved photos served because the network failed;
     * the screen shows the offline snackbar for it. A Channel, so a refresh served while the
     * fullscreen viewer is open still gets its snackbar when the grid is back.
     */
    private val _offlineNotices = Channel<Unit>(Channel.CONFLATED)
    val offlineNotices: Flow<Unit> = _offlineNotices.receiveAsFlow()

    private var dateUtil: RoverDateUtil? = null

    /** Reports how long this screen entry's feed took to show its first photos — see [onFeedSettled]. */
    private val feedLoadTimer = FeedLoadTimer()

    private val factPoolFlow = MutableStateFlow<List<EducationalFact>>(emptyList())

    private val roverStateFlow: StateFlow<Rover?> = combine(
        roverIdEmitter.filterNotNull(),
        roversRepository.getRovers(),
    ) { roverId, rovers ->
        rovers.firstOrNull { it.id == roverId }
    }
        .filterNotNull()
        .onEach { dateUtil = RoverDateUtil(it) }
        .catch { e -> Logger.e("PhotosViewModel", e) { "Error loading rover" } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    private val roverFlow: Flow<Rover> = roverStateFlow.filterNotNull()

    /**
     * Paged grid stream. In sol mode, date-section headers and educational facts are interleaved.
     * In page mode (Spirit/Opportunity), only [GridItem.PhotoItem]s are emitted — no sol data.
     */
    val gridItemsFlow: Flow<PagingData<GridItem>> = combine(
        roverFeedPager.pagedFlow,
        roverFeedPager.currentRoverId,
        roverIdEmitter.filterNotNull(),
        appSettings.showFactsFlow,
        factPoolFlow,
    ) { pagingData, pagerRoverId, roverId, factsEnabled, factPool ->
        if (pagerRoverId != roverId) {
            // The app-singleton pager still holds the previous rover's feed (its cachedIn replay)
            // because this rover's feed hasn't been applied yet (sol rovers anchor asynchronously
            // in init). Show a loading placeholder instead of the previous rover's photos.
            LOADING_PLACEHOLDER
        } else if (roverId.usesPageFeed()) {
            pagingData.pagingMap { photo -> GridItem.PhotoItem(photo) as GridItem }
        } else {
            pagingData
                .pagingMap { photo -> GridItem.PhotoItem(photo) }
                .insertSeparators<GridItem.PhotoItem, GridItem> { before, after ->
                    if (after != null && before?.image?.sol != after.image.sol) {
                        GridItem.DateHeader(sol = after.image.sol, earthDate = after.image.earthDate)
                    } else {
                        null
                    }
                }
                .insertSeparators<GridItem, GridItem> { before, _ ->
                    if (factsEnabled && before is GridItem.DateHeader) {
                        factForSol(before.sol, factPool)?.let { fact ->
                            GridItem.FactItem(fact = fact, position = before.sol.toInt())
                        }
                    } else {
                        null
                    }
                }
        }
    }.cachedIn(viewModelScope)

    /** Current sol — reflects the top-visible day. Consumed by the date-jump picker. */
    val solFlow: Flow<Long> = visibleSolEmitter.filterNotNull()

    /**
     * Single-observable UI state for the screen chrome.
     * For page-mode rovers (Spirit/Opportunity), [PhotosUiState.showSolControls] is false and
     * sol/date/camera fields are not meaningful — the screen hides those controls.
     */
    val uiState: StateFlow<PhotosUiState> = combine(
        roverStateFlow.filterNotNull(),
        visibleSolEmitter.map { it ?: 0L },
        cameraFilterEmitter,
        appSettings.showCameraNameFlow,
        roverFeedPager.totalPagePhotosFlow,
    ) { rover, sol, cameraFilters, showCameraName, totalPagePhotos ->
        if (rover.id.usesPageFeed()) {
            PhotosUiState(
                roverName = rover.name,
                showSolControls = false,
                totalPagePhotos = totalPagePhotos,
            )
        } else {
            PhotosUiState(
                roverName = rover.name,
                sol = sol,
                earthDate = earthDateStr(sol),
                maxSol = rover.maxSol.coerceAtLeast(1L),
                cameraFilters = cameraFilters,
                datePickerSelectedMillis = earthTime(sol),
                datePickerMinMillis = minDate(),
                datePickerMaxMillis = maxDate(),
                showCameraName = showCameraName,
                showSolControls = true,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PhotosUiState(),
    )

    init {
        // drop(1): the value the shared pager holds now belongs to a refresh that an earlier
        // screen entry already announced. Only refreshes served from here on get a snackbar.
        viewModelScope.launch {
            roverFeedPager.refreshNetworkError.drop(1).filterNotNull().collect {
                _offlineNotices.trySend(Unit)
            }
        }

        viewModelScope.launch {
            runCatching {
                factsRepository.loadFacts()
                factPoolFlow.value = buildList {
                    repeat(FACT_POOL_SIZE) {
                        val fact = factsRepository.getNextFact() ?: return@repeat
                        factsRepository.markFactAsShown(fact)
                        add(fact)
                    }
                }
            }.onFailure { e -> Logger.e("PhotosViewModel", e) { "Failed to preload fact pool" } }
        }

        viewModelScope.launch {
            val rover = roverFlow.first()
            if (dateUtil == null) dateUtil = RoverDateUtil(rover)
            if (!rover.id.usesPageFeed()) {
                if (rover.id == CURIOSITY_ID) {
                    val initialLatestSol = (rover.maxSol - 1).coerceAtLeast(0L)
                    applyAnchor(rover, initialLatestSol)
                    followCuriosityLatestRefresh(initialLatestSol)
                } else {
                    randomize()
                }
            }
            // Page-feed rovers (Spirit/Opportunity) are handled synchronously in setRoverId so
            // the fresh random-page anchor is set before any compose frame renders, making the
            // stale cachedIn(appScope) replay invisible.
        }
    }

    /**
     * Rover id this instance has already anchored the page feed for. The screen's
     * `LaunchedEffect(roverId)` re-fires [setRoverId] every time it re-enters composition
     * (back from the fullscreen viewer or a picker), and re-anchoring there would jump the
     * feed to a new random page under the user. Only a fresh ViewModel — a genuine screen
     * open — applies the random anchor.
     */
    private var pageFeedAppliedFor: Long? = null

    fun setRoverId(roverId: Long) {
        roverIdEmitter.tryEmit(roverId)
        if (roverId.usesPageFeed() && pageFeedAppliedFor != roverId) {
            pageFeedAppliedFor = roverId
            // Apply immediately — before the compose frame renders — so the cached (stale)
            // PagingData from the previous session is replaced before the UI sees it.
            applyPageFeed(roverId)
        }
    }

    private var navCameraSeen = false
    private var lastNavCamera: String? = null

    /**
     * Applies the camera carried by the Photos nav key. The screen's `LaunchedEffect(cameraFilter)`
     * re-fires on every re-entry into composition (back from the fullscreen viewer), and the
     * Filters sheet writes its choice into this ViewModel only — never into the nav key — so
     * re-applying an unchanged nav camera would wipe the user's filter. Only a camera that differs
     * from the one last seen (the first call included) is applied.
     */
    fun applyNavCameraFilter(camera: String?) {
        if (navCameraSeen && lastNavCamera == camera) return
        navCameraSeen = true
        lastNavCamera = camera
        setCameraFilters(if (camera != null) setOf(camera) else emptySet())
    }

    fun setCameraFilters(cameras: Set<String>) {
        if (roverIdEmitter.value?.usesPageFeed() == true) return
        if (cameraFilterEmitter.value == cameras) return
        cameraFilterEmitter.value = cameras
        val params = roverFeedPager.currentParams
        val solMode = params?.solMode
        if (params != null && solMode != null) {
            val anchor = (visibleSolEmitter.value ?: solMode.anchorSol).coerceIn(solMode.minSol, solMode.maxSol)
            roverFeedPager.setFeed(
                roverId = params.roverId,
                mode = FeedMode.Sol(
                    anchorSol = anchor,
                    minSol = solMode.minSol,
                    maxSol = solMode.maxSol,
                    cameras = cameras,
                ),
            )
            _scrollToTopEvents.tryEmit(Unit)
        } else {
            viewModelScope.launch {
                val rover = roverFlow.first()
                val anchor = visibleSolEmitter.value ?: return@launch
                applyAnchor(rover, anchor)
            }
        }
    }

    /** No-op in page mode (Spirit/Opportunity have no sol data). */
    fun onVisibleSolChanged(sol: Long) {
        if (roverIdEmitter.value?.usesPageFeed() == true) return
        visibleSolEmitter.value = sol
    }

    /** No-op in sol mode (sol-feed `order` is a per-sol index, not a page position). */
    fun onVisiblePageChanged(page: Int) {
        if (roverIdEmitter.value?.usesPageFeed() != true) return
        visiblePageEmitter.value = page
    }

    fun consumeLastViewedPhotoId(): String? = roverFeedPager.consumeLastViewedPhotoId()

    /**
     * Called by [com.sirelon.marsroverphotos.presentation.screens.TrackFeedLoaded] once the grid's
     * paging state settles with photos on screen. Fires [Tracker.trackFeedLoaded] the first time
     * this happens for this screen entry only — later refreshes (date jump, filters,
     * pull-to-refresh, append) are already past their first photos and [FeedLoadTimer] ignores them.
     */
    fun onFeedSettled(itemCount: Int) {
        val rover = roverStateFlow.value ?: return
        val networkError = roverFeedPager.refreshNetworkError.value
        if (networkError == null) {
            feedLoadTimer.onSettled(itemCount, rover.name, tracker)
            return
        }
        // Saved photos covered for a failed network refresh: that is a feed_error, and its load
        // time would only measure Room. The tracker drops repeats of the same failure.
        feedLoadTimer.cancel()
        tracker.trackFeedError(
            ScreenNames.PHOTOS,
            networkError,
            mapOf(
                "rover_id" to rover.id.toString(),
                "feed_mode" to feedModeParam(rover.id),
                "has_camera_filter" to cameraFilterEmitter.value.isNotEmpty().toString(),
                "served_cache" to "true",
            ),
        )
    }

    val favoriteOverrides get() = roverFeedPager.favoriteOverrides

    fun toggleFavorite(image: MarsImage) {
        val desired = !(roverFeedPager.favoriteOverrides[image.id] ?: image.favorite)
        roverFeedPager.favoriteOverrides[image.id] = desired
        viewModelScope.launch {
            try {
                imagesRepository.setFavorite(image, desired)
                tracker.trackFavorite(image, from = ScreenNames.PHOTOS, fav = desired)
            } catch (e: Exception) {
                Logger.e("PhotosViewModel", e) { "Error setting favorite for image ${image.id}" }
            }
        }
    }

    fun randomize() {
        val roverId = roverIdEmitter.value ?: return
        if (roverId.usesPageFeed()) {
            applyPageFeed(roverId)
            return
        }
        viewModelScope.launch {
            val rover = roverFlow.first()
            val minSol = RoverMissionData.getMinSol(rover.id)
            val maxSol = rover.maxSol.coerceAtLeast(minSol + 1)
            val candidate = Random.nextLong(minSol, maxSol)
            // On a sparse feed most draws land on an empty sol, which the paging source would
            // resolve by probing forward one request per sol. Ask the source for the nearest sol
            // that actually has photos instead; a null answer just means we open where we landed.
            val anchor = photosRepository.nearestSolWithPhotosAtOrAfter(rover.id, candidate)
                ?: candidate
            applyAnchor(rover, anchor)
        }
    }

    /** No-op in page mode. */
    fun goToLatest() {
        if (roverIdEmitter.value?.usesPageFeed() == true) return
        viewModelScope.launch {
            val rover = roverFlow.first()
            val target = (rover.maxSol - 1).coerceAtLeast(0L)
            if (roverFeedPager.currentParams?.solMode?.anchorSol == target) randomize()
            else applyAnchor(rover, target)
        }
    }

    /** No-op in page mode. */
    fun loadBySol(sol: Long) {
        if (roverIdEmitter.value?.usesPageFeed() == true) return
        viewModelScope.launch {
            val rover = roverFlow.first()
            applyAnchor(rover, sol)
        }
    }

    /** Re-anchors the page feed at the given page (1-based). No-op in sol mode. */
    fun loadByPage(page: Int) {
        val roverId = roverIdEmitter.value ?: return
        if (!roverId.usesPageFeed()) return
        applyPageFeed(roverId, anchorPage = page)
    }

    /** Converts an Earth date (epoch millis) to the nearest sol. Returns 0 if dateUtil is not ready. */
    fun solFromDate(timeMillis: Long): Long =
        dateUtil?.solFromDate(timeMillis) ?: run {
            Logger.w("PhotosViewModel") { "DateUtil not initialized, returning sol 0" }
            0L
        }

    fun earthDateStr(sol: Long): String {
        val time = earthTime(sol)
        val isoDate = dateUtil?.parseTime(time) ?: run {
            Logger.w("PhotosViewModel") { "DateUtil not initialized, returning empty date string" }
            return ""
        }
        return formatDisplayDate(isoDate)
    }

    fun earthTime(sol: Long = getSol()) = dateUtil?.dateFromSol(sol) ?: run {
        Logger.w("PhotosViewModel") { "DateUtil not initialized, returning current time" }
        Clock.System.now().toEpochMilliseconds()
    }

    fun maxDate() = dateUtil?.roverLastDate ?: run {
        Logger.w("PhotosViewModel") { "DateUtil not initialized, returning current time for max date" }
        Clock.System.now().toEpochMilliseconds()
    }

    suspend fun maxSol() = roverFlow.first().maxSol

    suspend fun minSol() = RoverMissionData.getMinSol(roverFlow.first().id)

    /**
     * Earliest date the pickers offer. This is the mission's first *photographed* sol, which for
     * every rover is landing day and so resolves to the same value as before. Ingenuity is the
     * exception — it did not fly until sol 43.
     */
    fun minDate(): Long {
        val util = dateUtil ?: run {
            Logger.w("PhotosViewModel") { "DateUtil not initialized, returning current time for min date" }
            return Clock.System.now().toEpochMilliseconds()
        }
        val roverId = roverIdEmitter.value ?: return util.roverLandingDate
        return util.dateFromSol(RoverMissionData.getMinSol(roverId))
    }

    /** [anchorPage] = explicit 1-based page to open at; null lets the source pick a random one. */
    private fun applyPageFeed(roverId: Long, anchorPage: Int? = null) {
        // Eager chip update for explicit jumps; a random anchor stays unknown until the page
        // loads, at which point the grid reports it back via [onVisiblePageChanged].
        anchorPage?.let { visiblePageEmitter.value = it }
        roverFeedPager.setFeed(
            roverId = roverId,
            mode = FeedMode.Page(roverId.pageQuery(), anchorPage = anchorPage),
        )
        _scrollToTopEvents.tryEmit(Unit)
    }

    private fun followCuriosityLatestRefresh(initialLatestSol: Long) {
        viewModelScope.launch {
            roverFlow.collect { rover ->
                if (rover.id != CURIOSITY_ID) return@collect
                val refreshedLatestSol = (rover.maxSol - 1).coerceAtLeast(0L)
                if (refreshedLatestSol <= initialLatestSol) return@collect
                val currentAnchor = roverFeedPager.currentParams?.solMode?.anchorSol
                if (currentAnchor == initialLatestSol) {
                    applyAnchor(rover, refreshedLatestSol)
                }
            }
        }
    }

    private fun applyAnchor(rover: Rover, sol: Long) {
        val minSol = RoverMissionData.getMinSol(rover.id)
        val maxSol = rover.maxSol.coerceAtLeast(minSol + 1)
        val clamped = sol.coerceIn(minSol, maxSol)
        visibleSolEmitter.value = clamped
        roverFeedPager.setFeed(
            roverId = rover.id,
            mode = FeedMode.Sol(
                anchorSol = clamped,
                minSol = minSol,
                maxSol = maxSol,
                cameras = cameraFilterEmitter.value,
            ),
        )
        _scrollToTopEvents.tryEmit(Unit)
    }

    private fun getSol(): Long = visibleSolEmitter.value ?: 0L

    private fun factForSol(sol: Long, pool: List<EducationalFact>): EducationalFact? {
        if (pool.isEmpty() || sol % FACT_EVERY_N_DAYS != 0L) return null
        val raw = ((sol / FACT_EVERY_N_DAYS) % pool.size).toInt()
        val idx = if (raw < 0) raw + pool.size else raw
        return pool[idx]
    }

    private companion object {
        private const val FACT_POOL_SIZE = 15
        private const val FACT_EVERY_N_DAYS = 3L

        /**
         * Emitted by [gridItemsFlow] while the shared pager still points at the previous rover, so
         * the grid shows a spinner (refresh = Loading) rather than the previous rover's photos.
         */
        private val LOADING_PLACEHOLDER: PagingData<GridItem> = PagingData.empty(
            sourceLoadStates = LoadStates(
                refresh = LoadState.Loading,
                prepend = LoadState.NotLoading(endOfPaginationReached = false),
                append = LoadState.NotLoading(endOfPaginationReached = false),
            ),
        )
    }
}

/**
 * UI state for the photos-screen chrome.
 * When [showSolControls] is false (Spirit/Opportunity), sol/date/camera fields are meaningless
 * and those controls are hidden in the UI.
 */
data class PhotosUiState(
    val roverName: String = "",
    val sol: Long = 0L,
    val earthDate: String = "",
    val maxSol: Long = 1L,
    val cameraFilters: Set<String> = emptySet(),
    val datePickerSelectedMillis: Long = 0L,
    val datePickerMinMillis: Long = 0L,
    val datePickerMaxMillis: Long = 0L,
    val showCameraName: Boolean = true,
    /** False for page-mode rovers (Spirit/Opportunity) — hides sol nav, date picker, camera filter. */
    val showSolControls: Boolean = true,
    /** Dataset size (API totalHits) for page-mode rovers. 0 until the first fetch completes. */
    val totalPagePhotos: Int = 0,
) {
    /** Total API pages for page-mode rovers (≥ 1), derived from [totalPagePhotos]. */
    val totalPages: Int
        get() {
            val pageSize = ImagesSearchPagingSource.PAGE_SIZE
            return if (totalPagePhotos > 0) (totalPagePhotos + pageSize - 1) / pageSize else 1
        }
}

/**
 * Measures the time from a [PhotosViewModel] screen entry (construction) to the moment its feed
 * first has photos on screen, and reports it once via [Tracker.trackFeedLoaded].
 *
 * Split out of [PhotosViewModel] so the once-per-entry guard and the duration math are
 * unit-testable without constructing the ViewModel's seven collaborators.
 */
class FeedLoadTimer(private val startMark: TimeMark = TimeSource.Monotonic.markNow()) {
    private var reported = false

    /** Stops this entry from reporting a load time at all. */
    fun cancel() {
        reported = true
    }

    /** No-op once already reported or cancelled, or while [itemCount] is still zero. */
    fun onSettled(itemCount: Int, rover: String, tracker: Tracker) {
        if (reported || itemCount <= 0) return
        reported = true
        tracker.trackFeedLoaded(rover, startMark.elapsedNow().inWholeMilliseconds)
    }
}
