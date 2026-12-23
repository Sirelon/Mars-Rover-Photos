package com.sirelon.marsroverphotos.data.database.dao

import androidx.paging.PagingSource
import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Update
import com.sirelon.marsroverphotos.data.database.entities.MarsImage
import com.sirelon.marsroverphotos.data.database.entities.PopularUpdate
import com.sirelon.marsroverphotos.domain.repositories.FavoriteCounts
import com.sirelon.marsroverphotos.domain.repositories.RoverCount
import kotlinx.coroutines.flow.Flow

/**
 * Created on 22.08.2020 17:42 for Mars-Rover-Photos.
 */
@Dao
@Suppress("TooManyFunctions")
interface ImagesDao {
    // Emits the number of users added to the database.
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertImages(images: List<MarsImage>): List<Long>

    // `order` is not unique (it restarts per sol / per popular batch), so every ordered query
    // adds `id` as a tiebreaker — offset-based paging over a non-deterministic tie order can
    // duplicate or skip items across page boundaries.
    @Query("SELECT * FROM images WHERE id IN (:ids) ORDER BY `order` ASC, id ASC")
    fun getImagesByIds(ids: List<String>): Flow<List<MarsImage>>

    @Query("UPDATE images SET favorite = :favorite, counter_favorite = :counter, favoritedAt = :favoritedAt WHERE id = :id")
    suspend fun updateFavorite(id: String, favorite: Boolean, counter: Long, favoritedAt: Long?)

    @Update(entity = MarsImage::class)
    suspend fun updatePopular(update: PopularUpdate)

    @Query("SELECT * FROM images WHERE id IN (:ids)")
    suspend fun loadImagesByIds(ids: List<String>): List<MarsImage>

    // Newest favorite first; rows favorited before the column existed (NULL) sort last.
    @Query("SELECT * FROM images WHERE favorite = 1 ORDER BY COALESCE(favoritedAt, 0) DESC, `order` ASC, id ASC")
    fun loadFavoriteImages(): Flow<List<MarsImage>>

    @Query("SELECT * FROM images WHERE popular = 1 ORDER BY `order` ASC, id ASC")
    fun loadPopularImages(): Flow<List<MarsImage>>

    // room-paging supports all KMP targets since room3 3.0.0-alpha05 (b/339934824)
    // roverId = null means all rovers; non-null filters to the specified rover.
    @Query("SELECT * FROM images WHERE favorite = 1 AND (:roverId IS NULL OR roverId = :roverId) ORDER BY COALESCE(favoritedAt, 0) DESC, `order` ASC, id ASC")
    fun loadFavoritePagedRecent(roverId: Long?): PagingSource<Int, MarsImage>

    @Query("SELECT * FROM images WHERE favorite = 1 AND (:roverId IS NULL OR roverId = :roverId) ORDER BY counter_see DESC, id ASC")
    fun loadFavoritePagedByViews(roverId: Long?): PagingSource<Int, MarsImage>

    // camera_name is NULL for a photo without a camera, and a NULL never compares as smaller or equal:
    // both camera queries read it as '' so favoriteIndexByCamera counts the rows this one lists first.
    @Query("SELECT * FROM images WHERE favorite = 1 AND (:roverId IS NULL OR roverId = :roverId) ORDER BY COALESCE(camera_name, '') ASC, id ASC")
    fun loadFavoritePagedByCamera(roverId: Long?): PagingSource<Int, MarsImage>

    @Query("SELECT roverId, COUNT(*) as count FROM images WHERE favorite = 1 GROUP BY roverId")
    fun loadFavoriteRoverCounts(): Flow<List<RoverCount>>

    @Query("SELECT COUNT(*) as saved, COUNT(DISTINCT roverId) as roverCount, COUNT(DISTINCT camera_name) as cameraCount FROM images WHERE favorite = 1")
    fun loadFavoriteCounts(): Flow<FavoriteCounts>

    @Query("""
        SELECT CASE
            WHEN NOT EXISTS(SELECT 1 FROM images WHERE id = :targetId AND favorite = 1 AND (:roverId IS NULL OR roverId = :roverId))
            THEN -1
            ELSE (SELECT COUNT(*) FROM images AS i, (SELECT COALESCE(favoritedAt, 0) AS at, `order` AS ord FROM images WHERE id = :targetId) AS t
                  WHERE i.favorite = 1 AND (:roverId IS NULL OR i.roverId = :roverId)
                    AND (COALESCE(i.favoritedAt, 0) > t.at
                         OR (COALESCE(i.favoritedAt, 0) = t.at AND i.`order` < t.ord)
                         OR (COALESCE(i.favoritedAt, 0) = t.at AND i.`order` = t.ord AND i.id < :targetId)))
        END
    """)
    suspend fun favoriteIndexRecent(targetId: String, roverId: Long?): Int

