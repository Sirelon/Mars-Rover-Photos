package com.sirelon.marsroverphotos.presentation.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.DeferredAnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.MutableTransform
import androidx.compose.animation.core.DeferredTransitionState
import androidx.compose.animation.core.ExperimentalTransitionApi
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.rememberDeferredTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import com.sirelon.marsroverphotos.data.database.entities.MarsImage
import com.sirelon.marsroverphotos.presentation.navigation.AppDestination
import com.sirelon.marsroverphotos.presentation.navigation.ScreenNames
import com.sirelon.marsroverphotos.presentation.theme.AppMotion
import com.sirelon.marsroverphotos.presentation.theme.AppSpacing
import com.sirelon.marsroverphotos.presentation.ui.AppButton
import com.sirelon.marsroverphotos.presentation.ui.AppEmptyState
import com.sirelon.marsroverphotos.presentation.ui.AppPagingEdgeError
import com.sirelon.marsroverphotos.presentation.ui.AppTopBar
import com.sirelon.marsroverphotos.presentation.ui.CenteredProgress
import com.sirelon.marsroverphotos.presentation.ui.LikeHeartOverlay
import com.sirelon.marsroverphotos.presentation.ui.MarsImageFavoriteToggle
import com.sirelon.marsroverphotos.presentation.ui.MarsSnackbar
import com.sirelon.marsroverphotos.presentation.ui.MaterialSymbol
import com.sirelon.marsroverphotos.presentation.ui.MaterialSymbolIcon
import com.sirelon.marsroverphotos.presentation.ui.NetworkImage
import com.sirelon.marsroverphotos.presentation.ui.photoContentDescription
import com.sirelon.marsroverphotos.presentation.ui.navFadeEnter
import com.sirelon.marsroverphotos.presentation.ui.sharedFavorite
import com.sirelon.marsroverphotos.presentation.ui.sharedPhoto
import com.sirelon.marsroverphotos.presentation.ui.rememberLikeHeartState
import com.sirelon.marsroverphotos.presentation.ui.setStatusBarAppearance
import com.sirelon.marsroverphotos.presentation.viewmodels.ImageViewModel
import com.sirelon.marsroverphotos.presentation.viewmodels.UiEvent
import com.sirelon.marsroverphotos.shared.resources.Res
import com.sirelon.marsroverphotos.shared.resources.images_empty_btn
import com.sirelon.marsroverphotos.shared.resources.images_empty_title
import com.sirelon.marsroverphotos.utils.nasaImageLargeFallbackUrls
import com.sirelon.marsroverphotos.utils.nasaImageOrigUrl
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import net.engawapg.lib.zoomable.ScrollGesturePropagation
import net.engawapg.lib.zoomable.rememberZoomState
import net.engawapg.lib.zoomable.zoomable
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import org.koin.compose.viewmodel.koinViewModel

/** Scale past which a photo counts as zoomed in — drives both the full-res swap and the Scale event. */
private const val ZOOM_THRESHOLD = 1.1f

/**
 * How far down the viewer content follows the finger, and how much it shrinks, at full
 * drag-to-dismiss progress. Small on purpose: the content only hints that the gesture landed —
 * the shared-element flight does the real travel once the pop starts.
 */
private const val DISMISS_TRAVEL_FRACTION = 0.12f
private const val DISMISS_SCALE_DROP = 0.08f

/** Spring-back when a dismiss drag is released short of the threshold. */
private const val DISMISS_SETTLE_MS = 220

private const val DEFAULT_TITLE = "Mars Rover Photos"

/** Top-bar title: "Sol 1,234 · Mastcam-Z", or the photo's own name for catalogue photos with no sol/camera. */
private fun MarsImage.viewerTitle(): String =
    if (sol == 0L && camera == null) {
        name.orEmpty().ifBlank { DEFAULT_TITLE }
    } else {
        buildString {
            append("Sol ")
            append(sol)
            val cam = camera?.fullName
                ?.trim()
                ?.takeIf { it.isNotBlank() && it != "Unknown Camera" }
            if (cam != null) {
                append(" · ")
                append(cam)
            }
        }
    }

