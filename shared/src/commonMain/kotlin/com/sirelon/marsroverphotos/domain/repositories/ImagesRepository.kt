package com.sirelon.marsroverphotos.domain.repositories

import androidx.paging.PagingData
import com.sirelon.marsroverphotos.data.database.entities.MarsImage
import com.sirelon.marsroverphotos.domain.models.PhotoInteraction
import kotlinx.coroutines.flow.Flow

enum class FavoriteSortOrder(val label: String) {
    Recent("Recent"),
    MostViewed("Most Viewed"),
    ByCamera("By Camera"),
}

data class RoverCount(val roverId: Long, val count: Int)
data class FavoriteCounts(val saved: Int, val roverCount: Int, val cameraCount: Int)

/**
 * Repository for managing local Mars images cache and favorites.
 * Created on 22.08.2020 17:48 for Mars-Rover-Photos.
 */
interface ImagesRepository {
    /**
     * Save images to local database.
     * @param photos List of images to save
     */
    suspend fun saveImages(photos: List<MarsImage>)

    /**
     * Load specific images by their IDs.
     * @param ids List of image IDs
     * @return Flow of list of images
     */
    fun loadImages(ids: List<String>): Flow<List<MarsImage>>

    /**
     * Load favorite images.
     * @return Flow of favorite images
     */
    fun loadFavoriteImages(): Flow<List<MarsImage>>

    /**
     * Load popular images.
     * @return Flow of popular images
     */
    fun loadPopularImages(): Flow<List<MarsImage>>

    /**
     * Load favorite images with paging support, sorted and optionally filtered by rover.
     */
    fun loadFavoritePaged(sort: FavoriteSortOrder, roverId: Long? = null): Flow<PagingData<MarsImage>>

    fun loadFavoriteRoverCounts(): Flow<List<RoverCount>>
    fun loadFavoriteCounts(): Flow<FavoriteCounts>
    suspend fun loadFavoriteIndex(targetId: String, sort: FavoriteSortOrder, roverId: Long?): Int

    /**
     * Toggle favorite status for an image.
     * @param item Image to update
     */
    suspend fun updateFavForImage(item: MarsImage)

    /**
     * Set favorite status to an explicit value (idempotent in direction, unlike
     * [updateFavForImage] which toggles from [item]'s — possibly stale — state).
     * Ensures the row exists first so it works for feed photos not yet cached.
     * @param item Image to update
     * @param favorite Desired favorite state
     */
    suspend fun setFavorite(item: MarsImage, favorite: Boolean)

    /** Load one page of popular photos from Firebase, after the given item (null = first page). */
    suspend fun loadPopularPage(count: Int = 20, after: MarsImage? = null): List<MarsImage>

    /**
     * Bump the shared engagement counter for [interaction] on [item]. Best effort and
     * fire-and-forget: it never blocks or fails the caller, and the ranking catches up later.
     */
    fun recordInteraction(item: MarsImage, interaction: PhotoInteraction)
}