    @Query("""
        SELECT CASE
            WHEN NOT EXISTS(SELECT 1 FROM images WHERE id = :targetId AND favorite = 1 AND (:roverId IS NULL OR roverId = :roverId))
            THEN -1
            ELSE (SELECT COUNT(*) FROM images
                  WHERE favorite = 1 AND (:roverId IS NULL OR roverId = :roverId)
                    AND (counter_see > (SELECT counter_see FROM images WHERE id = :targetId)
                         OR (counter_see = (SELECT counter_see FROM images WHERE id = :targetId) AND id < :targetId)))
        END
    """)
    suspend fun favoriteIndexByViews(targetId: String, roverId: Long?): Int

    @Query("""
        SELECT CASE
            WHEN NOT EXISTS(SELECT 1 FROM images WHERE id = :targetId AND favorite = 1 AND (:roverId IS NULL OR roverId = :roverId))
            THEN -1
            ELSE (SELECT COUNT(*) FROM images
                  WHERE favorite = 1 AND (:roverId IS NULL OR roverId = :roverId)
                    AND (COALESCE(camera_name, '') < (SELECT COALESCE(camera_name, '') FROM images WHERE id = :targetId)
                         OR (COALESCE(camera_name, '') = (SELECT COALESCE(camera_name, '') FROM images WHERE id = :targetId) AND id < :targetId)))
        END
    """)
    suspend fun favoriteIndexByCamera(targetId: String, roverId: Long?): Int

    /**
     * Resets the popular flag on a REFRESH instead of deleting rows: deleting would drop
     * favorited photos and rows cached by the sol feed. Flag-reset preserves them;
     * [deleteNonUserImagesBeyondCount] handles cleanup of no-longer-referenced rows.
     */
    @Query("UPDATE images SET popular = 0 WHERE popular = 1")
    suspend fun clearPopularFlags()

    /**
     * Evicts cached (non-favorite, non-popular) images, keeping the [keepCount] most-recently
     * cached rows. Recency is expressed by SQLite's implicit `rowid` (monotonic with insertion):
     * the `order` column is reset per-sol so it does not express recency across sols.
     */
    @Query("""
        DELETE FROM images
        WHERE favorite = 0
          AND popular = 0
          AND id NOT IN (
            SELECT id FROM images
            WHERE favorite = 0 AND popular = 0
            ORDER BY rowid DESC
            LIMIT :keepCount
          )
    """)
    suspend fun deleteNonUserImagesBeyondCount(keepCount: Int)

    /** Cached photos of one rover's sol, for a sol feed whose network refresh failed. */
    @Query("SELECT * FROM images WHERE roverId = :roverId AND sol = :sol ORDER BY `order` ASC, id ASC")
    suspend fun loadCachedSol(roverId: Long, sol: Long): List<MarsImage>

    /**
     * Up to [limit] sols in [minSol]..[maxSol] that have cached photos of the rover, nearest to
     * [sol] first (the later sol wins a tie). The offline fallback of a sol feed walks them.
     */
    @Query(
        "SELECT DISTINCT sol FROM images WHERE roverId = :roverId AND sol BETWEEN :minSol AND :maxSol " +
            "ORDER BY ABS(sol - :sol) ASC, sol DESC LIMIT :limit"
    )
    suspend fun nearestCachedSols(roverId: Long, sol: Long, minSol: Long, maxSol: Long, limit: Int): List<Long>

    /**
     * Cached photos of one rover whose feed position `order` is in [fromOrder, toOrder), for a page
     * feed whose network refresh failed. Popular rows are excluded: their `order` is a position in
     * the popular list, not in the feed.
     */
    @Query(
        "SELECT * FROM images WHERE roverId = :roverId AND popular = 0 " +
            "AND `order` >= :fromOrder AND `order` < :toOrder ORDER BY `order` ASC, id ASC"
    )
    suspend fun loadCachedOrderRange(roverId: Long, fromOrder: Int, toOrder: Int): List<MarsImage>

    /**
     * The cached feed position `order` of the rover nearest to [order], or null when nothing is
     * cached. Popular rows are excluded, as in [loadCachedOrderRange].
     */
    @Query(
        "SELECT `order` FROM images WHERE roverId = :roverId AND popular = 0 " +
            "ORDER BY ABS(`order` - :order) ASC, `order` ASC LIMIT 1"
    )
    suspend fun nearestCachedOrder(roverId: Long, order: Int): Int?

    // TODO: Re-enable when Room KMP fixes Kotlin/Native @Transaction support
    // Do not name it 'withTransaction' see more here: https://issuetracker.google.com/issues/275678088
    // @Transaction
    // suspend fun withDaoTransaction(action: suspend () -> Unit) {
    //     action.invoke()
    // }
}