/**
 * Bounds-safe read of a loaded page. A refresh or a page eviction can shrink the snapshot list
 * while [PagerState] still reports a higher page, and [LazyPagingItems.peek] throws
 * IndexOutOfBoundsException in that window rather than returning null. Reading the snapshot list
 * once keeps the bounds check and the lookup on the same list.
 */
private fun <T : Any> LazyPagingItems<T>.peekOrNull(index: Int): T? =
    itemSnapshotList.getOrNull(index)

/**
 * Bounds-safe version of [LazyPagingItems.get], which throws for the same reason [peekOrNull]
 * guards against. Unlike peeking, this still routes through `get` so Paging registers the access
 * and keeps prefetching neighbouring pages.
 */
private fun <T : Any> LazyPagingItems<T>.getOrNullSafe(index: Int): T? =
    if (index >= 0 && index < itemSnapshotList.size) get(index) else null

/**
 * Fullscreen image viewer — horizontal pager with pinch-to-zoom, save, share, info sheet.
 *
 * Content is delivered as paged [androidx.paging.PagingData]. For [AppDestination.ImagesSource.ROVER_FEED]
 * the pager shares the photos list's [com.sirelon.marsroverphotos.data.paging.RoverFeedPager] stream, so
 * swiping past the first/last loaded photo auto-loads the previous/next day (bidirectional, in sync with
 * the list). Other sources present a finite, single-page list.
 *
 * @param photoIds    Image IDs (used by [AppDestination.ImagesSource.DIRECT_IDS]; empty for ROVER_FEED).
 * @param selectedId  Which ID to land on initially (null → first page).
 * @param source      Where images are loaded from.
 * @param roverId     Rover id used to restore [AppDestination.ImagesSource.ROVER_FEED] after recreation.
 * @param camera      Legacy single-camera filter used to restore [AppDestination.ImagesSource.ROVER_FEED].
 * @param cameras     Active camera filters used to restore [AppDestination.ImagesSource.ROVER_FEED].
 * @param onBack      Navigate back.
 */
