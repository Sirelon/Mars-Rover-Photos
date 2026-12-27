package com.sirelon.marsroverphotos.presentation.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sirelon.marsroverphotos.presentation.theme.AppSpacing
import com.sirelon.marsroverphotos.presentation.theme.AppTypography
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.PagingData
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import com.sirelon.marsroverphotos.data.database.entities.MarsImage
import com.sirelon.marsroverphotos.data.paging.ImagesSearchPagingSource
import com.sirelon.marsroverphotos.domain.models.EducationalFact
import com.sirelon.marsroverphotos.presentation.models.GridItem
import com.sirelon.marsroverphotos.presentation.navigation.ScreenNames
import com.sirelon.marsroverphotos.presentation.screens.support.REMOVE_ADS_CARD_KEY
import com.sirelon.marsroverphotos.presentation.screens.support.RemoveAdsCard
import com.sirelon.marsroverphotos.presentation.ui.AppCard
import com.sirelon.marsroverphotos.presentation.ui.AppChip
import com.sirelon.marsroverphotos.presentation.ui.AppEmptyState
import com.sirelon.marsroverphotos.presentation.ui.AppFactCard
import com.sirelon.marsroverphotos.presentation.ui.AppFloatingActionButton
import com.sirelon.marsroverphotos.presentation.ui.AppOutlinedButton
import com.sirelon.marsroverphotos.presentation.ui.AppPagingEdgeError
import com.sirelon.marsroverphotos.presentation.ui.AppTopBar
import com.sirelon.marsroverphotos.presentation.ui.CenteredProgress
import com.sirelon.marsroverphotos.presentation.ui.MaterialSymbol
import com.sirelon.marsroverphotos.presentation.ui.MaterialSymbolIcon
import com.sirelon.marsroverphotos.presentation.ui.LikeHeartOverlay
import com.sirelon.marsroverphotos.presentation.ui.MarsImageFavoriteToggle
import com.sirelon.marsroverphotos.presentation.ui.rememberLikeHeartState
import com.sirelon.marsroverphotos.presentation.ui.NetworkImage
import com.sirelon.marsroverphotos.presentation.ui.missionPhoto
import com.sirelon.marsroverphotos.presentation.ui.photoContentDescription
import com.sirelon.marsroverphotos.presentation.viewmodels.PhotosUiState
import com.sirelon.marsroverphotos.presentation.viewmodels.PhotosViewModel
import com.sirelon.marsroverphotos.presentation.viewmodels.RemoveAdsCardViewModel
import com.sirelon.marsroverphotos.shared.resources.Res
import com.sirelon.marsroverphotos.shared.resources.did_you_know
import com.sirelon.marsroverphotos.shared.resources.educational_fact
import com.sirelon.marsroverphotos.shared.resources.no_connection_title
import com.sirelon.marsroverphotos.shared.resources.no_photos_title
import com.sirelon.marsroverphotos.shared.resources.retry
import com.sirelon.marsroverphotos.shared.resources.offline_saved_photos
import com.sirelon.marsroverphotos.presentation.ui.MarsSnackbar
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarHostState
import com.sirelon.marsroverphotos.shared.resources.page_of_fmt
import com.sirelon.marsroverphotos.shared.resources.tap_to_retry
import com.sirelon.marsroverphotos.utils.formatDisplayDate
import com.sirelon.marsroverphotos.utils.nasaImageChainWorkingFirst
import com.sirelon.marsroverphotos.utils.nasaImageSmallFallbackUrls
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.compose.LocalPlatformContext
import coil3.decode.BlackholeDecoder
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import org.jetbrains.compose.resources.stringResource
import com.sirelon.marsroverphotos.presentation.ui.sharedFavorite
import com.sirelon.marsroverphotos.presentation.ui.sharedPhoto
import org.jetbrains.compose.ui.tooling.preview.Preview
import org.koin.compose.viewmodel.koinViewModel
import androidx.navigation3.runtime.result.ResultEffect
import com.sirelon.marsroverphotos.presentation.navigation.AppDestination
import com.sirelon.marsroverphotos.presentation.navigation.CameraFilterResult
import com.sirelon.marsroverphotos.presentation.navigation.DateJumpResult

// ── State-holder composable ───────────────────────────────────────────────────

