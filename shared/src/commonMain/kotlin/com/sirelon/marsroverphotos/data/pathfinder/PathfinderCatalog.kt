package com.sirelon.marsroverphotos.data.pathfinder

import com.sirelon.marsroverphotos.data.database.entities.MarsImage
import com.sirelon.marsroverphotos.domain.models.PATHFINDER_ID
import com.sirelon.marsroverphotos.domain.models.RoverCamera
import com.sirelon.marsroverphotos.domain.models.SOJOURNER_ID
import com.sirelon.marsroverphotos.shared.resources.Res
import com.sirelon.marsroverphotos.utils.Logger
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.ExperimentalResourceApi

/**
 * The photos of the 1997 Mars Pathfinder mission: the lander's and the Sojourner rover's, each
 * served from its own bundled catalogue. Like Viking and Phoenix, neither has a photo API: the PDS
 * archive is a static file tree, so the app ships the index of what is in it.
 *
 * The lander's catalogue holds 1,220 of 16,661 frames; the rest are sun and sky studies,
 * calibration, damaged frames and repeats of one view. Sojourner's holds 513 of 627 exposures.
 * `scripts/generate-pathfinder-catalogs.mjs` documents each cut and verifies every derived URL
 * against the live archive before it writes. Regenerate the catalogues there, never by hand.
 *
 * Every row carries a real sol, so both look like any sol-keyed rover upstream of the
 * [com.sirelon.marsroverphotos.domain.repositories.PhotosRepository] seam. The archive counts the
 * landing day as sol 1, so there is no sol 0.
 */
class PathfinderCatalog {

    private val mutex = Mutex()
    private val bySol = mutableMapOf<Long, Map<Long, List<MarsImage>>>()

    /**
     * Photos taken on [sol], optionally narrowed to one camera. Returns an empty list for a sol
     * with no photos; `SolPagingSource` treats empty as "keep scanning", so this never throws.
     */
    suspend fun photosForSol(roverId: Long, sol: Long, camera: String?): List<MarsImage> {
        val photos = catalog(roverId)[sol].orEmpty()
        return if (camera == null) photos else photos.filter { it.camera?.name == camera }
    }

    /** Photos taken on [date] (UTC), in the order they were taken. */
    suspend fun photosTakenOn(roverId: Long, date: LocalDate): List<MarsImage> {
        val day = date.toString()
        return catalog(roverId).entries.sortedBy { it.key }.flatMap { it.value }.filter { it.earthDate.startsWith(day) }
    }

    /** A random photo from the whole mission, for surfaces that want "something to show". */
    suspend fun randomPhoto(roverId: Long): MarsImage? = catalog(roverId).values.flatten().randomOrNull()

    private suspend fun catalog(roverId: Long): Map<Long, List<MarsImage>> = mutex.withLock {
        bySol.getOrPut(roverId) {
            val fileName = PathfinderCatalogParser.resourceFor(roverId)
            try {
                @OptIn(ExperimentalResourceApi::class)
                val text = Res.readBytes("files/$fileName").decodeToString()
                PathfinderCatalogParser.parse(text, roverId).also {
                    Logger.d("PathfinderCatalog") { "Parsed $fileName: ${it.size} populated sols" }
                }
            } catch (e: Exception) {
                // An unreadable bundled resource is a packaging fault, not a user-facing error:
                // degrade to an empty mission rather than crashing the feed.
                Logger.e("PathfinderCatalog", e) { "Failed to read $fileName" }
                emptyMap()
            }
        }
    }
}

/**
 * Parses the two generated catalogue texts. Kept free of the resource API and of coroutines so the
 * format can be tested directly against fixtures.
 *
 * Format (see `scripts/generate-pathfinder-catalogs.mjs`):
 * ```
 * pathfinder-catalog v1 rows=1220
 * IMP_EDR-1246747799-REGULAR-0022120002|1|1997-07-04T22:49:51Z|965|L|1|LANDER
 *     productId | sol | UTC time | filter nm | eye | volume | target
 *
 * sojourner-catalog v1 rows=513
 * RVR_EDR-1246849814-L002535-LEFT|2|1997-07-06T03:10:06Z
 *     productId | sol | UTC time
 * ```
 */
object PathfinderCatalogParser {

    private const val LANDER_BASE = "https://pds.nasa.gov/data/mpfl-m-imp-2-edr-v1.0"
    private const val ROVER_BASE = "https://pds.nasa.gov/data/mpfr-m-rvrcam-2-edr-v1.0/mprv_0001/browse/rvr_edr"

    private val landerCamera = RoverCamera(id = 1, name = "IMP", fullName = "Imager for Mars Pathfinder")