@Composable
fun ImagesScreen(
    photoIds: List<String>,
    selectedId: String?,
    source: AppDestination.ImagesSource,
    roverId: Long? = null,
    camera: String? = null,
    cameras: Set<String> = emptySet(),
    onBack: () -> Unit,
    viewModel: ImageViewModel = koinViewModel(),
) {
    // Guard: nothing to show for direct IDs → pop immediately instead of hanging on the loader.
    if (source == AppDestination.ImagesSource.DIRECT_IDS && photoIds.isEmpty()) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    LaunchedEffect(photoIds, selectedId, source, roverId, camera, cameras) {
        viewModel.setImageSource(
            source = source,
            ids = photoIds,
            selectedId = selectedId,
            roverId = roverId,
            camera = camera,
            cameras = cameras,
        )
    }

    // Force light (white) status-bar icons while the fullscreen black pager is visible,
    // and restore the default appearance when this screen leaves composition.
    DisposableEffect(Unit) {
        setStatusBarAppearance(lightIcons = true)
        onDispose { setStatusBarAppearance(lightIcons = false) }
    }

    val pagingItems = viewModel.pagedImages.collectAsLazyPagingItems()
    val hideUi by viewModel.hideUi.collectAsStateWithLifecycle()
    val canSetWallpaper by viewModel.canSetWallpaper.collectAsStateWithLifecycle()
    val wallpaperClick: ((MarsImage) -> Unit)? = if (canSetWallpaper) viewModel::setAsWallpaper else null

    val refresh = pagingItems.loadState.refresh

    // Mirrors the screen_view params for this destination (see ScreenTracking.kt), so a failure
    // can be joined against the views that led into it without a lookup table.
    TrackEmptyFeed(
        pagingItems = pagingItems,
        screen = ScreenNames.PHOTO_DETAIL,
        params = buildMap {
            put("source", source.name.lowercase())
            if (roverId != null) {
                put("rover_id", roverId.toString())
                put("feed_mode", feedModeParam(roverId))
            }
        },
    )

    if (pagingItems.itemCount == 0) {
        // Only treat the feed as genuinely empty once a load has settled: a
        // refresh that finished with no results (endOfPaginationReached) or one
        // that errored. While the first refresh is still pending or in-flight,
        // show progress instead of flashing the back-prompting empty state.
        val settledEmpty = (refresh is LoadState.NotLoading && refresh.endOfPaginationReached) ||
                refresh is LoadState.Error
        if (settledEmpty) {
            ImagesEmptyState(onBack = onBack)
        } else {
            CenteredProgress()
        }
    } else {
        // Open the pager DIRECTLY on the selected photo: latch its index once it's in the loaded
        // window (ROVER_FEED is anchored around it; finite sources contain the whole list) and seed
        // it as the pager's initialPage. The previous approach created the pager at page 0 and
        // scrolled after compose, which briefly showed the first photo and made the shared
        // transition fire on the wrong page first (double-fly from the grid; first-photo flash on
        // Favorite/Popular). Latching also stops a later prepend/eviction from disturbing it.
        var initialPage by remember(selectedId) { mutableStateOf<Int?>(null) }
        LaunchedEffect(pagingItems.itemCount, selectedId) {
            if (initialPage != null) return@LaunchedEffect
            initialPage = if (selectedId == null) {
                0
            } else {
                pagingItems.itemSnapshotList.indexOfFirst { it?.id == selectedId }.takeIf { it >= 0 }
            }
        }
        when (val page = initialPage) {
            null -> CenteredProgress()
            else -> {
                val pagerState = rememberPagerState(
                    initialPage = page,
                    pageCount = { pagingItems.itemCount },
                )
                ImagesPagerContent(
                    uiEvents = viewModel.uiEvent,
                    pagingItems = pagingItems,
                    pagerState = pagerState,
                    hideUi = hideUi,
                    favoriteOverrides = viewModel.favoriteOverrides,
                    // The favorite heart flies as a shared element only from the rover Photos grid
                    // (the only source screen with a matching corner heart); elsewhere it fades.
                    favoriteFlies = source == AppDestination.ImagesSource.ROVER_FEED,
                    onBack = onBack,
                    onShown = viewModel::onShown,
                    onSeen = viewModel::onSeen,
                    onZoomed = viewModel::onZoomed,
                    onTap = viewModel::onTap,
                    onFavoriteClick = viewModel::setFavorite,
                    onSaveClick = viewModel::saveImage,
                    onShareClick = viewModel::shareMarsImage,
                    onWallpaperClick = wallpaperClick,
                )
            }
        }
    }
}

@Composable
private fun ImagesEmptyState(onBack: () -> Unit) {
    AppEmptyState(
        title = stringResource(Res.string.images_empty_title),
        showImage = false,
        action = {
            AppButton(onClick = onBack) {
                Text(text = stringResource(Res.string.images_empty_btn))
            }
        },
    )
}

