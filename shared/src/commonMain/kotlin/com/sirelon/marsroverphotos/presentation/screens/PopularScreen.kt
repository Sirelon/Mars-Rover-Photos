package com.sirelon.marsroverphotos.presentation.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sirelon.marsroverphotos.data.database.entities.MarsImage
import com.sirelon.marsroverphotos.presentation.navigation.ScreenNames
import com.sirelon.marsroverphotos.presentation.screens.support.REMOVE_ADS_CARD_KEY
import com.sirelon.marsroverphotos.presentation.screens.support.RemoveAdsCard
import com.sirelon.marsroverphotos.presentation.theme.AppSize
import com.sirelon.marsroverphotos.presentation.theme.AppSpacing
import com.sirelon.marsroverphotos.presentation.ui.AppButton
import com.sirelon.marsroverphotos.presentation.ui.AppEmptyState
import com.sirelon.marsroverphotos.presentation.ui.AppPhotoFavoriteButton
import com.sirelon.marsroverphotos.presentation.ui.AppPhotoTile
import com.sirelon.marsroverphotos.presentation.ui.AppRankBadge
import com.sirelon.marsroverphotos.presentation.ui.AppTopBar
import com.sirelon.marsroverphotos.presentation.ui.AppViewCount
import com.sirelon.marsroverphotos.presentation.ui.CenteredProgress
import com.sirelon.marsroverphotos.presentation.viewmodels.PopularPhotosViewModel
import com.sirelon.marsroverphotos.presentation.viewmodels.RemoveAdsCardViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PopularScreen(
    onNavigateToImages: (selected: MarsImage) -> Unit,
    onOpenSupport: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PopularPhotosViewModel = koinViewModel(),
    removeAdsViewModel: RemoveAdsCardViewModel = koinViewModel(),
) {
    val showRemoveAdsCard by removeAdsViewModel.isVisible.collectAsStateWithLifecycle()
    val items by viewModel.popularImages.collectAsStateWithLifecycle()
    val isLoadingMore by viewModel.isLoadingMore.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    LaunchedEffect(Unit) {
        val targetId = viewModel.consumeLastViewedPhotoId() ?: return@LaunchedEffect
        val itemList = withTimeoutOrNull(SCROLL_RESTORE_TIMEOUT_MS) {
            snapshotFlow { items }.first { it != null }
        } ?: return@LaunchedEffect
        val index = itemList.indexOfFirst { it.id == targetId }
        if (index < 0) return@LaunchedEffect
        val visibleKeys = withTimeoutOrNull(SCROLL_RESTORE_TIMEOUT_MS) {
            snapshotFlow { gridState.layoutInfo.visibleItemsInfo.map { it.key } }
                .first { it.isNotEmpty() }
        }.orEmpty()
        if (targetId !in visibleKeys) {
            // Slots 0–2 map 1:1; the "Remove ads" card, when shown, and the divider come between
            // them and items 3+.
            val slotsBeforeRest = if (showRemoveAdsCard) 2 else 1
            val gridIndex = if (index < 3) index else index + slotsBeforeRest
            gridState.scrollToItem(gridIndex)
        }
    }

    LaunchedEffect(gridState) {
        snapshotFlow {
            val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val totalItems = gridState.layoutInfo.totalItemsCount
            totalItems > 0 && lastVisible >= totalItems - 3
        }.collect { isNearBottom ->
            if (isNearBottom) viewModel.loadMore()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        AppTopBar(
            title = { Text("Popular", style = MaterialTheme.typography.headlineMedium) },
            subtitle = {
                Text(
                    "The most-viewed Mars photos",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            windowInsets = WindowInsets(0, 0, 0, 0),
            scrollBehavior = scrollBehavior,
        )

        val photoList = items
        when {
            photoList == null -> CenteredProgress()
            photoList.isEmpty() -> {
                AppEmptyState(
                    title = "No popular photos available.\nCheck back later!",
                    showImage = false,
                    action = {
                        AppButton(onClick = { viewModel.refresh() }) { Text("Retry") }
                    },
                )
            }
            else -> {
                val photoCount = photoList.size
                LazyVerticalGrid(
                    state = gridState,
                    modifier = Modifier
                        .weight(1f)
                        .nestedScroll(scrollBehavior.nestedScrollConnection),
                    columns = GridCells.Adaptive(minSize = 180.dp),
                    contentPadding = PaddingValues(
                        horizontal = AppSpacing.md,
                        vertical = AppSpacing.sm,
                    ),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                    // #1 Hero (full span)
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        HeroCard(
                            photo = photoList[0],
                            onFavoriteClick = { viewModel.updateFavorite(photoList[0]) },
                            onClick = { onNavigateToImages(photoList[0]) },
                        )
                    }

                    // #2 and #3 runner-ups (each span=1)
                    if (photoCount > 1) {
                        item {
                            RunnerUpCard(
                                photo = photoList[1],
                                rank = 2,
                                onFavoriteClick = { viewModel.updateFavorite(photoList[1]) },
                                onClick = { onNavigateToImages(photoList[1]) },
                            )
                        }
                    }
                    if (photoCount > 2) {
                        item {
                            RunnerUpCard(
                                photo = photoList[2],
                                rank = 3,
                                onFavoriteClick = { viewModel.updateFavorite(photoList[2]) },
                                onClick = { onNavigateToImages(photoList[2]) },
                            )
                        }
                    }

                    // Section divider + grid items #4+
                    if (photoCount > 3) {
                        if (showRemoveAdsCard) {
                            item(key = REMOVE_ADS_CARD_KEY, span = { GridItemSpan(maxLineSpan) }) {
                                RemoveAdsCard(
                                    onShown = { removeAdsViewModel.onShown(ScreenNames.POPULAR) },
                                    onClick = {
                                        removeAdsViewModel.onOpened(ScreenNames.POPULAR)
                                        onOpenSupport()
                                    },
                                    onDismiss = { removeAdsViewModel.onDismissed(ScreenNames.POPULAR) },
                                    modifier = Modifier.animateItem(),
                                )
                            }
                        }
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            PopularSectionDivider()
                        }
                        itemsIndexed(
                            items = photoList.drop(3),
                            key = { _, photo -> photo.id },
                        ) { index, photo ->
                            PopularGridCard(
                                photo = photo,
                                rank = index + 4,
                                onFavoriteClick = { viewModel.updateFavorite(photo) },
                                onClick = { onNavigateToImages(photo) },
                            )
                        }
                    }

                    // Infinite-scroll footer
                    if (isLoadingMore) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(AppSpacing.md),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(AppSize.iconDefault))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroCard(
    photo: MarsImage,
    onFavoriteClick: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AppPhotoTile(
        photo = photo,
        onClick = onClick,
        modifier = modifier,
        aspectRatio = 16f / 9f,
        shape = MaterialTheme.shapes.large,
        scrimStart = 0.45f,
        scrimEnd = Color(0xD9000000),
        inset = AppSpacing.md,
        badge = { AppRankBadge(label = "#1", highlighted = true) },
        favorite = { AppPhotoFavoriteButton(isFav = photo.favorite, onClick = onFavoriteClick) },
    ) {
        // Bottom info strip
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(AppSpacing.md),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Column {
                photo.camera?.name?.let { camName ->
                    Text(
                        text = camName,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.small)
                            .background(Color.White.copy(alpha = 0.15f))
                            .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                    )
                    Spacer(Modifier.size(AppSpacing.xs))
                }
                Text(
                    text = "Most Viewed",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                AppViewCount(count = photo.stats.see, large = true)
                Spacer(Modifier.size(AppSpacing.xs))
                Text(
                    text = "Sol ${photo.sol}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.5f),
                )
            }
        }
    }
}

@Composable
private fun RunnerUpCard(
    photo: MarsImage,
    rank: Int,
    onFavoriteClick: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AppPhotoTile(
        photo = photo,
        onClick = onClick,
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        scrimStart = 0.5f,
        scrimEnd = Color(0xC5000000),
        badge = { AppRankBadge(label = "#$rank") },
        favorite = {
            AppPhotoFavoriteButton(isFav = photo.favorite, onClick = onFavoriteClick, compact = true)
        },
    ) {
        // Bottom info
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(AppSpacing.sm),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = photo.camera?.name?.take(8) ?: "",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                maxLines = 1,
            )
            AppViewCount(count = photo.stats.see)
        }
    }
}

@Composable
private fun PopularSectionDivider(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        Text(
            text = "MORE POPULAR",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            thickness = AppSize.hairline,
            color = MaterialTheme.colorScheme.outlineVariant,
        )
    }
}

@Composable
private fun PopularGridCard(
    photo: MarsImage,
    rank: Int,
    onFavoriteClick: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AppPhotoTile(
        photo = photo,
        onClick = onClick,
        modifier = modifier,
        badge = { AppRankBadge(label = "#$rank") },
        favorite = {
            AppPhotoFavoriteButton(isFav = photo.favorite, onClick = onFavoriteClick, compact = true)
        },
    ) {
        // Bottom row: camera + view count
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(AppSpacing.sm),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = photo.camera?.name?.take(6) ?: "",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.8f),
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            AppViewCount(count = photo.stats.see)
        }
    }
}
