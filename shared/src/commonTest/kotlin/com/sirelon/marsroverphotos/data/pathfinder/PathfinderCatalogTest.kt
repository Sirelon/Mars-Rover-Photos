package com.sirelon.marsroverphotos.data.pathfinder

import androidx.paging.PagingConfig
import androidx.paging.PagingSource
import androidx.paging.testing.TestPager
import com.sirelon.marsroverphotos.data.database.entities.MarsImage
import com.sirelon.marsroverphotos.data.network.RestApi
import com.sirelon.marsroverphotos.data.paging.FakeImagesDao
import com.sirelon.marsroverphotos.data.paging.SolPagingSource
import com.sirelon.marsroverphotos.data.repositories.PhotosRepositoryImpl
import com.sirelon.marsroverphotos.data.viking.VikingCatalog
import com.sirelon.marsroverphotos.domain.models.PATHFINDER_ID
import com.sirelon.marsroverphotos.domain.models.PhotosQueryRequest
import com.sirelon.marsroverphotos.domain.models.SOJOURNER_ID
import com.sirelon.marsroverphotos.domain.models.mission.RoverMissionData
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Exercises the two real bundled catalogues end to end, and the routing that puts them in front of
 * the network for Pathfinder and Sojourner.
 *
 * Counts here are the archive's, as filtered and verified by
 * `scripts/generate-pathfinder-catalogs.mjs`. If one of them changes, the generator was re-run
 * against different data or with different filters, and that deserves a look rather than a test edit.
 */
class PathfinderCatalogTest {

    private val catalog = PathfinderCatalog()
    private val repository = PhotosRepositoryImpl(
        api = RestApi(),
        vikingCatalog = VikingCatalog(),
        pathfinderCatalog = catalog,
    )

    private suspend fun allPhotos(roverId: Long) = (0L..100L).flatMap { catalog.photosForSol(roverId, it, camera = null) }

    @Test
    fun `holds every catalogued photo of both missions`() = runTest {
        val lander = allPhotos(PATHFINDER_ID)
        val rover = allPhotos(SOJOURNER_ID)

        assertEquals(1220, lander.size)
        assertTrue(lander.all { it.roverId == PATHFINDER_ID && it.camera?.name == "IMP" })

        assertEquals(513, rover.size)
        assertEquals(
            mapOf("LEFT" to 152, "RIGHT" to 141, "REAR" to 220),
            rover.groupingBy { it.camera!!.name }.eachCount(),
        )
        assertTrue(rover.all { it.roverId == SOJOURNER_ID })

        // The product id is the Room primary key: a duplicate would merge two photos.
        assertEquals(1220 + 513, (lander + rover).map { it.id }.distinct().size)
    }

    @Test
    fun `each mission starts on its min sol`() = runTest {
        for (roverId in listOf(PATHFINDER_ID, SOJOURNER_ID)) {
            assertEquals(RoverMissionData.getMinSol(roverId), allPhotos(roverId).minOf { it.sol })
        }
        val landingDay = catalog.photosForSol(PATHFINDER_ID, sol = 1, camera = null)
        assertEquals(179, landingDay.size)
        assertEquals("1997-07-04T22:49:51Z", landingDay.first().earthDate)
    }

    @Test
    fun `every catalogued camera is one the mission page lists`() = runTest {
        for (roverId in listOf(PATHFINDER_ID, SOJOURNER_ID)) {
            val listed = RoverMissionData.getCamerasForRover(roverId).map { it.name to it.fullName }.toSet()
            assertEquals(listed, allPhotos(roverId).map { it.camera!!.name to it.camera!!.fullName }.toSet())
        }
    }

    @Test
    fun `filters by camera`() = runTest {
        assertEquals(33, catalog.photosForSol(SOJOURNER_ID, sol = 5, camera = null).size)
        assertEquals(8, catalog.photosForSol(SOJOURNER_ID, sol = 5, camera = "LEFT").size)
        assertEquals(17, catalog.photosForSol(SOJOURNER_ID, sol = 5, camera = "REAR").size)
    }

    @Test
    fun `an empty sol is an empty list, not an error`() = runTest {
        assertTrue(catalog.photosForSol(PATHFINDER_ID, sol = 0, camera = null).isEmpty())
        assertTrue(catalog.photosForSol(PATHFINDER_ID, sol = 7, camera = null).isEmpty())
        assertTrue(catalog.photosForSol(SOJOURNER_ID, sol = 99_999, camera = null).isEmpty())
    }

    @Test
    fun `the repository routes both missions to their own catalogue`() = runTest {
        assertEquals(179, repository.refreshImages(PhotosQueryRequest(PATHFINDER_ID, sol = 1, camera = null)).size)
        assertEquals(33, repository.refreshImages(PhotosQueryRequest(SOJOURNER_ID, sol = 5, camera = null)).size)

        assertEquals(PATHFINDER_ID, catalog.randomPhoto(PATHFINDER_ID)?.roverId)
        assertEquals(SOJOURNER_ID, catalog.randomPhoto(SOJOURNER_ID)?.roverId)
    }

    @Test
    fun `the mission cards keep their bundled artwork`() = runTest {
        assertNull(repository.latestPhoto(PATHFINDER_ID))
        assertNull(repository.latestPhoto(SOJOURNER_ID))
    }

    @Test
    fun `the last sols are the ones the roster is seeded with`() = runTest {
        assertEquals("IMP_EDR-1254030199-REGULAR-0183100282" to 83L, allPhotos(PATHFINDER_ID).last().let { it.id to it.sol })
        assertEquals("RVR_EDR-1253854536-S081026-COLOR" to 81L, allPhotos(SOJOURNER_ID).last().let { it.id to it.sol })
    }

    @Test
    fun `the sol feed steps over empty sols`() = runTest {
        val pager = TestPager(
            // Mirrors the production config in RoverFeedPager.
            PagingConfig(pageSize = 20, prefetchDistance = 10, enablePlaceholders = false),
            SolPagingSource(
                photosRepository = repository,
                imagesDao = FakeImagesDao(),
                roverId = SOJOURNER_ID,
                cameras = emptySet(),
                initialSol = 42,
                minSol = 2,
                maxSol = 81,
            ),
        )

        // Sols 43 to 48 hold no whole photo, so the page after sol 42 is sol 49.
        val first = assertIs<PagingSource.LoadResult.Page<Long, MarsImage>>(pager.refresh())
        assertTrue(first.data.isNotEmpty() && first.data.all { it.sol == 42L })
        val second = assertIs<PagingSource.LoadResult.Page<Long, MarsImage>>(pager.append())
        assertEquals(49L, second.data.first().sol)
    }
}