@Preview
@Composable
private fun ImagesEmptyStatePreview() {
    MaterialTheme {
        ImagesEmptyState(onBack = {})
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalTransitionApi::class)
@Composable
private fun ImagesPagerContent(
    uiEvents: Flow<UiEvent>,
    pagingItems: LazyPagingItems<MarsImage>,
    pagerState: PagerState,
    hideUi: Boolean,
    favoriteOverrides: SnapshotStateMap<String, Boolean>,
    favoriteFlies: Boolean,
    onBack: () -> Unit,
    onShown: (MarsImage, Int) -> Unit,
    onSeen: (MarsImage) -> Unit,
    onZoomed: (MarsImage) -> Unit,
    onTap: () -> Unit,
    onFavoriteClick: (MarsImage, Boolean) -> Unit,
    onSaveClick: (MarsImage) -> Unit,
    onShareClick: (MarsImage) -> Unit,
    onWallpaperClick: ((MarsImage) -> Unit)?,
) {
    var showInfoSheet by remember { mutableStateOf(false) }

    // Per-page zoom scale — used to gate the dismiss gesture when an image is zoomed in
    val pageScales = remember { mutableStateMapOf<Int, Float>() }
    val isCurrentPageZoomed = (pageScales[pagerState.currentPage] ?: 1f) > 1f

    // PhotoSeen rides settledPage, not currentPage: currentPage flips at the snap midpoint, so a
    // drag that crosses it and springs back would log a photo the user never landed on. The title
    // and scroll-restore below stay on currentPage — they self-correct on the way back, and moving
    // them would delay the title until the settle animation finishes.
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            pagingItems.peekOrNull(page)?.let(onSeen)
        }
    }

    // Keyed on the photo, not on the page alone: un-liking a photo opened from Favorites removes it,
    // and the next photo takes over the same page.
    LaunchedEffect(pagerState) {
        snapshotFlow { pagingItems.peekOrNull(pagerState.currentPage) }
            .distinctUntilChangedBy { it?.id }
            .collect { marsPhoto ->
                if (marsPhoto != null) onShown(marsPhoto, pagerState.currentPage)
            }
    }

    val currentImage = pagingItems.peekOrNull(pagerState.currentPage)
    val title = remember(currentImage) { currentImage?.viewerTitle() ?: DEFAULT_TITLE }

    // Drag-to-dismiss drives NavDisplay's predictive-back machinery through a synthetic
    // input, so the previous screen is composed and revealed beneath the gesture — the
    // same behavior as the system back swipe.
    val navEventDispatcher = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
    val backInput = remember { DirectNavigationEventInput() }
    DisposableEffect(navEventDispatcher) {
        navEventDispatcher?.addInput(backInput)
        onDispose { navEventDispatcher?.removeInput(backInput) }
    }

    // The same drag also opens a deferred phase on a locally owned transition. NavDisplay still
    // owns the pop; this transition exists only to carry the manual transform, which the photo's
    // sharedBounds picks up through the transform modifier local. That keeps the shared element
    // attached to the content the finger is moving, so the fly-out starts from where the photo
    // actually is instead of snapping back to its untransformed bounds first.
    val dismissState = remember { DeferredTransitionState(true) }
    val dismissTransition = rememberDeferredTransition(dismissState)
    var dismissProgress by remember { mutableFloatStateOf(0f) }
    val dismissTransform = remember {
        MutableTransform().apply {
            update { fullSize ->
                // dismissProgress is read here, in the layout phase, so scrubbing the gesture
                // never recomposes the pager.
                val progress = dismissProgress
                offset = IntOffset(
                    x = 0,
                    y = (progress * fullSize.height * DISMISS_TRAVEL_FRACTION).roundToInt(),
                )
                scale = 1f - progress * DISMISS_SCALE_DROP
                transformOrigin = TransformOrigin.Center
            }
        }
    }
    val settleScope = rememberCoroutineScope()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(isCurrentPageZoomed) {
                if (isCurrentPageZoomed) return@pointerInput
                // Deliberate thresholds keep a quick flick from slamming the transition.
                val dismissThresholdPx = size.height * 0.18f
                val fullProgressPx = size.height * 0.4f
                var dragOffset = 0f
                var backDispatched = false
                var settleJob: Job? = null

                // Runs the content back to rest when a drag is released short of the threshold,
                // then closes the deferred phase.
                fun settleBack() {
                    settleJob = settleScope.launch {
                        animate(
                            initialValue = dismissProgress,
                            targetValue = 0f,
                            animationSpec = tween(DISMISS_SETTLE_MS, easing = AppMotion.Emphasized),
                        ) { value, _ -> dismissProgress = value }
                        dismissState.animateTo(true)
                    }
                }

                detectVerticalDragGestures(
                    onDragStart = {
                        settleJob?.cancel()
                        dragOffset = 0f
                    },
                    onDragEnd = {
                        if (dragOffset > dismissThresholdPx) {
                            // Leave the deferred phase open: the content holds its dragged
                            // position while NavDisplay pops and the shared element flies from
                            // there. The screen is disposed a moment later either way.
                            if (backDispatched) backInput.backCompleted() else onBack()
                        } else {
                            if (backDispatched) backInput.backCancelled()
                            settleBack()
                        }
                        backDispatched = false
                        dragOffset = 0f
                    },
                    onDragCancel = {
                        if (backDispatched) backInput.backCancelled()
                        settleBack()
                        backDispatched = false
                        dragOffset = 0f
                    },
                    onVerticalDrag = { change, dragAmount ->
                        // Only respond to downward drags (or releasing back up once started)
                        if (dragAmount > 0f || dragOffset > 0f) {
                            change.consume()
                            dragOffset = (dragOffset + dragAmount).coerceAtLeast(0f)
                            val progress = (dragOffset / fullProgressPx).coerceIn(0f, 1f)
                            if (dismissProgress == 0f && progress > 0f) dismissState.defer(false)
                            dismissProgress = progress
                            if (navEventDispatcher != null) {
                                if (!backDispatched && dragOffset > 0f) {
                                    backDispatched = true
                                    backInput.backStarted(NavigationEvent())
                                }
                                if (backDispatched) {
                                    backInput.backProgressed(NavigationEvent(progress = progress))
                                }
                            }
                        }
                    }
                )
            }
    ) {
        // The viewer never leaves through this transition — NavDisplay's pop owns that — so
        // there is nothing to enter or exit. Only the deferred transform is in play.
        dismissTransition.DeferredAnimatedVisibility(
            visible = { it },
            modifier = Modifier.fillMaxSize(),
            enter = EnterTransition.None,
            exit = ExitTransition.None,
            mutableTransform = dismissTransform,
        ) {
            ImagesPager(
                pagerState = pagerState,
                pagingItems = pagingItems,
                hideUi = hideUi,
                favoriteOverrides = favoriteOverrides,
                favoriteFlies = favoriteFlies,
                onTap = onTap,
                onFavoriteClick = onFavoriteClick,
                onZoomed = onZoomed,
                onScaleChange = { page, scale -> pageScales[page] = scale },
            )
        }

        OnEvent(uiEvents = uiEvents)

        // Translucent TopAppBar overlay + action row.
        AnimatedVisibility(
            visible = !hideUi,
            enter = fadeIn() + slideInVertically(initialOffsetY = { -it }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { -it }),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AppTopBar(
                    modifier = Modifier.statusBarsPadding(),
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                    ),
                    title = {
                        Text(
                            text = title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    onBack = onBack,
                    actions = {
                        if (currentImage != null) {
                            SaveIcon(onClick = { onSaveClick(currentImage) })
                            if (onWallpaperClick != null) {
                                WallpaperIcon(onClick = { onWallpaperClick(currentImage) })
                            }
                            ShareIcon(onClick = { onShareClick(currentImage) })
                        }
                    },
                )
                // The earlier days did not load; the photos already loaded stay swipeable.
                if (pagingItems.loadState.prepend is LoadState.Error) {
                    AppPagingEdgeError(
                        onRetry = pagingItems::retry,
                        modifier = Modifier.padding(top = AppSpacing.sm),
                    )
                }
            }
        }

        // The later days did not load.
        if (pagingItems.loadState.append is LoadState.Error) {
            AppPagingEdgeError(
                onRetry = pagingItems::retry,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = AppSpacing.x3l),
            )
        }

        // Bottom-left info icon overlay.
        if (currentImage != null) {
            AnimatedVisibility(
                visible = !hideUi,
                enter = fadeIn() + slideInVertically(initialOffsetY = { it }),
                exit = fadeOut() + slideOutVertically(targetOffsetY = { it }),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding(),
            ) {
                InfoIcon(onClick = { showInfoSheet = true })
            }
        }
    }

    // Photo info bottom sheet
    if (showInfoSheet && currentImage != null) {
        PhotoInfoBottomSheet(
            image = currentImage,
            onDismiss = { showInfoSheet = false }
        )
    }
}

