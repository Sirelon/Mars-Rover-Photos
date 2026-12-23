package com.sirelon.marsroverphotos.data.repositories

import androidx.paging.PagingDataEvent
import androidx.paging.PagingDataPresenter
import androidx.paging.testing.asSnapshot
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.sirelon.marsroverphotos.data.database.AppDataBase
import com.sirelon.marsroverphotos.data.database.entities.MarsImage
import com.sirelon.marsroverphotos.domain.models.EducationalFact
import com.sirelon.marsroverphotos.domain.models.FirebasePhoto
import com.sirelon.marsroverphotos.domain.models.RoverCamera
import com.sirelon.marsroverphotos.domain.repositories.FavoriteSortOrder
import com.sirelon.marsroverphotos.platform.IFirebasePhotos
import com.sirelon.marsroverphotos.platform.configureCommon
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.ContinuationInterceptor
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * FavoriteScreen scrolls to the index from [ImagesRepositoryImpl.loadFavoriteIndex], so that index
 * must name the same photo in the paged list, whichever pages are loaded. Runs on a real in-memory
 * database: Room decides which rows a page and a refresh hold.
 */
class FavoritePagingTest {

    private val database = Room.inMemoryDatabaseBuilder<AppDataBase>()
        .setDriver(BundledSQLiteDriver())
        .configureCommon()
        .build()
    private val dao = database.imagesDao()

    @AfterTest
    fun tearDown() = database.close()

    @Test
    fun indexOfAPhotoBeyondTheLoadedPagesIsItsPlaceInTheList() = withFavorites { repository, list ->
        val index = repository.loadFavoriteIndex(photoId(FAR), FavoriteSortOrder.Recent, roverId = null)

        assertEquals(FAR, index)
        assertEquals(COUNT, list.size)
        list.awaitPhotoAt(index, photoId(FAR))
    }

    @Test
    fun indexStaysValidAfterAWriteReloadsTheListAroundTheViewport() = withFavorites { repository, list ->
        list.awaitPhotoAt(FAR, photoId(FAR))

        // Any write to the table reloads the list around the last photo read.
        dao.updateFavorite(photoId(0), favorite = false, counter = 0, favoritedAt = null)
        withTimeout(TIMEOUT_MS) { while (list.size != COUNT - 1) delay(POLL_MS) }

        val index = repository.loadFavoriteIndex(photoId(NEAR), FavoriteSortOrder.Recent, roverId = null)
        assertEquals(NEAR - 1, index)
        list.awaitPhotoAt(index, photoId(NEAR))
    }

    @Test
    fun cameraOrderIndexCountsPhotosWithoutACamera() = runBlocking {
        val mast = RoverCamera(id = 1, name = "MAST", fullName = "Mast Camera")
        val navcam = RoverCamera(id = 2, name = "NAVCAM", fullName = "Navigation Camera")
        dao.insertImages(List(12) { favorite(it).copy(camera = listOf(null, navcam, mast)[it % 3]) })
        val repository = ImagesRepositoryImpl(dao, NoFirebasePhotos, appScope = this)

        val listed = repository.loadFavoritePaged(FavoriteSortOrder.ByCamera, roverId = null).asSnapshot()

        assertEquals(12, listed.size)
        listed.forEachIndexed { position, photo ->
            assertEquals(position, repository.loadFavoriteIndex(photo.id, FavoriteSortOrder.ByCamera, roverId = null))
        }
    }

    private fun withFavorites(
        block: suspend (ImagesRepositoryImpl, FavoriteList) -> Unit,
    ) = runBlocking {
        dao.insertImages(List(COUNT, ::favorite))
        coroutineScope {
            val repository = ImagesRepositoryImpl(dao, NoFirebasePhotos, appScope = this)
            val list = FavoriteList(this)
            val collecting = launch {
                repository.loadFavoritePaged(FavoriteSortOrder.Recent, roverId = null)
                    .collectLatest(list::collectFrom)
            }
            withTimeout(TIMEOUT_MS) { while (list.size == 0) delay(POLL_MS) }
            block(repository, list)
            collecting.cancelAndJoin()
        }
    }

    /** The list as the grid sees it: reading an item asks paging to load the rows around it. */
    private class FavoriteList(scope: CoroutineScope) :
        PagingDataPresenter<MarsImage>(mainContext = scope.coroutineContext[ContinuationInterceptor]!!) {

        override suspend fun presentPagingDataEvent(event: PagingDataEvent<MarsImage>) = Unit

        suspend fun awaitPhotoAt(index: Int, id: String) = withTimeout(TIMEOUT_MS) {
            while (get(index) == null) delay(POLL_MS)
            assertEquals(id, peek(index)?.id)
        }
    }

    private object NoFirebasePhotos : IFirebasePhotos {
        override suspend fun updatePhotoShareCounter(photo: MarsImage) = Unit
        override suspend fun updatePhotoSaveCounter(photo: MarsImage) = Unit
        override suspend fun updatePhotoScaleCounter(photo: MarsImage) = Unit
        override suspend fun updatePhotoSeenCounter(photo: MarsImage) = Unit
        override suspend fun updatePhotoFavoriteCounter(photo: MarsImage, increment: Boolean) = Unit
        override suspend fun loadPopularPhotos(
            count: Int,
            cursor: IFirebasePhotos.PopularCursor?,
        ): List<FirebasePhoto> = emptyList()
        override suspend fun loadEducationalFacts(): List<EducationalFact> = emptyList()
    }

    private companion object {
        const val COUNT = 300
        const val NEAR = 5
        const val FAR = 250
        const val TIMEOUT_MS = 10_000L
        const val POLL_MS = 10L

        fun photoId(index: Int) = "photo-$index"

        /** Newest favorite first, so the photo's number is its index in the Recent order. */
        fun favorite(index: Int) = MarsImage(
            id = photoId(index),
            order = 0,
            sol = 1,
            name = null,
            imageUrl = "https://example.test/$index.jpg",
            earthDate = "2021-02-18",
            camera = null,
            favorite = true,
            favoritedAt = (COUNT - index).toLong(),
            stats = MarsImage.Stats(see = 0, scale = 0, save = 0, share = 0, favorite = 0),
        )
    }
}
