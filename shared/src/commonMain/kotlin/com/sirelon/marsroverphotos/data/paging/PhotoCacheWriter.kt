package com.sirelon.marsroverphotos.data.paging

import com.sirelon.marsroverphotos.data.database.dao.ImagesDao
import com.sirelon.marsroverphotos.data.database.entities.MarsImage
import com.sirelon.marsroverphotos.utils.Logger
import kotlinx.coroutines.CancellationException

/**
 * Write-through cache shared by the paging sources: persist the freshly-fetched photos
 * (INSERT IGNORE — never clobbers existing favorite/stats), then return them with any persisted
 * favorite/stats merged back, preserving the network ordering. Falls back to the network photos
 * if the DB write fails.
 *
 * Eviction is a full-table `DELETE … ORDER BY … LIMIT`, too costly for the hot scroll path, so it
 * runs only every [EVICT_EVERY_N_LOADS] cached pages (the [CACHE_KEEP_LIMIT] is a soft ceiling,
 * not exact). Each paging source owns its own instance, so the counter is per source.
 */
internal class PhotoCacheWriter(private val imagesDao: ImagesDao) {

    /** Cached pages since the last eviction. */
    private var loadsSinceEviction = 0

    suspend fun cacheAndMerge(networkPhotos: List<MarsImage>): List<MarsImage> {
        if (networkPhotos.isEmpty()) return networkPhotos
        return try {
            imagesDao.insertImages(networkPhotos)
            if (++loadsSinceEviction >= EVICT_EVERY_N_LOADS) {
                loadsSinceEviction = 0
                try {
                    imagesDao.deleteNonUserImagesBeyondCount(CACHE_KEEP_LIMIT)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Logger.e(TAG, e) { "Cache eviction failed; continuing" }
                }
            }
            val persisted = imagesDao
                .loadImagesByIds(networkPhotos.map { it.id })
                .associateBy { it.id }
            // Merge ONLY user state (favorite + stats) from Room onto the network photo. The
            // insert is IGNORE, so persisted rows keep whatever `order` they were first cached
            // with (possibly an older page size or query, or the sol's first-cached value) —
            // serving them whole would corrupt the order-derived page math (chip, getRefreshKey,
            // viewer restore).
            networkPhotos.map { network ->
                val row = persisted[network.id] ?: return@map network
                network.copy(favorite = row.favorite, stats = row.stats)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.e(TAG, e) { "Write-through cache failed; serving network photos" }
            networkPhotos
        }
    }

    private companion object {
        const val TAG = "PhotoCacheWriter"
        const val CACHE_KEEP_LIMIT = 2000

        /** Run cache eviction once every this many cached pages (keeps it off the hot path). */
        const val EVICT_EVERY_N_LOADS = 20
    }
}
