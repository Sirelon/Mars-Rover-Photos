package com.sirelon.marsroverphotos.presentation.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import com.sirelon.marsroverphotos.data.database.entities.MarsImage
import com.sirelon.marsroverphotos.presentation.theme.AppSize
import com.sirelon.marsroverphotos.presentation.theme.AppSpacing
import com.sirelon.marsroverphotos.utils.formatCompact
import com.sirelon.marsroverphotos.utils.nasaImageSmallFallbackUrls

// Scrims over photography darken an image for legibility, not the theme — the standing literal
// exception in docs/DESIGN_SYSTEM.md › Color.
private val TileScrimEnd = Color(0xB0000000)
private val PillScrim = Color(0x7A000000)
private val BadgeScrim = Color(0x8C000000)
private val FavoriteScrim = Color(0x6B000000)

/**
 * A clickable photo thumbnail with a bottom vignette and overlay slots — the tile behind the
 * Popular hero / runner-ups / grid and the Favorites grid.
 *
 * The tile owns what every one of them repeats: the clip, the `photoItem` test tag, the
 * [NetworkImage] with the `~small` → `~thumb` → `~orig` fallback chain, the `photo_<id>` write key
 * and shared-element key the viewer reads (see docs/DESIGN_SYSTEM.md › Motion), and the vignette.
 *
 * @param aspectRatio width / height of the image (16:9 for a hero, 1 for a grid cell).
 * @param shape clip shape; defaults to the medium theme shape.
 * @param contentDescription screen-reader label for the image; null when sibling text in the
 * overlay already names the photo.
 * @param scrimStart fraction of the height where the bottom vignette starts to darken.
 * @param scrimEnd vignette colour at the bottom edge.
 * @param inset distance of [badge] and [favorite] from the tile edge.
 * @param badge top-start slot, e.g. an [AppRankBadge].
 * @param favorite top-end slot, e.g. an [AppPhotoFavoriteButton].
 * @param content free overlay (usually bottom info); the caller aligns it inside the [BoxScope].
 */
@Composable
fun AppPhotoTile(
    photo: MarsImage,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    aspectRatio: Float = 1f,
    shape: Shape = MaterialTheme.shapes.medium,
    contentDescription: String? = null,
    scrimStart: Float = 0.55f,
    scrimEnd: Color = TileScrimEnd,
    inset: Dp = AppSpacing.sm,
    badge: (@Composable () -> Unit)? = null,
    favorite: (@Composable () -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit = {},
) {
    // NASA does not generate every size variant: try the next one when a load fails.
    val imageChain = remember(photo.imageUrl) { nasaImageSmallFallbackUrls(photo.imageUrl) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .testTag("photoItem")
            .clickable(onClick = onClick),
    ) {
        NetworkImage(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspectRatio)
                .sharedPhoto(photo.id),
            imageUrl = imageChain.first(),
            fallbackUrls = imageChain.drop(1),
            roverId = photo.roverId,
            contentDescription = contentDescription,
            // Writer: cache the tile under the shared key the viewer reads instantly.
            cacheKey = "photo_${photo.id}",
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        scrimStart to Color.Transparent,
                        1f to scrimEnd,
                    )
                )
        )
        if (badge != null) {
            Box(modifier = Modifier.align(Alignment.TopStart).padding(inset)) { badge() }
        }
        if (favorite != null) {
            Box(modifier = Modifier.align(Alignment.TopEnd).padding(inset)) { favorite() }
        }
        content()
    }
}

/**
 * Circular favorite toggle for a [AppPhotoTile]: a dark scrim disc with a white outline heart,
 * which turns into a filled `colorScheme.error` heart on an `errorContainer` disc once liked.
 * The one heart for every photo tile — liked is always `error`, never `primary`.
 *
 * @param compact the smaller disc for grid cells.
 */
@Composable
fun AppPhotoFavoriteButton(
    isFav: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .size(if (compact) AppSize.favoriteButtonCompact else AppSize.favoriteButton)
            .clip(CircleShape)
            .background(if (isFav) colors.errorContainer.copy(alpha = 0.85f) else FavoriteScrim)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        MaterialSymbolIcon(
            symbol = MaterialSymbol.Favorite,
            contentDescription = if (isFav) "Unlike" else "Like",
            size = if (compact) AppSize.iconInline else AppSize.icon,
            tint = if (isFav) colors.error else Color.White,
            filled = isFav,
        )
    }
}

/**
 * Rank label ("#2") for the top-start corner of an [AppPhotoTile]: a dark scrim pill, or — for the
 * number-one photo ([highlighted]) — a `primary` pill with a flame.
 */
@Composable
fun AppRankBadge(
    label: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val contentColor = if (highlighted) colors.onPrimary else Color.White
    Row(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(if (highlighted) colors.primary else BadgeScrim)
            .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
        if (highlighted) {
            MaterialSymbolIcon(
                symbol = MaterialSymbol.LocalFireDepartment,
                contentDescription = null,
                size = AppSize.iconSmall,
                tint = contentColor,
            )
        }
        Text(
            text = label,
            style = if (highlighted) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelSmall,
            color = contentColor,
        )
    }
}

/**
 * Eye icon + compact view count ("1.2K") for the bottom of an [AppPhotoTile].
 *
 * @param pill draw the dark scrim pill behind it (default); off for a bare icon + number.
 * @param large the hero size: bigger glyph and `labelMedium` text.
 */
@Composable
fun AppViewCount(
    count: Long,
    modifier: Modifier = Modifier,
    pill: Boolean = true,
    large: Boolean = false,
) {
    Row(
        modifier = modifier
            .then(
                if (pill) {
                    Modifier
                        .clip(CircleShape)
                        .background(PillScrim)
                        .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs)
                } else {
                    Modifier
                }
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
        MaterialSymbolIcon(
            symbol = MaterialSymbol.Visibility,
            contentDescription = null,
            size = if (large) AppSize.iconSmall else AppSize.iconMicro,
            tint = Color.White.copy(alpha = 0.8f),
        )
        Text(
            text = formatCompact(count),
            style = if (large) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelSmall,
            color = Color.White,
        )
    }
}