    fun resourceFor(roverId: Long): String = "${catalogueName(roverId)}_catalog.txt"

    /** Returns the photos grouped by sol, in the order they were taken. */
    fun parse(text: String, roverId: Long): Map<Long, List<MarsImage>> {
        val lines = text.lineSequence().iterator()
        val header = lines.next()
        require(header.startsWith("${catalogueName(roverId)}-catalog v1")) {
            "Unsupported catalogue header for rover id=$roverId: $header"
        }

        val result = mutableMapOf<Long, MutableList<MarsImage>>()
        while (lines.hasNext()) {
            val line = lines.next()
            if (line.isBlank()) continue
            val fields = line.split('|')
            val photos = result.getOrPut(fields[1].toLong()) { mutableListOf() }
            photos += if (roverId == PATHFINDER_ID) landerPhoto(fields, photos.size) else roverPhoto(fields, photos.size)
        }
        return result
    }

    private fun catalogueName(roverId: Long): String = when (roverId) {
        PATHFINDER_ID -> "pathfinder"
        SOJOURNER_ID -> "sojourner"
        else -> error("No Pathfinder catalogue for rover id=$roverId")
    }

    /**
     * `IMP_EDR-1246747799-REGULAR-0022120002`, left eye, volume 1, target LANDER is served at
     * `.../mpim_0001/browse/lander/seq0022/c1246xxx/i747799l.gif`: the spacecraft clock gives the
     * `c` directory and the file name, the image id's first four digits the sequence directory.
     */
    private fun landerPhoto(fields: List<String>, order: Int): MarsImage {
        val (productId, sol, earthDate, wavelength, eye) = fields
        val volume = fields[5]
        val target = fields[6].lowercase()
        val clock = productId.split('-')[1]
        val sequence = productId.substringAfterLast('-').take(4)
        return photo(
            productId = productId,
            sol = sol,
            earthDate = earthDate,
            order = order,
            roverId = PATHFINDER_ID,
            camera = landerCamera,
            imageUrl = "$LANDER_BASE/mpim_000$volume/browse/$target/seq$sequence/" +
                "c${clock.take(4)}xxx/i${clock.drop(4)}${eye.lowercase()}.gif",
            description = "$wavelength nm filter, ${if (eye == "L") "left" else "right"} eye",
            credit = "NASA/JPL-Caltech/University of Arizona",
        )
    }

    /** `RVR_EDR-1246849814-L002535-LEFT` is served at `.../rvr_left/r6849814.gif`. */
    private fun roverPhoto(fields: List<String>, order: Int): MarsImage {
        val (productId, sol, earthDate) = fields
        val product = RoverProduct.forProductId(productId)
        return photo(
            productId = productId,
            sol = sol,
            earthDate = earthDate,
            order = order,
            roverId = SOJOURNER_ID,
            camera = product.camera,
            imageUrl = "$ROVER_BASE/${product.directory}/r${productId.split('-')[1].drop(3)}.gif",
            description = null,
            credit = "NASA/JPL-Caltech",
        )
    }

    private fun photo(
        productId: String,
        sol: String,
        earthDate: String,
        order: Int,
        roverId: Long,
        camera: RoverCamera,
        imageUrl: String,
        description: String?,
        credit: String,
    ) = MarsImage(
        id = productId,
        order = order,
        sol = sol.toLong(),
        name = camera.fullName,
        imageUrl = imageUrl,
        earthDate = earthDate,
        roverId = roverId,
        camera = camera,
        stats = MarsImage.Stats(see = 0, scale = 0, save = 0, share = 0, favorite = 0),
        description = description,
        credit = credit,
    )

    /**
     * The archive's four image kinds from three cameras. COLOR is the rear camera's frame with its
     * color mosaic resolved; REAR is the raw frame, used where no color version exists.
     */
    private enum class RoverProduct(val directory: String, val camera: RoverCamera) {
        LEFT("rvr_left", RoverCamera(id = 1, name = "LEFT", fullName = "Front Left Camera")),
        RIGHT("rvrright", RoverCamera(id = 2, name = "RIGHT", fullName = "Front Right Camera")),
        COLOR("rvr_clr", RoverCamera(id = 3, name = "REAR", fullName = "Rear Color Camera")),
        REAR("rvr_rear", RoverCamera(id = 3, name = "REAR", fullName = "Rear Color Camera"));

        companion object {
            fun forProductId(productId: String): RoverProduct =
                entries.firstOrNull { it.name == productId.substringAfterLast('-') }
                    ?: error("No Sojourner camera for product $productId")
        }
    }
}
