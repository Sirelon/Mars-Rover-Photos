package com.sirelon.marsroverphotos.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import com.sirelon.marsroverphotos.data.database.entities.MarsImage
import com.sirelon.marsroverphotos.domain.repositories.FavoriteSortOrder
import com.sirelon.marsroverphotos.presentation.navigation.ScreenNames
import com.sirelon.marsroverphotos.presentation.screens.support.REMOVE_ADS_CARD_KEY
import com.sirelon.marsroverphotos.presentation.screens.support.RemoveAdsCard
import com.sirelon.marsroverphotos.presentation.theme.AppSpacing
import com.sirelon.marsroverphotos.presentation.ui.AppButton
import com.sirelon.marsroverphotos.presentation.ui.AppEmptyState
import com.sirelon.marsroverphotos.presentation.ui.AppPhotoFavoriteButton
import com.sirelon.marsroverphotos.presentation.ui.AppPhotoTile
import com.sirelon.marsroverphotos.presentation.ui.AppTopBar
import com.sirelon.marsroverphotos.presentation.ui.AppViewCount
import com.sirelon.marsroverphotos.presentation.ui.KeepGridAtTop
import com.sirelon.marsroverphotos.presentation.ui.MaterialSymbol
import com.sirelon.marsroverphotos.presentation.ui.MaterialSymbolIcon
import com.sirelon.marsroverphotos.presentation.ui.photoContentDescription
import com.sirelon.marsroverphotos.presentation.viewmodels.FavoriteImagesViewModel
import com.sirelon.marsroverphotos.presentation.viewmodels.RemoveAdsCardViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun FavoriteScreen(
    onNavigateToImages: (selected: MarsImage) -> Unit,
    onNavigateToRovers: () -> Unit,
    onOpenSupport: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FavoriteImagesViewModel = koinViewModel(),
    removeAdsViewModel: RemoveAdsCardViewModel = koinViewModel(),
) {
    val showRemoveAdsCard by removeAdsViewModel.isVisible.collectAsStateWithLifecycle()
    val items = viewModel.favoritePagedFlow.collectAsLazyPagingItems()
    val chips by viewModel.roverChips.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val sortOrder by viewModel.sortOrder.collectAsStateWithLifecycle()
    val roverFilter by viewModel.roverFilter.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()
    // Where the user left the grid. After a write the list comes back empty for a moment, and an
    // empty grid drops its restored position to the top.
    val leftAt = remember(gridState) {
        Snapshot.withoutReadObservation { gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset }
    }

    LaunchedEffect(Unit) {
        val targetId = viewModel.consumeLastViewedPhotoId() ?: return@LaunchedEffect
        // Ask the database for the index: the photo's page may not be loaded yet. The grid holds a
        // placeholder for every row, so the index is valid there too.
        val index = viewModel.findScrollIndex(targetId)
        withTimeoutOrNull(SCROLL_RESTORE_TIMEOUT_MS) {
            snapshotFlow {
                items.itemCount > index.coerceAtLeast(0) && gridState.layoutInfo.totalItemsCount >= items.itemCount
            }.first { it }
        } ?: return@LaunchedEffect
        if (index < 0) {
            // Not in this list: un-liked in the viewer, or hidden by the mission chip.
            gridState.scrollToItem(leftAt.first, leftAt.second)
            return@LaunchedEffect
        }
        // Whatever the grid holds besides photos is the header above them (stats, chips, card).
        val layoutInfo = gridState.layoutInfo
        val gridIndex = index + layoutInfo.totalItemsCount - items.itemCount
        // By index, not by key: a photo on screen can still be a placeholder.
        if (layoutInfo.visibleItemsInfo.none { it.index == gridIndex }) gridState.scrollToItem(gridIndex)
        gridState.keepAboveReturningChrome(gridIndex)
    }

    FavoritePhotosContent(
        modifier = modifier,
        items = items,
        chips = chips,
        stats = stats,
        sortOrder = sortOrder,
        roverFilter = roverFilter,
        gridState = gridState,
        onFavoriteClick = { viewModel.updateFavForImage(it) },
        onItemClick = onNavigateToImages,
        onSortChange = viewModel::onSortChange,
        onRoverFilterChange = viewModel::onRoverFilterChange,
        onNavigateToRovers = {
            viewModel.track("click_empty_favorite")
            onNavigateToRovers()
        },
        showRemoveAdsCard = showRemoveAdsCard,
        onRemoveAdsCardShown = { removeAdsViewModel.onShown(ScreenNames.FAVORITE) },
        onRemoveAdsCardClick = {
            removeAdsViewModel.onOpened(ScreenNames.FAVORITE)
            onOpenSupport()
        },
        onRemoveAdsCardDismiss = { removeAdsViewModel.onDismissed(ScreenNames.FAVORITE) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FavoritePhotosContent(
    modifier: Modifier = Modifier,
    items: LazyPagingItems<MarsImage>,
    chips: List<FavoriteImagesViewModel.RoverChip>,
    stats: FavoriteImagesViewModel.FavoriteStats?,
    sortOrder: FavoriteSortOrder,
    roverFilter: Long?,
    gridState: LazyGridState,
    onItemClick: (MarsImage) -> Unit,
    onFavoriteClick: (MarsImage) -> Unit,
    onSortChange: (FavoriteSortOrder) -> Unit,
    onRoverFilterChange: (Long?) -> Unit,
    onNavigateToRovers: () -> Unit,
    showRemoveAdsCard: Boolean,
    onRemoveAdsCardShown: () -> Unit,
    onRemoveAdsCardClick: () -> Unit,
    onRemoveAdsCardDismiss: () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    var sortMenuExpanded by remember { mutableStateOf(false) }
    // Treat null stats as "still loading" — do not show the empty state yet.
    val isAllEmpty = stats != null && stats.savedCount == 0
    // Stats, chips and the card load separately, in any order.
    KeepGridAtTop(gridState, stats != null, chips.size > 1, showRemoveAdsCard)
    val isFilterEmpty = !isAllEmpty && items.itemCount == 0 && items.loadState.refresh !is LoadState.Loading

    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            AppTopBar(
                title = { Text(text = "Favorites", style = MaterialTheme.typography.headlineMedium) },
                subtitle = {
                    Text(
                        "Photos you saved",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                windowInsets = WindowInsets(0, 0, 0, 0),
                actions = {
                    if (!isAllEmpty) {
                        Box {
                            FilterChip(
                                selected = sortOrder != FavoriteSortOrder.Recent,
                                onClick = { sortMenuExpanded = true },
                                label = {
                                    Text(
                                        sortOrder.label,
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                },
                                leadingIcon = {
                                    MaterialSymbolIcon(
                                        symbol = MaterialSymbol.Tune,
                                        contentDescription = "Sort",
                                        size = 16.dp,
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                ),
                            )
                            DropdownMenu(
                                expanded = sortMenuExpanded,
                                onDismissRequest = { sortMenuExpanded = false },
                            ) {
                                FavoriteSortOrder.entries.forEach { order ->
                                    DropdownMenuItem(
                                        text = { Text(order.label) },
                                        onClick = {
                                            onSortChange(order)
                                            sortMenuExpanded = false
                                        },
                                        trailingIcon = if (order == sortOrder) {
                                            {
                                                MaterialSymbolIcon(
                                                    symbol = MaterialSymbol.CheckCircle,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    size = 16.dp,
                                                )
                                            }
                                        } else null,
                                    )
                                }
                            }
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        if (isAllEmpty) {
            AppEmptyState(
                title = "No favorite photos yet.\nYou can save any photos you like.\nJust mark them as \"favorite\".",
                modifier = Modifier.padding(innerPadding),
                action = {
                    AppButton(onClick = onNavigateToRovers) { Text("Go to missions") }
                },
            )
        } else {
            LazyVerticalGrid(
                state = gridState,
                modifier = Modifier
                    .fillMaxSize()
                    .consumeWindowInsets(innerPadding),
                columns = GridCells.Adaptive(minSize = 160.dp),
                contentPadding = PaddingValues(
                    start = AppSpacing.md,
                    end = AppSpacing.md,
                    top = innerPadding.calculateTopPadding() + AppSpacing.sm,
                    bottom = innerPadding.calculateBottomPadding() + AppSpacing.sm,
                ),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                if (stats != null) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        FavoriteStatsRow(stats)
                    }
                }
                if (chips.size > 1) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        FavoriteRoverChips(
                            chips = chips,
                            activeRoverId = roverFilter,
                            onChipClick = onRoverFilterChange,
                        )
                    }
                }
                if (showRemoveAdsCard && stats != null && !isFilterEmpty) {
                    item(key = REMOVE_ADS_CARD_KEY, span = { GridItemSpan(maxLineSpan) }) {
                        RemoveAdsCard(
                            onShown = onRemoveAdsCardShown,
                            onClick = onRemoveAdsCardClick,
                            onDismiss = onRemoveAdsCardDismiss,
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
                if (isFilterEmpty) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        AppEmptyState(
                            title = "No photos saved for this mission yet.",
                            showImage = false,
                            action = {
                                AppButton(onClick = { onRoverFilterChange(null) }) {
                                    Text("Show all")
                                }
                            },
                        )
                    }
                } else {
                    items(
                        count = items.itemCount,
                        key = { index -> items.peek(index)?.id ?: index },
                    ) { index ->
                        val image = items[index]
                        if (image == null) {
                            FavoritePhotoPlaceholder()
                        } else {
                            FavoritePhotoCard(
                                photo = image,
                                onClick = { onItemClick(image) },
                                onFavoriteClick = { onFavoriteClick(image) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Holds the place of a photo whose page is not loaded yet; same size as [FavoritePhotoCard]. */
@Composable
private fun FavoritePhotoPlaceholder(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    )
}

@Composable
private fun FavoritePhotoCard(
    photo: MarsImage,
    onClick: () -> Unit,
    onFavoriteClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AppPhotoTile(
        photo = photo,
        onClick = onClick,
        modifier = modifier,
        // No sibling text on this card names the rover/camera/sol (only a view count below),
        // so the image itself carries the label — unlike the Popular cards, which already
        // show that info as visible text merged into the same clickable node.
        contentDescription = photo.photoContentDescription(),
        favorite = { AppPhotoFavoriteButton(isFav = photo.favorite, onClick = onFavoriteClick) },
    ) {
        AppViewCount(
            count = photo.stats.see,
            pill = false,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(AppSpacing.sm),
        )
    }
}

@Composable
private fun FavoriteStatsRow(
    stats: FavoriteImagesViewModel.FavoriteStats,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.xs, vertical = AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
        MaterialSymbolIcon(
            symbol = MaterialSymbol.Favorite,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            size = 14.dp,
        )
        Text(
            text = "${stats.savedCount} saved",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "·",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        MaterialSymbolIcon(
            symbol = MaterialSymbol.Rocket,
            contentDescription = null,
            size = 14.dp,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "${stats.roverCount} mission${if (stats.roverCount != 1) "s" else ""}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "·",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        MaterialSymbolIcon(
            symbol = MaterialSymbol.CameraAlt,
            contentDescription = null,
            size = 14.dp,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "${stats.cameraCount} camera${if (stats.cameraCount != 1) "s" else ""}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun FavoriteRoverChips(
    chips: List<FavoriteImagesViewModel.RoverChip>,
    activeRoverId: Long?,
    onChipClick: (Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
        chips.forEach { chip ->
            val selected = chip.roverId == activeRoverId
            FilterChip(
                selected = selected,
                onClick = { onChipClick(chip.roverId) },
                label = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    ) {
                        Text(chip.name, style = MaterialTheme.typography.labelLarge)
                        if (chip.count > 0) {
                            Text(
                                text = chip.count.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                },
            )
        }
    }
}
