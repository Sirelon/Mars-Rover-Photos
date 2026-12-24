package com.sirelon.marsroverphotos.data.pathfinder

import com.sirelon.marsroverphotos.domain.models.PATHFINDER_ID
import com.sirelon.marsroverphotos.domain.models.PHOENIX_ID
import com.sirelon.marsroverphotos.domain.models.SOJOURNER_ID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The parser against fixtures lifted from the real catalogues. The format is written by
 * `scripts/generate-pathfinder-catalogs.mjs`.
 */
class PathfinderCatalogParserTest {

    private fun lander(vararg rows: String) = PathfinderCatalogParser.parse(
        (listOf("pathfinder-catalog v1 rows=${rows.size}") + rows).joinToString("\n") + "\n",
        PATHFINDER_ID,
    )

    private fun rover(vararg rows: String) = PathfinderCatalogParser.parse(
        (listOf("sojourner-catalog v1 rows=${rows.size}") + rows).joinToString("\n") + "\n",
        SOJOURNER_ID,
    )

    @Test
    fun `a lander row becomes a fully described photo`() {
        val photo = lander("IMP_EDR-1246747799-REGULAR-0022120002|1|1997-07-04T22:49:51Z|965|L|1|LANDER")
            .getValue(1L).single()

        assertEquals("IMP_EDR-1246747799-REGULAR-0022120002", photo.id)
        assertEquals(1L, photo.sol)
        assertEquals(PATHFINDER_ID, photo.roverId)
        assertEquals("1997-07-04T22:49:51Z", photo.earthDate)
        assertEquals(
            "https://pds.nasa.gov/data/mpfl-m-imp-2-edr-v1.0/mpim_0001/browse/lander/seq0022/c1246xxx/i747799l.gif",
            photo.imageUrl,
        )
        assertEquals("IMP", photo.camera?.name)
        assertEquals("Imager for Mars Pathfinder", photo.camera?.fullName)
        assertEquals("Imager for Mars Pathfinder", photo.name)
        assertEquals("965 nm filter, left eye", photo.description)
        assertEquals("NASA/JPL-Caltech/University of Arizona", photo.credit)
    }

    @Test
    fun `the volume, target and eye of a lander row reach its URL`() {
        val photo = lander("IMP_EDR-1247978795-REGULAR-0151040133|15|1997-07-19T04:46:30Z|440|R|2|SKY")
            .getValue(15L).single()

        assertTrue(photo.imageUrl.endsWith("/mpim_0002/browse/sky/seq0151/c1247xxx/i978795r.gif"))
        assertEquals("440 nm filter, right eye", photo.description)
    }

    @Test
    fun `each Sojourner image kind has its camera and directory`() {
        val photos = rover(
            "RVR_EDR-1246849814-L002535-LEFT|2|1997-07-06T03:10:06Z",
            "RVR_EDR-1246849815-L002536-RIGHT|2|1997-07-06T03:10:07Z",
            "RVR_EDR-1246930208-S003029-COLOR|2|1997-07-07T01:30:00Z",
            "RVR_EDR-1247199566-A000000-REAR|2|1997-07-10T04:19:19Z",
        ).getValue(2L)

        assertEquals(listOf("LEFT", "RIGHT", "REAR", "REAR"), photos.map { it.camera?.name })
        val base = "https://pds.nasa.gov/data/mpfr-m-rvrcam-2-edr-v1.0/mprv_0001/browse/rvr_edr"
        assertEquals(
            listOf(
                "$base/rvr_left/r6849814.gif",
                "$base/rvrright/r6849815.gif",
                "$base/rvr_clr/r6930208.gif",
                "$base/rvr_rear/r7199566.gif",
            ),
            photos.map { it.imageUrl },
        )
        assertTrue(photos.all { it.roverId == SOJOURNER_ID && it.credit == "NASA/JPL-Caltech" })
        assertNull(photos.first().description)
    }

    @Test
    fun `a Sojourner row without an image id still resolves`() {
        val photo = rover("RVR_EDR-1253404503--LEFT|76|1997-09-19T23:50:03Z").getValue(76L).single()

        assertEquals("LEFT", photo.camera?.name)
        assertTrue(photo.imageUrl.endsWith("/rvr_left/r3404503.gif"))
    }

    @Test
    fun `photos group by sol and keep the order they were taken in`() {
        val parsed = lander(
            "IMP_EDR-1246747799-REGULAR-0022120002|1|1997-07-04T22:49:51Z|965|L|1|LANDER",
            "IMP_EDR-1246747809-REGULAR-0022120004|1|1997-07-04T22:50:01Z|965|L|1|LANDER",
            "IMP_EDR-1247978795-REGULAR-0151040133|15|1997-07-19T04:46:30Z|440|R|2|SKY",
        )

        assertEquals(setOf(1L, 15L), parsed.keys)
        assertEquals(listOf(0, 1), parsed.getValue(1L).map { it.order })
        assertEquals("IMP_EDR-1246747809-REGULAR-0022120004", parsed.getValue(1L)[1].id)
    }

    @Test
    fun `an unknown header, camera or mission fails loudly`() {
        assertFailsWith<IllegalArgumentException> {
            PathfinderCatalogParser.parse("pathfinder-catalog v2 rows=0\n", PATHFINDER_ID)
        }
        // One mission's catalogue must never be read as the other's.
        assertFailsWith<IllegalArgumentException> {
            PathfinderCatalogParser.parse("pathfinder-catalog v1 rows=0\n", SOJOURNER_ID)
        }
        assertFailsWith<IllegalStateException> { rover("RVR_EDR-1246849814-L002535-TOP|2|1997-07-06T03:10:06Z") }
        assertFailsWith<IllegalStateException> { PathfinderCatalogParser.resourceFor(PHOENIX_ID) }
    }
}
