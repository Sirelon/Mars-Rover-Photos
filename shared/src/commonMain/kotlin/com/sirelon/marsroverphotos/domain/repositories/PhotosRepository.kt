package com.sirelon.marsroverphotos.domain.repositories

import com.sirelon.marsroverphotos.domain.models.DayPhotos
import com.sirelon.marsroverphotos.domain.models.PhotosQueryRequest
import com.sirelon.marsroverphotos.domain.models.Rover
import com.sirelon.marsroverphotos.data.database.entities.MarsImage
import kotlinx.datetime.LocalDate

/**
 * Repository for fetching Mars rover photos from the API.
 * Created on 21.02.2021 20:19 for Mars-Rover-Photos.
 */
interface PhotosRepository {
    /**
     * Fetch photos from the API based on query parameters.
     * @param query Query parameters (rover ID, sol, camera)
     * @return List of Mars images
     */
    suspend fun refreshImages(query: PhotosQueryRequest): List<MarsImage>

    /**
     * First sol at or after [fromSol] that holds photos, resolved in one request.
     *
     * Only for picking an opening anchor on a sparse feed, where most sols are empty and the
     * paging source would otherwise probe them one network round-trip at a time. Returns null
     * when the source cannot answer — the caller then keeps its original sol and lets the normal
     * scan find the photos, which is slower but equally correct.
     */
    suspend fun nearestSolWithPhotosAtOrAfter(roverId: Long, fromSol: Long): Long? = null

    /**
     * One recent photo of the rover, for its card on the rovers list: the newest full frame
     * where the source has a "newest", a stand-in where it does not. Null when there is none; the
     * card then keeps its bundled artwork.
     * May throw on a network failure.
     */
    suspend fun latestPhoto(roverId: Long): MarsImage? = null

    /**
     * Up to [count] full frames from one random point of [rover]'s mission, in random order, for
     * the Dig deck. A draw can land on a stretch with no photos, so an empty list is a normal
     * answer: the caller draws again. May throw on a network failure.
     */
    suspend fun randomPhotos(rover: Rover, count: Int): List<MarsImage> = emptyList()

    /**
     * The full-frame photos the rover took on [date] (UTC), resolved by the shot date itself
     * rather than a sol estimate. Null when the source has no shot date to ask by (Spirit,
     * Opportunity). May throw on a network failure.
     */
    suspend fun photosTakenOn(roverId: Long, date: LocalDate): DayPhotos? = null
}