@Composable
private fun BoxScope.OnEvent(uiEvents: Flow<UiEvent>) {
    val snackbarHostState = remember { SnackbarHostState() }
    val haptic = LocalHapticFeedback.current
    val uriHandler = LocalUriHandler.current
    var showCheckmark by remember { mutableStateOf(false) }
    // Captures the saved photo's URI so the "Open" action in the snackbar can open it.
    var savedPhotoUri by remember { mutableStateOf<String?>(null) }

    // Collected as a stream, not read as state: two equal events in a row (the same saved path, the
    // WallpaperSavedToPhotos object) must each fire, and a state read shows the second as no change.
    // collectLatest keeps the old one-snackbar-at-a-time behaviour: a new event replaces the one on screen.
    LaunchedEffect(uiEvents) {
        val scope = this
        uiEvents.collectLatest { event ->
            when (event) {
                is UiEvent.PhotoSaved -> {
                    val openUri = event.openUri
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    showCheckmark = true
                    savedPhotoUri = openUri
                    // On the outer scope so the next event does not cancel the hide.
                    scope.launch {
                        delay(1500)
                        showCheckmark = false
                    }
                    snackbarHostState.showSnackbar(
                        message = "Image saved successfully",
                        actionLabel = if (!openUri.isNullOrBlank()) "Open" else null,
                    )
                }

                is UiEvent.PhotoSaveError -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    snackbarHostState.showSnackbar(message = "Failed to save image: ${event.errorMessage}")
                }

                UiEvent.WallpaperSavedToPhotos -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    snackbarHostState.showSnackbar(
                        message = "Saved to Photos. Open it in Photos, tap Share, then Use as Wallpaper.",
                        duration = SnackbarDuration.Long,
                    )
                }

                is UiEvent.WallpaperError ->
                    snackbarHostState.showSnackbar(message = "Failed to set wallpaper: ${event.errorMessage}")

                is UiEvent.ShareError ->
                    snackbarHostState.showSnackbar(message = "Failed to share image: ${event.errorMessage}")
            }
        }
    }

    SaveSuccessOverlay(visible = showCheckmark)

    MarsSnackbar(
        snackbarHostState = snackbarHostState,
        modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
        actionClick = {
            val uri = savedPhotoUri
            if (!uri.isNullOrBlank()) {
                try {
                    uriHandler.openUri(uri)
                } catch (_: Exception) {
                    // URI may not be openable on all platforms — silently ignore
                }
            }
        }
    )
}

