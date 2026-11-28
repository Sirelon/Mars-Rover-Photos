package com.sirelon.marsroverphotos.platform

import com.sirelon.marsroverphotos.data.database.entities.MarsImage
import com.sirelon.marsroverphotos.domain.models.EducationalFact
import com.sirelon.marsroverphotos.domain.models.FirebasePhoto

/**
 * Platform-agnostic interface for Firebase photo operations.
 * Provides analytics and popular photo management functionality.
 *
 * Implementations:
 * - Android: Uses Firebase SDK (Firestore)
 * - iOS: Uses Firebase SDK via Cocoapods
 * - Desktop/Web: Stub implementation or alternative backend
 *
 * Created on 11/24/17 21:09 for Mars-Rover-Photos.
 */
interface IFirebasePhotos {

    /**
     * Update the share counter for a photo.
     * @param photo The image that was shared
     */
    suspend fun updatePhotoShareCounter(photo: MarsImage)

    /**
     * Update the save counter for a photo.
     * @param photo The image that was saved
     */
    suspend fun updatePhotoSaveCounter(photo: MarsImage)

    /**
     * Update the scale/zoom counter for a photo.
     * @param photo The image that was zoomed
     */
    suspend fun updatePhotoScaleCounter(photo: MarsImage)

    /**
     * Update the seen counter for a photo.
     * @param photo The image that was viewed
     */
    suspend fun updatePhotoSeenCounter(photo: MarsImage)

    /**
     * Update the favorite counter for a photo.
     * @param photo The image that was favorited/unfavorited
     * @param increment True to increment, false to decrement
     */
    suspend fun updatePhotoFavoriteCounter(photo: MarsImage, increment: Boolean)

    /**
     * Cursor for multi-field popular photos pagination. Mirrors the four orderBy fields on the
     * Firestore query; [docId] names the last document of the previous page so the next page
     * starts after that exact document rather than after every document tied on the four counters.
     */
    data class PopularCursor(
        val shareCounter: Long,
        val saveCounter: Long,
        val scaleCounter: Long,
        val seeCounter: Long,
        val docId: String = "",
    )

    /**
     * Load popular photos from Firebase with pagination support.
     * @param count Number of photos to load
     * @param cursor Position of the last photo from the previous page (null for the first page)
     * @return List of popular photos sorted by engagement metrics
     */
    suspend fun loadPopularPhotos(
        count: Int = 10,
        cursor: PopularCursor? = null
    ): List<FirebasePhoto>

    /**
     * Load educational facts about Mars from Firebase.
     * @return List of educational facts
     */
    suspend fun loadEducationalFacts(): List<EducationalFact>

    /**
     * Delete a photo document from the popular photos collection.
     * @param photoId The document ID to delete
     */
    suspend fun deletePhoto(photoId: String)
}
