package com.sirelon.marsroverphotos.data.repositories

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import com.sirelon.marsroverphotos.data.database.dao.ImagesDao
import com.sirelon.marsroverphotos.data.database.entities.MarsImage
import com.sirelon.marsroverphotos.domain.models.PhotoInteraction
import com.sirelon.marsroverphotos.data.database.entities.PopularUpdate
import com.sirelon.marsroverphotos.domain.repositories.FavoriteCounts
import com.sirelon.marsroverphotos.domain.repositories.FavoriteSortOrder
import com.sirelon.marsroverphotos.domain.repositories.ImagesRepository
import com.sirelon.marsroverphotos.domain.repositories.RoverCount
import com.sirelon.marsroverphotos.platform.IFirebasePhotos
import com.sirelon.marsroverphotos.platform.IFirebasePhotos.PopularCursor
import com.sirelon.marsroverphotos.utils.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlin.time.Clock

/**
 * Implementation of ImagesRepository.
 * Manages local image cache, favorites, and popular photos from Firebase.
 * Created on 22.08.2020 17:48 for Mars-Rover-Photos.
 */
class ImagesRepositoryImpl(
    private val imagesDao: ImagesDao,
    private val firebasePhotos: IFirebasePhotos,
    private val appScope: CoroutineScope
) : ImagesRepository {

    override suspend fun saveImages(photos: List<MarsImage>) {
        imagesDao.insertImages(photos)
    }

    override fun loadImages(ids: List<String>): Flow<List<MarsImage>> {
        return imagesDao.getImagesByIds(ids)
    }

    override fun loadFavoriteImages(): Flow<List<MarsImage>> = imagesDao.loadFavoriteImages()

    override fun loadPopularImages(): Flow<List<MarsImage>> = imagesDao.loadPopularImages()

    // Placeholders keep a photo's position in the grid equal to its index in the database, whichever
    // rows are loaded: FavoriteScreen scrolls to the index from [loadFavoriteIndex]. Every write to
    // the images table reloads initialLoadSize rows around the viewport, so that window has to cover
    // a tablet screen. A jump past jumpThreshold loads the target rows directly.
    private val favoritePagedConfig = PagingConfig(
        pageSize = 30,
        initialLoadSize = 90,
        enablePlaceholders = true,
        jumpThreshold = 90,
    )

    override fun loadFavoritePaged(sort: FavoriteSortOrder, roverId: Long?): Flow<PagingData<MarsImage>> =
        Pager(config = favoritePagedConfig, pagingSourceFactory = {
            when (sort) {
                FavoriteSortOrder.Recent -> imagesDao.loadFavoritePagedRecent(roverId)
                FavoriteSortOrder.MostViewed -> imagesDao.loadFavoritePagedByViews(roverId)
                FavoriteSortOrder.ByCamera -> imagesDao.loadFavoritePagedByCamera(roverId)
            }
        }).flow

    override fun loadFavoriteRoverCounts(): Flow<List<RoverCount>> = imagesDao.loadFavoriteRoverCounts()

    override fun loadFavoriteCounts(): Flow<FavoriteCounts> = imagesDao.loadFavoriteCounts()

    override suspend fun loadFavoriteIndex(targetId: String, sort: FavoriteSortOrder, roverId: Long?): Int =
        when (sort) {
            FavoriteSortOrder.Recent -> imagesDao.favoriteIndexRecent(targetId, roverId)
            FavoriteSortOrder.MostViewed -> imagesDao.favoriteIndexByViews(targetId, roverId)
            FavoriteSortOrder.ByCamera -> imagesDao.favoriteIndexByCamera(targetId, roverId)
        }

    override suspend fun updateFavForImage(item: MarsImage) {
        setFavorite(item, !item.favorite)
    }

    override suspend fun setFavorite(item: MarsImage, favorite: Boolean) {
        val m = if (favorite) 1 else -1
        val counter = (item.stats.favorite + m).coerceAtLeast(0)

        // Ensure the row exists (feed photos may not be cached yet); IGNORE keeps any
        // existing row untouched so the explicit UPDATE below is the single source of truth.
        imagesDao.insertImages(listOf(item))
        imagesDao.updateFavorite(
            id = item.id,
            favorite = favorite,
            counter = counter,
            favoritedAt = if (favorite) Clock.System.now().toEpochMilliseconds() else null,
        )

        // Update the Firebase counter as a genuine fire-and-forget background task on the
        // app scope, so it outlives this call and never blocks the favorite toggle (best-effort).
        appScope.launch {
            try {
                firebasePhotos.updatePhotoFavoriteCounter(item, favorite)
            } catch (e: Exception) {
                Logger.e("ImagesRepositoryImpl", e) { "Failed to update Firebase favorite counter for ${item.id}" }
            }
        }
    }

    override fun recordInteraction(item: MarsImage, interaction: PhotoInteraction) {
        // Same contract as the favorite counter: a background write on the app scope that
        // outlives the caller and never surfaces a failure to the UI.
        appScope.launch {
            try {
                when (interaction) {
                    PhotoInteraction.Seen -> firebasePhotos.updatePhotoSeenCounter(item)
                    PhotoInteraction.Zoomed -> firebasePhotos.updatePhotoScaleCounter(item)
                    PhotoInteraction.Saved -> firebasePhotos.updatePhotoSaveCounter(item)
                    PhotoInteraction.Shared -> firebasePhotos.updatePhotoShareCounter(item)
                }
            } catch (e: Exception) {
                Logger.e("ImagesRepositoryImpl", e) { "Failed to record $interaction for ${item.id}" }
            }
        }
    }

    override suspend fun loadPopularPage(count: Int, after: MarsImage?): List<MarsImage> {
        val cursor = after?.let {
            PopularCursor(
                shareCounter = it.stats.share,
                saveCounter = it.stats.save,
                scaleCounter = it.stats.scale,
                seeCounter = it.stats.see,
                docId = it.id,
            )
        }
        val orderOffset = after?.order ?: 0
        val photos = firebasePhotos.loadPopularPhotos(count, cursor).mapIndexed { i, fp -> fp.toMarsImage(orderOffset + i + 1) }
        if (after == null) imagesDao.clearPopularFlags()
        val rowIds = imagesDao.insertImages(photos)
        rowIds.mapIndexed { index, rowId -> rowId to index }
            .filter { it.first == -1L }
            .forEach { (_, index) ->
                val photo = photos[index]
                imagesDao.updatePopular(PopularUpdate(photo.id, photo.popular, photo.order, photo.stats))
            }
        return photos
    }
}
