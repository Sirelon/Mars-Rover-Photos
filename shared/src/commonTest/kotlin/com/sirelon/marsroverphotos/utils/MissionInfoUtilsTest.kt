package com.sirelon.marsroverphotos.utils

import com.sirelon.marsroverphotos.domain.models.PATHFINDER_ID
import com.sirelon.marsroverphotos.domain.models.PERSEVERANCE_ID
import com.sirelon.marsroverphotos.domain.models.Rover
import com.sirelon.marsroverphotos.domain.models.SOJOURNER_ID
import com.sirelon.marsroverphotos.presentation.viewmodels.MilestoneType
import kotlin.test.Test
import kotlin.test.assertEquals

class MissionInfoUtilsTest {

    @Test
    fun calculateEarthDaysActive_returnsInclusiveDays() {
        val days = calculateEarthDaysActive(
            landingDate = "2021-02-18",
            maxDate = "2021-02-20"
        )

        assertEquals(3L, days)
    }

    @Test
    fun calculateEarthDaysActive_returnsZeroForInvalidDates() {
        val days = calculateEarthDaysActive(
            landingDate = "invalid",
            maxDate = "2021-02-20"
        )

        assertEquals(0L, days)
    }

    @Test
    fun buildTimelineMilestones_activeRover_hasThreeMilestones() {
        val rover = buildRover(status = "active")

        val milestones = buildTimelineMilestones(rover)

        assertEquals(3, milestones.size)
        assertEquals(MilestoneType.LAUNCH, milestones[0].type)
        assertEquals(MilestoneType.LANDING, milestones[1].type)
        assertEquals(MilestoneType.CURRENT, milestones[2].type)
    }

    @Test
    fun buildTimelineMilestones_completeRover_endReplacesCurrent() {
        val rover = buildRover(status = "complete")

        val milestones = buildTimelineMilestones(rover)

        // A finished mission has no "current" position: END takes the third slot rather than being
        // appended after CURRENT. Both are built from maxDate/maxSol, so appending would render two
        // identical rows in the timeline.
        assertEquals(3, milestones.size)
        assertEquals(MilestoneType.LAUNCH, milestones[0].type)
        assertEquals(MilestoneType.LANDING, milestones[1].type)
        assertEquals(MilestoneType.END, milestones[2].type)
        assertEquals("End", milestones[2].label)
        assertEquals(rover.maxSol, milestones[2].sol)
    }

    @Test
    fun buildTimelineMilestones_completeRoverIsCaseInsensitive() {
        val milestones = buildTimelineMilestones(buildRover(status = "Complete"))

        assertEquals(MilestoneType.END, milestones.last().type)
    }

    @Test
    fun buildTimelineMilestones_landingSolFollowsTheMissionArchive() {
        fun landingSol(roverId: Long) =
            buildTimelineMilestones(buildRover(status = "complete", id = roverId))[1].sol

        assertEquals(0L, landingSol(PERSEVERANCE_ID))
        assertEquals(1L, landingSol(PATHFINDER_ID))
        assertEquals(1L, landingSol(SOJOURNER_ID))
    }

    private fun buildRover(status: String, id: Long = 1L): Rover {
        return Rover(
            id = id,
            name = "Test Rover",
            drawableName = "img_test",
            landingDate = "2021-02-18",
            launchDate = "2020-07-30",
            status = status,
            maxSol = 10L,
            maxDate = "2021-02-20",
            totalPhotos = 0
        )
    }
}