@Composable
private fun BoxScope.SaveSuccessOverlay(visible: Boolean) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(durationMillis = 300)),
        exit = fadeOut(animationSpec = tween(durationMillis = 300)),
        modifier = Modifier.align(Alignment.TopEnd)
    ) {
        MaterialSymbolIcon(
            symbol = MaterialSymbol.CheckCircle,
            contentDescription = "Saved",
            modifier = Modifier.padding(AppSpacing.lg),
            tint = MaterialTheme.colorScheme.primary,
            size = 48.dp,
            filled = true
        )
    }
}

// ─── Icon buttons ────────────────────────────────────────────────────────────

@Composable
private fun SaveIcon(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        MaterialSymbolIcon(symbol = MaterialSymbol.Save, contentDescription = "Save")
    }
}

@Composable
private fun WallpaperIcon(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        MaterialSymbolIcon(symbol = MaterialSymbol.Wallpaper, contentDescription = "Set as wallpaper")
    }
}

@Composable
private fun ShareIcon(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        MaterialSymbolIcon(symbol = MaterialSymbol.Share, contentDescription = "Share")
    }
}

@Composable
private fun InfoIcon(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        MaterialSymbolIcon(symbol = MaterialSymbol.Info, contentDescription = "Photo information")
    }
}

// ─── Pager ───────────────────────────────────────────────────────────────────

