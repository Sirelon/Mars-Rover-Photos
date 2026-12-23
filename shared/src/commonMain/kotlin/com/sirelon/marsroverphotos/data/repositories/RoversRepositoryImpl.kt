package com.sirelon.marsroverphotos.data.repositories

import com.sirelon.marsroverphotos.data.database.dao.RoverDao
import com.sirelon.marsroverphotos.data.network.RestApi
import com.sirelon.marsroverphotos.domain.models.CURIOSITY_ID
import com.sirelon.marsroverphotos.domain.models.INGENUITY_ID
import com.sirelon.marsroverphotos.domain.models.INSIGHT_ID
import com.sirelon.marsroverphotos.domain.models.OPPORTUNITY_ID
import com.sirelon.marsroverphotos.domain.models.PATHFINDER_ID
import com.sirelon.marsroverphotos.domain.models.PERSEVERANCE_ID
import com.sirelon.marsroverphotos.domain.models.PHOENIX_ID
import com.sirelon.marsroverphotos.domain.models.Rover
import com.sirelon.marsroverphotos.domain.models.SOJOURNER_ID
import com.sirelon.marsroverphotos.domain.models.SPIRIT_ID
import com.sirelon.marsroverphotos.domain.models.VIKING_1_ID
import com.sirelon.marsroverphotos.domain.models.VIKING_2_ID
import com.sirelon.marsroverphotos.domain.models.inDisplayOrder
import com.sirelon.marsroverphotos.domain.repositories.RoversRepository
import com.sirelon.marsroverphotos.utils.Logger
import com.sirelon.marsroverphotos.utils.RoverDateUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.time.Clock

/**
 * Implementation of RoversRepository.
 * Manages rover metadata and synchronization with NASA API.
 *
 * @author romanishin
 * @since 07.11.16 on 12:42
 */
