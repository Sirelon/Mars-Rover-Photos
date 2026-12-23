package com.sirelon.marsroverphotos.presentation.viewmodels

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.map
import androidx.paging.testing.asSnapshot
import com.sirelon.marsroverphotos.data.database.entities.MarsImage
import com.sirelon.marsroverphotos.data.paging.FakeImagesDao
import com.sirelon.marsroverphotos.data.paging.FakePhotosRepository
import com.sirelon.marsroverphotos.data.paging.SolPagingSource
import com.sirelon.marsroverphotos.data.paging.marsImage
import com.sirelon.marsroverphotos.domain.models.CURIOSITY_ID
import com.sirelon.marsroverphotos.presentation.models.GridItem
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The feed holds one "Remove ads" card, next to a photo of the page it opened on. */
class RemoveAdsFeedCardTest {

    private var openingPhotos: List<MarsImage> = emptyList()

    private suspend fun feed(anchorSol: Long): List<String> = Pager(
        config = PagingConfig(pageSize = 20, prefetchDistance = 10, initialLoadSize = 20, enablePlaceholders = false),
        initialKey = anchorSol,
    ) {
        SolPagingSource(
            photosRepository = FakePhotosRepository(
                mapOf(
                    1L to listOf(marsImage("a1", 1), marsImage("a2", 1)),
                    // Sol 2 is empty, so a feed anchored there opens on sol 3.
                    3L to listOf(marsImage("c1", 3), marsImage("c2", 3)),
                    4L to listOf(marsImage("d1", 4)),
                ),
            ),
            imagesDao = FakeImagesDao(),
            roverId = CURIOSITY_ID,
            cameras = emptySet(),
            initialSol = anchorSol,
            minSol = 1,
            maxSol = 4,
            onRefreshPhotos = { openingPhotos = it },
        )
    }.flow
        .map { data ->
            data.map { GridItem.PhotoItem(it) as GridItem }
                .withRemoveAdsCard { openingPhotos.lastOrNull()?.id }
        }
        .asSnapshot()
        .map { if (it is GridItem.PhotoItem) it.id else "card" }

    @Test
    fun oneCardOnTheOpeningDay() = runTest {
        assertEquals(listOf("a1", "a2", "c1", "c2", "card", "d1"), feed(anchorSol = 3))
    }

    @Test
    fun followsTheDayAnEmptyAnchorResolvedTo() = runTest {
        assertEquals(listOf("a1", "a2", "c1", "c2", "card", "d1"), feed(anchorSol = 2))
    }

    @Test
    fun showsAfterTheLastPhotoOfTheFeed() = runTest {
        assertEquals(listOf("a1", "a2", "c1", "c2", "d1", "card"), feed(anchorSol = 4))
    }
}