@Composable
private fun ImagesPager(
    pagerState: PagerState,
    pagingItems: LazyPagingItems<MarsImage>,
    hideUi: Boolean,
    favoriteOverrides: SnapshotStateMap<String, Boolean>,
    favoriteFlies: Boolean,
    onTap: () -> Unit,
    onFavoriteClick: (MarsImage, Boolean) -> Unit,
    onZoomed: (MarsImage) -> Unit,
    onScaleChange: (page: Int, scale: Float) -> Unit,
) {
    HorizontalPager(
        state = pagerState,
        // Stable keys keep the centered photo in place when a PREPEND inserts earlier days.
        key = { page -> pagingItems.peekOrNull(page)?.id ?: page },
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) { page ->
        val marsImage = pagingItems.getOrNullSafe(page) ?: return@HorizontalPager
        val zoomState = rememberZoomState()

        // Reset zoom when the user swipes to another page
        LaunchedEffect(pagerState.settledPage) {
            if (pagerState.settledPage != page) {
                zoomState.reset()
            }
        }

        // Propagate scale changes so the parent can gate the dismiss gesture
        LaunchedEffect(zoomState) {
            snapshotFlow { zoomState.scale }
                .collect { scale -> onScaleChange(page, scale) }
        }

        val isSharedPage = pagerState.settledPage == page
        // Progressive load: ~large (fast, screen-sized) first; upgrade to full-res ~orig only
        // once the user zooms in. The grid thumbnail (cached under "photo_<id>") is the instant
        // placeholder the ~large crossfades over; ~large is cached under "photo_large_<id>" so the
        // zoom upgrade to ~orig is itself flash-free.
        // Threshold (> 1.1f, not > 1f) so an overscroll/settle bounce doesn't trigger a heavy
        // ~orig decode; the screen-sized ~large already looks crisp until a real zoom.
        val zoomedIn by remember { derivedStateOf { zoomState.scale > ZOOM_THRESHOLD } }
        // ~large is missing for a meaningful share of Spirit/Opportunity assets (NASA doesn't
        // generate every size variant); fall back through ~medium to the always-present ~orig
        // rather than leaving the upscaled grid thumbnail on screen — see NasaImageUrl.kt.
        val largeFallbackChain =
            remember(marsImage.imageUrl) { nasaImageLargeFallbackUrls(marsImage.imageUrl) }
        val origUrl = remember(marsImage.imageUrl) { nasaImageOrigUrl(marsImage.imageUrl) }

        // Reuses the full-res swap's own threshold rather than re-deriving it from the raw
        // scale stream, and names the photo directly — no page-index lookup to go stale when
        // a PREPEND shifts indices. onZoomed still dedupes to one event per photo.
        LaunchedEffect(zoomedIn) {
            if (zoomedIn) onZoomed(marsImage)
        }

        Box(modifier = Modifier.fillMaxSize()) {
            val heartState = rememberLikeHeartState()

            NetworkImage(
                modifier = Modifier
                    .fillMaxSize()
                    .sharedPhoto(marsImage.id, enabled = isSharedPage)
                    .zoomable(
                        zoomState = zoomState,
                        scrollGesturePropagation = ScrollGesturePropagation.NotZoomed,
                        enableOneFingerZoom = false,
                        onTap = { onTap() },
                        onDoubleTap = { _ ->
                            val currentFavorite =
                                favoriteOverrides[marsImage.id] ?: marsImage.favorite
                            if (!currentFavorite) {
                                onFavoriteClick(marsImage, true)
                                heartState.trigger()
                            }
                        },
                    ),
                contentScale = ContentScale.Fit,
                imageUrl = if (zoomedIn) origUrl else largeFallbackChain.first(),
                fallbackUrls = if (zoomedIn) emptyList() else largeFallbackChain.drop(1),
                roverId = marsImage.roverId,
                contentDescription = marsImage.photoContentDescription(),
                showPlaceholder = false,
                cacheKey = if (zoomedIn) null else "photo_large_${marsImage.id}",
                placeholderCacheKey = if (zoomedIn) "photo_large_${marsImage.id}" else "photo_${marsImage.id}",
            )

            LikeHeartOverlay(
                visible = heartState.visible,
                modifier = Modifier.align(Alignment.Center),
            )

            val checked = favoriteOverrides[marsImage.id] ?: marsImage.favorite
            val favoriteModifier =
                if (favoriteFlies) Modifier.sharedFavorite(marsImage.id, enabled = isSharedPage)
                else Modifier.navFadeEnter()
            MarsImageFavoriteToggle(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .then(favoriteModifier)
                    .navigationBarsPadding()
                    .padding(bottom = AppSpacing.lg, end = AppSpacing.lg)
                    .background(Color.White.copy(alpha = 0.9f), CircleShape),
                checked = checked,
                onCheckedChange = {
                    val desired = !checked
                    if (desired) heartState.trigger()
                    favoriteOverrides[marsImage.id] = desired
                    onFavoriteClick(marsImage, desired)
                },
            )
        }
    }
}