class RoversRepositoryImpl(
    private val roverDao: RoverDao,
    private val api: RestApi,
    private val applicationScope: CoroutineScope
) : RoversRepository {

    private var initializationJob: Job? = null

    /**
     * Initialize the repository by seeding the database with rover data
     * and starting background synchronization tasks.
     * Should be called once on app startup.
     */
    override fun initialize() {
        if (initializationJob?.isActive == true) {
            Logger.d("RoversRepository") { "Already initialized" }
            return
        }

        initializationJob = applicationScope.launch {
            try {
                // Seed initial rover data
                seedRovers()

                // Persist Perseverance's mission-wide photo count. Only unfiltered requests feed
                // this flow — see [RestApi.perseveranceTotalImages]. Insight has no such source
                // (its raw feed only reports per-query totals), so its count stays as seeded.
                launch {
                    try {
                        api.perseveranceTotalImages.collectLatest { totalPhotos ->
                            Logger.d("RoversRepository") { "Perseverance total photos: $totalPhotos" }
                            roverDao.updateRoverCountPhotos(PERSEVERANCE_ID, totalPhotos)
                        }
                    } catch (e: Exception) {
                        Logger.e("RoversRepository", e) { "Error observing Perseverance photo count" }
                    }
                }

                // Proactively fetch 1 Perseverance photo so total_images is populated early,
                // giving randomize() an accurate page range on first open.
                launch {
                    try {
                        api.getPerseveranceLatestPhotos(count = 1)
                    } catch (e: Exception) {
                        Logger.e("RoversRepository", e) { "Error pre-fetching Perseverance count" }
                    }
                }

                // Derive Curiosity maxSol from the MSL raw feed (mars-photos manifests are dead).
                // Runs concurrently with seeding so the DB is updated before the photos screen
                // opens, ensuring goToLatest() anchors on the real latest sol.
                launch {
                    try {
                        val latestSol = api.getCuriosityLatestSol() ?: return@launch
                        val curiosity = roverDao.loadRoverById(CURIOSITY_ID) ?: return@launch
                        val dateUtil = RoverDateUtil(curiosity)
                        val maxDate = dateUtil.parseTime(dateUtil.dateFromSol(latestSol))
                        roverDao.updateMaxSolAndDate(CURIOSITY_ID, latestSol, maxDate)
                        Logger.d("RoversRepository") { "Updated Curiosity maxSol=$latestSol, maxDate=$maxDate" }
                    } catch (e: Exception) {
                        Logger.e("RoversRepository", e) { "Error fetching Curiosity maxSol from MSL feed" }
                    }
                }


            } catch (e: Exception) {
                Logger.e("RoversRepository", e) { "Error initializing RoversRepository" }
            }
        }
    }

    /**
     * Seed the database with initial rover data.
     * Uses current time to calculate max dates and sols for active rovers.
     */
    private suspend fun seedRovers() {
        try {
            val currentTimeMillis = Clock.System.now().toEpochMilliseconds()

            // Perseverance (active)
            val perseveranceBase = Rover(
                id = PERSEVERANCE_ID,
                name = "Perseverance",
                drawableName = "img_perseverance",
                landingDate = "2021-02-18",
                launchDate = "2020-07-30",
                status = "active",
                maxSol = 95,
                maxDate = "2021-07-30",
                // Rough estimate for June 2026 (~1900 sols active); updated at runtime from API.
                totalPhotos = 350_000
            )
            val dateUtilP = RoverDateUtil(perseveranceBase)
            val perseverance = perseveranceBase.copy(
                maxDate = dateUtilP.parseTime(currentTimeMillis),
                maxSol = dateUtilP.solFromDate(currentTimeMillis)
            )

            // Insight (mission ended ~Dec 2022, sol ~1435)
            // The mission is complete — do not extend maxSol beyond the actual last sol.
            val insight = Rover(
                id = INSIGHT_ID,
                name = "Insight",
                drawableName = "img_insight",
                landingDate = "2018-11-26",
                launchDate = "2018-05-05",
                status = "complete",
                maxSol = 1435,
                maxDate = "2022-12-21",
                totalPhotos = 5731
            )

            // Curiosity (active)
            val curiosity = Rover(
                id = CURIOSITY_ID,
                name = "Curiosity",
                drawableName = "img_curiosity",
                landingDate = "2012-08-06",
                launchDate = "2011-11-26",
                status = "active",
                maxSol = 1505,
                maxDate = "2017-09-18",
                totalPhotos = 320999
            )

            // Opportunity (complete)
            val opportunity = Rover(
                id = OPPORTUNITY_ID,
                name = "Opportunity",
                drawableName = "img_opportunity",
                landingDate = "2004-01-25",
                launchDate = "2003-07-07",
                status = "complete",
                maxSol = 4535,
                maxDate = "2017-02-22",
                totalPhotos = 187093
            )

            // Spirit (complete)
            val spirit = Rover(
                id = SPIRIT_ID,
                name = "Spirit",
                drawableName = "img_spirit",
                landingDate = "2004-01-04",
                launchDate = "2003-06-10",
                status = "complete",
                maxSol = 2208,
                maxDate = "2010-03-21",
                totalPhotos = 124550
            )

            // Viking Lander 1 (complete) — the first spacecraft to photograph the surface of Mars.
            // Bounds are exact and describe what the app can actually show: they come from the same
            // PDS index that generates the bundled catalogue, after its narrow instrument-reading
            // frames are dropped. Unlike the API-backed rovers there is nothing to refresh at runtime.
            val viking1 = Rover(
                id = VIKING_1_ID,
                name = "Viking 1",
                drawableName = "img_viking1",
                landingDate = "1976-07-20",
                launchDate = "1975-08-20",
                status = "complete",
                maxSol = 2230,
                maxDate = "1982-10-28",
                totalPhotos = 1333
            )

            // Viking Lander 2 (complete)
            val viking2 = Rover(
                id = VIKING_2_ID,
                name = "Viking 2",
                drawableName = "img_viking2",
                landingDate = "1976-09-03",
                launchDate = "1975-09-09",
                status = "complete",
                maxSol = 1212,
                maxDate = "1980-02-01",
                totalPhotos = 1581
            )

            // Ingenuity (complete) — the Mars Helicopter. It arrived folded under Perseverance's
            // belly and never had a sol clock of its own, so it is seeded with Perseverance's
            // landing date: every sol<->date conversion in the app derives from that field, and
            // dating it from its own deployment instead would skew the pickers by 43 sols. Its
            // first images are from sol 43, the day it was set down (see RoverMissionData.getMinSol).
            // The campaign closed in Feb 2024, so these bounds are final — nothing refreshes them.
            val ingenuity = Rover(
                id = INGENUITY_ID,
                name = "Ingenuity Helicopter",
                drawableName = "img_ingenuity",
                landingDate = "2021-02-18",
                launchDate = "2020-07-30",
                status = "complete",
                maxSol = 1069,
                maxDate = "2024-02-22",
                totalPhotos = 14553
            )

            // Phoenix Mars Lander (complete). Like Viking, the bounds describe the bundled catalogue:
            // its last photo is from sol 151, a week before the final contact on 2008-11-02.
            val phoenix = Rover(
                id = PHOENIX_ID,
                name = "Phoenix",
                drawableName = "img_phoenix",
                landingDate = "2008-05-25",
                launchDate = "2007-08-04",
                status = "complete",
                maxSol = 151,
                maxDate = "2008-10-27",
                totalPhotos = 1924
            )

            // Mars Pathfinder and its Sojourner rover (both complete). One spacecraft, one landing,
            // two missions in the list. The bounds describe the bundled catalogues; the archive
            // counts the landing day as sol 1 (see RoverMissionData.getMinSol).
            val pathfinder = Rover(
                id = PATHFINDER_ID,
                name = "Pathfinder",
                drawableName = "img_pathfinder",
                landingDate = "1997-07-04",
                launchDate = "1996-12-04",
                status = "complete",
                maxSol = 83,
                maxDate = "1997-09-27",
                totalPhotos = 1220
            )

            val sojourner = Rover(
                id = SOJOURNER_ID,
                name = "Sojourner",
                drawableName = "img_sojourner",
                landingDate = "1997-07-04",
                launchDate = "1996-12-04",
                status = "complete",
                maxSol = 81,
                maxDate = "1997-09-25",
                totalPhotos = 513
            )

            roverDao.insertRovers(
                perseverance, insight, curiosity, opportunity, spirit, viking1, viking2, ingenuity, phoenix,
                pathfinder, sojourner
            )
            // Force-update Insight's mission-complete bounds for upgraded installs that
            // had stale active/wrong-sol data from a previous version (insertRovers ignores conflicts).
            roverDao.updateRoverMissionBounds(INSIGHT_ID, "complete", 1435, "2022-12-21", 5731)
            Logger.d("RoversRepository") { "Rovers seeded successfully" }
        } catch (e: Exception) {
            Logger.e("RoversRepository", e) { "Error seeding rovers" }
        }
    }

    override fun getRovers(): Flow<List<Rover>> {
        return roverDao.getRovers().map { rovers -> rovers.inDisplayOrder() }
    }

    override suspend fun loadRoverById(id: Long): Rover? {
        return roverDao.loadRoverById(id)
    }
}