/**
 * State-holder entry point: collects [PhotosViewModel.uiState] and the paged feed, and
 * delegates layout to the private [PhotosScreen] UI overload.
 *
 * The feed is an infinite, bidirectional sol-paged list (`gridItemsFlow`). The floating date
 * chip mirrors the top-visible day and opens the date-jump picker; the filters sheet opens from
 * the top bar. Both are separate nav entries: they open with a snapshot of the feed and send the
 * user's choice back as a [DateJumpResult] or [CameraFilterResult].
 */
@Composable
fun PhotosScreen(
    roverId: Long,
    onNavigateToImages: (clickedId: String, cameras: Set<String>) -> Unit,
    onBack: () -> Unit,
    onOpenDateJumpPicker: (from: AppDestination.PhotosDateJumpPicker.Position) -> Unit,
    onOpenFilters: (cameras: Set<String>, sol: Long) -> Unit,
    onOpenSupport: () -> Unit,
    modifier: Modifier = Modifier,
    cameraFilter: String? = null,
    onClearCameraFilter: () -> Unit = {},
    viewModel: PhotosViewModel = koinViewModel(),
    removeAdsViewModel: RemoveAdsCardViewModel = koinViewModel(),
) {
    LaunchedEffect(roverId) {
        viewModel.setRoverId(roverId)
    }

    LaunchedEffect(cameraFilter) {
        viewModel.applyNavCameraFilter(cameraFilter)
    }

    // The choices made in this feed's dialogs. A Sol result is ignored by page rovers and a Page
    // result by sol rovers, inside the ViewModel.
    ResultEffect<DateJumpResult>(resultKey = DateJumpResult.key(roverId)) { result ->
        when (result) {
            is DateJumpResult.Sol -> viewModel.loadBySol(result.sol)
            is DateJumpResult.Page -> viewModel.loadByPage(result.page)
        }
    }
    ResultEffect<CameraFilterResult>(resultKey = CameraFilterResult.key(roverId)) { result ->
        viewModel.setCameraFilters(result.cameras)
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pagingItems = viewModel.gridItemsFlow.collectAsLazyPagingItems()
    val gridState = rememberLazyGridState()

    // A camera filter narrowing a sol down to nothing is a normal outcome, not a broken source,
    // so it is reported alongside the feed mode rather than folded into it.
    TrackEmptyFeed(
        pagingItems = pagingItems,
        screen = ScreenNames.PHOTOS,
        params = mapOf(
            "rover_id" to roverId.toString(),
            "feed_mode" to feedModeParam(roverId),
            "has_camera_filter" to state.cameraFilters.isNotEmpty().toString(),
        ),
    )
    // Third outcome of the same feed load: how long it took to show its first photos.
    TrackFeedLoaded(pagingItems = pagingItems, onSettled = viewModel::onFeedSettled)

    // Scroll to top whenever the feed is re-anchored (sol/date pick, randomize, go-to-latest,
    // camera filter change). Without this the grid keeps its previous scroll offset and the
    // newly anchored sol stays off-screen above, so the user still sees the old day's photos.
    LaunchedEffect(viewModel) {
        viewModel.scrollToTopEvents.collect {
            gridState.scrollToItem(0)
        }
    }

    // Keep the floating chip + pickers in sync with the top-visible day (sol mode) or
    // top-visible API page (page mode). The sol/page is computed INSIDE snapshotFlow so the
    // flow also re-emits when the underlying page data changes — after a page jump the grid
    // stays pinned at index 0 while new data replaces old, so an index-only flow would never
    // fire and the chip would keep the pre-jump value.
    val currentPagingItems = rememberUpdatedState(pagingItems)
    val visiblePage by viewModel.visiblePage.collectAsStateWithLifecycle()
    LaunchedEffect(gridState) {
        snapshotFlow {
            val items = currentPagingItems.value
            val index = gridState.firstVisibleItemIndex
            solAtIndex(items, index) to pageAtIndex(items, index)
        }.collect { (sol, page) ->
            sol?.let(viewModel::onVisibleSolChanged)
            page?.let(viewModel::onVisiblePageChanged)
        }
    }

    // Download the photos the user is about to scroll to, so they are already in Coil's disk cache.
    val context = LocalPlatformContext.current
    LaunchedEffect(gridState, roverId) {
        val prefetcher = PhotoPrefetcher(scope = this) { url -> prefetchToDisk(context, url, roverId) }
        snapshotFlow { prefetchWindow(gridState, currentPagingItems.value) }
            .collect { window -> prefetcher.update(window.visible, window.upcoming) }
    }

    // On return from the fullscreen viewer, jump the grid to the photo the user was last viewing
    // there. The detail pager and this grid share the same RoverFeedPager pages, so that photo is
    // already in the loaded snapshot; we locate it by id (its grid index differs from the pager's
    // because of the date headers and fact cards interleaved here). Runs once per (re)entry; the
    // id is cleared on read so later manual scrolls aren't overridden.
    LaunchedEffect(Unit) {
        val targetId = viewModel.consumeLastViewedPhotoId() ?: return@LaunchedEffect
        // Bound the wait: if the photo never lands in the loaded snapshot (e.g. the feed was
        // re-anchored or the camera filter changed while the viewer was open) the index would
        // stay -1 forever, so cap it instead of suspending this effect indefinitely.
        val index = withTimeoutOrNull(SCROLL_RESTORE_TIMEOUT_MS) {
            snapshotFlow {
                pagingItems.itemSnapshotList.indexOfFirst {
                    (it as? GridItem.PhotoItem)?.image?.id == targetId
                }
            }.first { it >= 0 }
        }
        if (index != null) {
            // Scroll only if the photo isn't already laid out on screen — popping back to a still-
            // visible photo then keeps the user's scroll position instead of jumping. Match by item
            // key (== image id) once the grid has settled into its restored position.
            // KNOWN LIMITATION (to revisit): for cells the grid kept composed (not disposed), the
            // shared-element return doesn't re-trigger cleanly; disposed cells animate fine.
            val visibleKeys = withTimeoutOrNull(SCROLL_RESTORE_TIMEOUT_MS) {
                snapshotFlow { gridState.layoutInfo.visibleItemsInfo.map { it.key } }
                    .first { it.isNotEmpty() }
            }.orEmpty()
            if (targetId !in visibleKeys) gridState.scrollToItem(index)
        }
    }

    // Saved photos stood in for a failed network refresh: say so, and offer a retry.
    val snackbarHostState = remember { SnackbarHostState() }
    val offlineMessage = stringResource(Res.string.offline_saved_photos)
    val retryLabel = stringResource(Res.string.retry)
    LaunchedEffect(viewModel) {
        viewModel.offlineNotices.collect {
            val result = snackbarHostState.showSnackbar(message = offlineMessage, actionLabel = retryLabel)
            if (result == SnackbarResult.ActionPerformed) currentPagingItems.value.refresh()
        }
    }

    PhotosScreen(
        state = state,
        pagingItems = pagingItems,
        gridState = gridState,
        snackbarHostState = snackbarHostState,
        currentPage = visiblePage,
        // Re-anchoring (random sol or random page) emits scrollToTopEvents, collected above.
        onRandomize = viewModel::randomize,
        onGoToLatest = viewModel::goToLatest,
        onClearCameraFilters = {
            viewModel.setCameraFilters(emptySet())
            onClearCameraFilter()
        },
        onNavigateToImages = onNavigateToImages,
        onFavoriteClick = viewModel::toggleFavorite,
        favoriteOverrides = viewModel.favoriteOverrides,
        onBack = onBack,
        onOpenDateJumpPicker = {
            onOpenDateJumpPicker(
                if (state.showSolControls) {
                    AppDestination.PhotosDateJumpPicker.Position.Sol(state.sol)
                } else {
                    AppDestination.PhotosDateJumpPicker.Position.Page(visiblePage, state.totalPagePhotos)
                }
            )
        },
        onOpenFilters = { onOpenFilters(state.cameraFilters, state.sol) },
        onRemoveAdsCardShown = { removeAdsViewModel.onShown(ScreenNames.PHOTOS) },
        onRemoveAdsCardClick = {
            removeAdsViewModel.onOpened(ScreenNames.PHOTOS)
            onOpenSupport()
        },
        onRemoveAdsCardDismiss = { removeAdsViewModel.onDismissed(ScreenNames.PHOTOS) },
        modifier = modifier,
    )
}

// ── UI composable ─────────────────────────────────────────────────────────────

/**
 * Pure UI overload: knows nothing about [PhotosViewModel]. Safe to preview and unit-test.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhotosScreen(
    state: PhotosUiState,
    pagingItems: LazyPagingItems<GridItem>,
    gridState: LazyGridState,
    snackbarHostState: SnackbarHostState,
    currentPage: Int,
    onRandomize: () -> Unit,
    onGoToLatest: () -> Unit,
    onClearCameraFilters: () -> Unit,
    onNavigateToImages: (clickedId: String, cameras: Set<String>) -> Unit,
    onFavoriteClick: (image: MarsImage) -> Unit,
    favoriteOverrides: SnapshotStateMap<String, Boolean>,
    onBack: () -> Unit,
    onOpenDateJumpPicker: () -> Unit,
    onOpenFilters: () -> Unit,
    onRemoveAdsCardShown: () -> Unit,
    onRemoveAdsCardClick: () -> Unit,
    onRemoveAdsCardDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val refresh = pagingItems.loadState.refresh

    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets(),
        snackbarHost = { MarsSnackbar(snackbarHostState = snackbarHostState) },
        topBar = {
            AppTopBar(
                scrollBehavior = scrollBehavior,
                title = { Text(text = state.roverName) },
                onBack = onBack,
                actions = {
                    if (state.showSolControls) {
                        IconButton(onClick = onOpenFilters) {
                            MaterialSymbolIcon(
                                symbol = MaterialSymbol.Tune,
                                contentDescription = "Filters"
                            )
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            RefreshButton(
                visible = pagingItems.itemCount > 0,
                onClick = if (state.showSolControls) onGoToLatest else onRandomize
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (state.showSolControls && state.cameraFilters.isNotEmpty()) {
                CameraFilterChip(
                    cameras = state.cameraFilters,
                    onClear = onClearCameraFilters,
                )
            }

            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    refresh is LoadState.Loading && pagingItems.itemCount == 0 -> CenteredProgress()

                    refresh is LoadState.Error && pagingItems.itemCount == 0 -> EmptyPhotos(
                        title = if (refresh.error.isConnectionError()) {
                            stringResource(Res.string.no_connection_title)
                        } else {
                            stringResource(Res.string.no_photos_title)
                        },
                        btnTitle = stringResource(Res.string.tap_to_retry),
                        callback = { pagingItems.retry() }
                    )

                    pagingItems.itemCount == 0 -> EmptyPhotos(
                        title = if (state.cameraFilters.isNotEmpty()) {
                            "No ${state.cameraFilters.joinToString()} photos near Sol ${state.sol}. Try another Sol."
                        } else {
                            stringResource(Res.string.no_photos_title)
                        },
                        btnTitle = stringResource(Res.string.tap_to_retry),
                        callback = onRandomize
                    )

                    else -> {
                        PhotosGrid(
                            pagingItems = pagingItems,
                            gridState = gridState,
                            showCameraName = state.showCameraName,
                            onPhotoClick = { image -> onNavigateToImages(image.id, state.cameraFilters) },
                            onFavoriteClick = onFavoriteClick,
                            favoriteOverrides = favoriteOverrides,
                            onRemoveAdsCardShown = onRemoveAdsCardShown,
                            onRemoveAdsCardClick = onRemoveAdsCardClick,
                            onRemoveAdsCardDismiss = onRemoveAdsCardDismiss,
                        )

                        // Floating "sticky" chip — mirrors the top-visible day (sol mode) or
                        // API page (page mode); both open the jump picker.
                        FloatingJumpChip(
                            text = if (state.showSolControls) {
                                if (state.earthDate.isNotBlank()) "Sol ${state.sol} · ${state.earthDate}"
                                else "Sol ${state.sol}"
                            } else {
                                stringResource(Res.string.page_of_fmt, currentPage, state.totalPages)
                            },
                            onOpenDateJumpPicker = onOpenDateJumpPicker,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = AppSpacing.sm)
                        )

                        // Refresh progress (e.g. after randomize) shown at the top when old items
                        // are still visible. Prepend and append progress shown at edges while scrolling.
                        if (refresh is LoadState.Loading && pagingItems.itemCount > 0) {
                            EdgeProgress(modifier = Modifier.align(Alignment.TopCenter))
                        } else if (pagingItems.loadState.prepend is LoadState.Loading) {
                            EdgeProgress(modifier = Modifier.align(Alignment.TopCenter))
                        }
                        if (pagingItems.loadState.append is LoadState.Loading) {
                            EdgeProgress(modifier = Modifier.align(Alignment.BottomCenter))
                        }
                        // A failed prepend/append stops Paging until retry(); the loaded sols stay
                        // scrollable, so say so at the edge instead of letting the grid just end.
                        if (pagingItems.loadState.prepend is LoadState.Error) {
                            AppPagingEdgeError(
                                onRetry = pagingItems::retry,
                                modifier = Modifier.align(Alignment.TopCenter).padding(top = AppSpacing.sm),
                            )
                        }
                        if (pagingItems.loadState.append is LoadState.Error) {
                            AppPagingEdgeError(
                                onRetry = pagingItems::retry,
                                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = AppSpacing.sm),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RefreshButton(
    visible: Boolean,
    onClick: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        AppFloatingActionButton(onClick = onClick) {
            MaterialSymbolIcon(
                symbol = MaterialSymbol.Autorenew,
                contentDescription = "Jump to latest Sol"
            )
        }
    }
}

@Composable
private fun PhotosGrid(
    pagingItems: LazyPagingItems<GridItem>,
    gridState: LazyGridState,
    showCameraName: Boolean,
    onPhotoClick: (image: MarsImage) -> Unit,
    onFavoriteClick: (image: MarsImage) -> Unit,
    favoriteOverrides: SnapshotStateMap<String, Boolean>,
    onRemoveAdsCardShown: () -> Unit,
    onRemoveAdsCardClick: () -> Unit,
    onRemoveAdsCardDismiss: () -> Unit,
) {
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(2),
        modifier = Modifier
            .fillMaxSize()
            .testTag("photoGrid"),
        contentPadding = PaddingValues(
            start = AppSpacing.md,
            end = AppSpacing.md,
            // Leave room for the floating date chip at the top.
            top = 52.dp,
            // 56dp FAB + 16dp FAB padding + 8dp margin above FAB
            bottom = 80.dp
        ),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
    ) {
        items(
            count = pagingItems.itemCount,
            key = pagingItems.itemKey { it.gridKey },
            contentType = pagingItems.itemContentType { it.contentType },
            span = { index ->
                when (pagingItems.peek(index)) {
                    is GridItem.PhotoItem -> GridItemSpan(1)
                    else -> GridItemSpan(maxLineSpan)
                }
            }
        ) { index ->
            when (val item = pagingItems[index]) {
                is GridItem.PhotoItem -> {
                    val checked = favoriteOverrides[item.image.id] ?: item.image.favorite
                    PhotoCard(
                        image = item.image,
                        checked = checked,
                        showCameraName = showCameraName,
                        onPhotoClick = onPhotoClick,
                        onFavoriteClick = onFavoriteClick,
                    )
                }

                is GridItem.DateHeader -> DateHeaderRow(header = item)

                is GridItem.FactItem -> FactCard(fact = item.fact)

                GridItem.RemoveAds -> RemoveAdsCard(
                    onShown = onRemoveAdsCardShown,
                    onClick = onRemoveAdsCardClick,
                    onDismiss = onRemoveAdsCardDismiss,
                )

                null -> Unit
            }
        }
    }
}

@Composable
private fun DateHeaderRow(
    header: GridItem.DateHeader,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.xs, vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
    ) {
        Text(
            text = formatDisplayDate(header.earthDate),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "Sol ${header.sol}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun FloatingJumpChip(
    text: String,
    onOpenDateJumpPicker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.clickable(onClick = onOpenDateJumpPicker),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        tonalElevation = 3.dp,
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
            )
            MaterialSymbolIcon(
                symbol = MaterialSymbol.ExpandMore,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                size = 18.dp
            )
        }
    }
}

@Composable
private fun EdgeProgress(modifier: Modifier = Modifier) {
    LinearProgressIndicator(
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
private fun PhotoCard(
    image: MarsImage,
    checked: Boolean,
    showCameraName: Boolean,
    onPhotoClick: (image: MarsImage) -> Unit,
    onFavoriteClick: (image: MarsImage) -> Unit,
) {
    val heartState = rememberLikeHeartState()
    // ~small is occasionally missing for Spirit/Opportunity assets (NASA doesn't generate every
    // size variant); fall back through ~thumb to ~orig rather than leaving a broken tile — see
    // NasaImageUrl.kt. No-op (single-element list) for non-NASA-Image-Library images.
    val smallFallbackChain = remember(image.imageUrl) { nasaImageSmallFallbackUrls(image.imageUrl) }

    AppCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("photoCard")
            .clickable { onPhotoClick(image) },
    ) {
        Column(verticalArrangement = Arrangement.SpaceBetween) {
            Box(modifier = Modifier.fillMaxWidth()) {
                NetworkImage(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1F)
                        .sharedPhoto(image.id),
                    imageUrl = smallFallbackChain.first(),
                    fallbackUrls = smallFallbackChain.drop(1),
                    roverId = image.roverId,
                    contentDescription = image.photoContentDescription(),
                    // Writer: cache the thumbnail under the shared key the viewer reads instantly.
                    cacheKey = "photo_${image.id}",
                )
                LikeHeartOverlay(
                    visible = heartState.visible,
                    modifier = Modifier.align(Alignment.Center),
                )
                MarsImageFavoriteToggle(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .sharedFavorite(image.id)
                        .padding(AppSpacing.xs)
                        .background(Color.White.copy(alpha = 0.9f), CircleShape),
                    checked = checked,
                    onCheckedChange = { _ ->
                        if (!checked) heartState.trigger()
                        onFavoriteClick(image)
                    },
                )
            }
            if (showCameraName) {
                Text(
                    text = shortCaption(image.name.orEmpty()),
                    style = AppTypography.photoCaption,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier
                        .padding(AppSpacing.xs)
                        .fillMaxWidth(),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun EmptyPhotos(title: String, btnTitle: String, callback: () -> Unit) {
    AppEmptyState(
        title = title,
        modifier = Modifier
            .clickable(onClick = callback)
            .padding(AppSpacing.xxl),
        action = { Text(text = btnTitle, style = AppTypography.roverTitle) }
    )
}

@Composable
private fun FactCard(
    fact: EducationalFact,
    modifier: Modifier = Modifier
) {
    AppFactCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.md),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                MaterialSymbolIcon(
                    symbol = MaterialSymbol.Info,
                    contentDescription = stringResource(Res.string.educational_fact),
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    text = stringResource(Res.string.did_you_know),
                    style = AppTypography.factHeader,
                )
            }

            Text(
                text = fact.text,
                style = AppTypography.body,
                modifier = Modifier.padding(top = AppSpacing.xs)
            )
        }
    }
}

private fun shortCaption(full: String): String =
    full.substringAfter(": ", missingDelimiterValue = full).trim()

@Composable
private fun CameraFilterChip(cameras: Set<String>, onClear: () -> Unit) {
    val label = if (cameras.size == 1) {
        "Camera: ${cameras.first()} ×"
    } else {
        "Cameras: ${cameras.joinToString()} ×"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppChip(label = label, onClick = onClear)
    }
}

// ── Helpers ───────────────────────────────────────────────────────────────────

// 10 items = 5 rows ahead for a 2-column grid.
private const val PREFETCH_ITEM_COUNT = 10

/** Thumbnail URLs on screen and the ones that come next in the scroll direction, nearest first. */
private data class PrefetchWindow(val visible: List<String>, val upcoming: List<String>)

private fun prefetchWindow(gridState: LazyGridState, items: LazyPagingItems<GridItem>): PrefetchWindow {
    val visible = gridState.layoutInfo.visibleItemsInfo
    if (visible.isEmpty()) return PrefetchWindow(emptyList(), emptyList())
    val first = visible.first().index
    val last = visible.last().index
    val upcoming = if (gridState.lastScrolledBackward) {
        first - 1 downTo first - PREFETCH_ITEM_COUNT
    } else {
        last + 1..last + PREFETCH_ITEM_COUNT
    }
    return PrefetchWindow(
        visible = (first..last).mapNotNull { items.thumbnailUrlAt(it) },
        upcoming = upcoming.mapNotNull { items.thumbnailUrlAt(it) },
    )
}

/** The URL [PhotoCard] requests first for the photo at [index]; null when there is no photo there. */
private fun LazyPagingItems<GridItem>.thumbnailUrlAt(index: Int): String? {
    if (index !in 0 until itemCount) return null
    val photo = peek(index) as? GridItem.PhotoItem ?: return null
    return nasaImageChainWorkingFirst(nasaImageSmallFallbackUrls(photo.image.imageUrl)).first()
}

/**
 * Downloads [url] into Coil's disk cache only. Nothing is decoded: without a size the bitmap would
 * be full resolution and push the grid's own thumbnails out of the memory cache.
 */
@OptIn(ExperimentalCoilApi::class)
private suspend fun prefetchToDisk(context: PlatformContext, url: String, roverId: Long) {
    SingletonImageLoader.get(context).execute(
        ImageRequest.Builder(context)
            .data(url)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .decoderFactory(BlackholeDecoder.Factory())
            .missionPhoto(roverId, isLastUrl = false)
            .build()
    )
}

private val GridItem.gridKey: String
    get() = when (this) {
        is GridItem.PhotoItem -> id
        is GridItem.FactItem -> id
        is GridItem.DateHeader -> id
        GridItem.RemoveAds -> REMOVE_ADS_CARD_KEY
    }

private val GridItem.contentType: String
    get() = when (this) {
        is GridItem.PhotoItem -> "photo"
        is GridItem.FactItem -> "fact"
        is GridItem.DateHeader -> "header"
        GridItem.RemoveAds -> "remove-ads"
    }

/**
 * Sol of the day at (or just above) [index] — used to drive the floating header. For a
 * [GridItem.FactItem] (no sol of its own) it scans backward to the nearest photo/header.
 */
/** Maps the top-visible photo back to its 1-based API page ([MarsImage.order] encodes the
 *  global index). Only meaningful in page mode — sol-mode `order` is a per-sol index. */
private fun pageAtIndex(pagingItems: LazyPagingItems<GridItem>, index: Int): Int? {
    if (pagingItems.itemCount == 0) return null
    val item = pagingItems.peek(index.coerceIn(0, pagingItems.itemCount - 1))
    val photo = item as? GridItem.PhotoItem ?: return null
    return photo.image.order / ImagesSearchPagingSource.PAGE_SIZE + 1
}

private fun solAtIndex(pagingItems: LazyPagingItems<GridItem>, index: Int): Long? {
    if (pagingItems.itemCount == 0) return null
    var i = index.coerceIn(0, pagingItems.itemCount - 1)
    while (i >= 0) {
        when (val item = pagingItems.peek(i)) {
            is GridItem.PhotoItem -> return item.image.sol
            is GridItem.DateHeader -> return item.sol
            else -> i--
        }
    }
    return null
}

@OptIn(ExperimentalMaterial3Api::class)
@Preview
@Composable
private fun PhotosScreenPreview() {
    val sampleImage = MarsImage(
        id = "preview_1",
        order = 0,
        sol = 3200L,
        name = "Curiosity: FHAZ",
        imageUrl = "https://example.com/img.jpg",
        earthDate = "2015-08-05",
        camera = com.sirelon.marsroverphotos.domain.models.RoverCamera(
            id = 1,
            name = "FHAZ",
            fullName = "Front Hazard Avoidance Camera"
        ),
        favorite = false,
        popular = false,
        stats = MarsImage.Stats(see = 42, scale = 0, save = 2, share = 1, favorite = 5),
    )
    val sampleItems: List<GridItem> = listOf(
        GridItem.DateHeader(sol = 3200L, earthDate = "2015-08-05"),
        GridItem.PhotoItem(sampleImage),
        GridItem.PhotoItem(sampleImage.copy(id = "preview_2", name = "Curiosity: MAST")),
    )
    val pagingItems = flowOf(PagingData.from(sampleItems)).collectAsLazyPagingItems()
    MaterialTheme {
        PhotosScreen(
            state = PhotosUiState(
                roverName = "Curiosity",
                sol = 3200L,
                earthDate = "Aug 5, 2015",
                maxSol = 4000L,
            ),
            pagingItems = pagingItems,
            gridState = rememberLazyGridState(),
            snackbarHostState = remember { SnackbarHostState() },
            currentPage = 1,
            onRandomize = {},
            onGoToLatest = {},
            onClearCameraFilters = {},
            onNavigateToImages = { _: String, _: Set<String> -> },
            onFavoriteClick = {},
            favoriteOverrides = mutableStateMapOf(),
            onBack = {},
            onOpenDateJumpPicker = {},
            onOpenFilters = {},
            onRemoveAdsCardShown = {},
            onRemoveAdsCardClick = {},
            onRemoveAdsCardDismiss = {},
        )
    }
}
