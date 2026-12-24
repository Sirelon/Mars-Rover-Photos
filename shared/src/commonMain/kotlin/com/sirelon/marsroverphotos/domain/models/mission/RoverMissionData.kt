package com.sirelon.marsroverphotos.domain.models.mission

import com.sirelon.marsroverphotos.domain.models.*

/**
 * Static data for rover cameras and mission information.
 */
object RoverMissionData {

    /**
     * Get camera specifications for a specific rover.
     */
    fun getCamerasForRover(roverId: Long): List<CameraSpec> {
        return when (roverId) {
            CURIOSITY_ID -> curiosityCameras
            OPPORTUNITY_ID -> opportunityCameras
            SPIRIT_ID -> spiritCameras
            PERSEVERANCE_ID -> perseveranceCameras
            INSIGHT_ID -> insightCameras
            VIKING_1_ID -> vikingCameras
            VIKING_2_ID -> vikingCameras
            INGENUITY_ID -> ingenuityCameras
            PHOENIX_ID -> phoenixCameras
            PATHFINDER_ID -> pathfinderCameras
            SOJOURNER_ID -> sojournerCameras
            else -> emptyList()
        }
    }

    /**
     * First sol this mission has photos for.
     *
     * Zero for everything that started taking pictures on arrival. Ingenuity is one exception:
     * it rode down folded under Perseverance's belly and returned nothing until sol 43, the day
     * it was set down on the surface. Anchoring its feed or its date picker any lower only offers
     * empty days. The Pathfinder archive counts the landing day as sol 1, and Sojourner, still
     * folded on the lander that day, has its first whole photo on sol 2.
     */
    fun getMinSol(roverId: Long): Long = when (roverId) {
        INGENUITY_ID -> 43L
        PATHFINDER_ID -> 1L
        SOJOURNER_ID -> 2L
        else -> 0L
    }

    /** The number the mission's own archive gives the landing day: sol 1 for Pathfinder, else sol 0. */
    fun getLandingSol(roverId: Long): Long = when (roverId) {
        PATHFINDER_ID, SOJOURNER_ID -> 1L
        else -> 0L
    }

    /** Landing site displayed in the mission hero and timeline (e.g. "Jezero Crater, Mars"). */
    fun getLandingLocation(roverId: Long): String = when (roverId) {
        CURIOSITY_ID    -> "Gale Crater, Mars"
        OPPORTUNITY_ID  -> "Meridiani Planum, Mars"
        SPIRIT_ID       -> "Gusev Crater, Mars"
        PERSEVERANCE_ID -> "Jezero Crater, Mars"
        INSIGHT_ID      -> "Elysium Planitia, Mars"
        VIKING_1_ID     -> "Chryse Planitia, Mars"
        VIKING_2_ID     -> "Utopia Planitia, Mars"
        INGENUITY_ID    -> "Jezero Crater, Mars"
        PHOENIX_ID      -> "Vastitas Borealis, Mars"
        PATHFINDER_ID   -> "Ares Vallis, Mars"
        SOJOURNER_ID    -> "Ares Vallis, Mars"
        else            -> "Mars"
    }

    /** One-sentence mission overview shown below the hero image. */
    fun getMissionDescription(roverId: Long): String = when (roverId) {
        CURIOSITY_ID    -> "Exploring the habitability of ancient Mars and searching for organic molecules in Gale Crater — a 154 km-wide impact crater that once held a lake."
        OPPORTUNITY_ID  -> "Discovered evidence of ancient water on Mars during a record-breaking 15-year roving mission across Meridiani Planum."
        SPIRIT_ID       -> "Explored Gusev Crater and uncovered evidence of past volcanic and hydrothermal activity over a six-year surface mission."
        PERSEVERANCE_ID -> "Hunting for signs of ancient microbial life and caching rock samples in Jezero Crater — a former lake bed that held liquid water billions of years ago."
        INSIGHT_ID      -> "Studying the deep interior structure of Mars using seismic instruments and a burrowing heat probe at Elysium Planitia."
        VIKING_1_ID     -> "Returned the first photograph ever taken from the surface of Mars and went on to image Chryse Planitia for over six years — still the longest surface mission of the 20th century."
        VIKING_2_ID     -> "Photographed frost, dust storms and drifting soil across the northern plains of Utopia Planitia while searching alongside Viking 1 for signs of life."
        INGENUITY_ID    -> "A 1.8 kg technology demonstration that was meant to fly five times and flew 72, scouting ahead of Perseverance across Jezero Crater until a damaged rotor blade ended the mission in January 2024."
        PHOENIX_ID      -> "Landed farther north than any mission before it, on the arctic plains of Vastitas Borealis, and dug with its robotic arm to confirm water ice just beneath the surface and find perchlorate in the soil."
        PATHFINDER_ID   -> "Bounced to a stop on airbags in Ares Vallis on July 4, 1997, set the first Mars rover loose, and photographed the rocky plain around it for nearly three months."
        SOJOURNER_ID    -> "The first rover on Mars: a six-wheeled, 10.6 kg explorer built to last a week that worked for 83 days, studying the rocks around the Pathfinder lander up close."
        else            -> ""
    }

    private val curiosityCameras = listOf(
        CameraSpec(
            name = "FHAZ",
            fullName = "Front Hazard Avoidance Camera",
            description = "Mounted on the rover's lower front, detects hazards in the path ahead"
        ),
        CameraSpec(
            name = "RHAZ",
            fullName = "Rear Hazard Avoidance Camera",
            description = "Mounted on the rover's lower rear, monitors the area behind the rover"
        ),
        CameraSpec(
            name = "MAST",
            fullName = "Mast Camera",
            description = "High-resolution color imaging system mounted on the mast"
        ),
        CameraSpec(
            name = "CHEMCAM",
            fullName = "Chemistry and Camera Complex",
            description = "Fires laser pulses to vaporize rock samples and analyze their composition"
        ),
        CameraSpec(
            name = "MAHLI",
            fullName = "Mars Hand Lens Imager",
            description = "Close-up camera on the robotic arm for detailed rock and soil imaging"
        ),
        CameraSpec(
            name = "MARDI",
            fullName = "Mars Descent Imager",
            description = "Captured images during descent and landing"
        ),
        CameraSpec(
            name = "NAVCAM",
            fullName = "Navigation Camera",
            description = "Stereo cameras for 3D terrain mapping and navigation planning"
        )
    )

    private val opportunityCameras = listOf(
        CameraSpec(
            name = "FHAZ",
            fullName = "Front Hazard Avoidance Camera",
            description = "Black and white cameras for obstacle detection"
        ),
        CameraSpec(
            name = "RHAZ",
            fullName = "Rear Hazard Avoidance Camera",
            description = "Monitors the terrain behind the rover"
        ),
        CameraSpec(
            name = "NAVCAM",
            fullName = "Navigation Camera",
            description = "Stereo pair of cameras for navigation and panoramic imaging"
        ),
        CameraSpec(
            name = "PANCAM",
            fullName = "Panoramic Camera",
            description = "High-resolution color cameras mounted on the mast"
        ),
        CameraSpec(
            name = "MINITES",
            fullName = "Miniature Thermal Emission Spectrometer",
            description = "Identifies minerals in rocks and soils from a distance"
        )
    )

    private val spiritCameras = listOf(
        CameraSpec(
            name = "FHAZ",
            fullName = "Front Hazard Avoidance Camera",
            description = "Black and white cameras for obstacle detection"
        ),
        CameraSpec(
            name = "RHAZ",
            fullName = "Rear Hazard Avoidance Camera",
            description = "Monitors the terrain behind the rover"
        ),
        CameraSpec(
            name = "NAVCAM",
            fullName = "Navigation Camera",
            description = "Stereo pair of cameras for navigation and panoramic imaging"
        ),
        CameraSpec(
            name = "PANCAM",
            fullName = "Panoramic Camera",
            description = "High-resolution color cameras mounted on the mast"
        ),
        CameraSpec(
            name = "MINITES",
            fullName = "Miniature Thermal Emission Spectrometer",
            description = "Identifies minerals in rocks and soils from a distance"
        )
    )

    // fullName values are prefixes of the instrument identifiers the NASA Mars 2020 API
    // returns in the "instrument" field (e.g. "FRONT_HAZCAM_LEFT_A", "NAVCAM_LEFT").
    // filterByCameras uses startsWith matching against these prefixes.
    private val perseveranceCameras = listOf(
        CameraSpec(
            name = "FHAZ",
            fullName = "FRONT_HAZCAM",
            description = "Mounted on the rover's lower front, detects hazards in the path ahead"
        ),
        CameraSpec(
            name = "RHAZ",
            fullName = "REAR_HAZCAM",
            description = "Mounted on the rover's lower rear, monitors the area behind the rover"
        ),
        CameraSpec(
            name = "NAVCAM",
            fullName = "NAVCAM",
            description = "Stereo cameras for 3D terrain mapping and navigation planning"
        ),
        CameraSpec(
            name = "MCZ",
            fullName = "MCZ",
            description = "Zoomable stereo color camera system on the mast"
        ),
        CameraSpec(
            name = "SHERLOC",
            fullName = "SHERLOC",
            description = "Arm-mounted close-up imager for rock and soil imaging"
        ),
        CameraSpec(
            name = "SUPERCAM",
            fullName = "SUPERCAM",
            description = "Remote sensing instrument with camera, laser, and spectrometers"
        ),
        CameraSpec(
            name = "SKYCAM",
            fullName = "SKYCAM",
            description = "Sky-facing camera for atmospheric imaging"
        ),
    )

    private val insightCameras = listOf(
        CameraSpec(
            name = "ICC",
            fullName = "Instrument Context Camera",
            description = "Mounted on the robotic arm, provides images of instruments and workspace"
        ),
        CameraSpec(
            name = "IDC",
            fullName = "Instrument Deployment Camera",
            description = "Wide-angle camera on the robotic arm for deployment monitoring"
        )
    )

    /**
     * Both Viking landers carried the same pair. These are facsimile cameras, not framing cameras:
     * a nodding mirror scanned the scene one vertical line at a time, so a full panorama took
     * minutes and a moving subject smears across it.
     */
    private val vikingCameras = listOf(
        CameraSpec(
            name = "VLC1",
            fullName = "Viking Lander Camera 1",
            description = "Left-hand facsimile camera, mounted toward the surface sampler's reach"
        ),
        CameraSpec(
            name = "VLC2",
            fullName = "Viking Lander Camera 2",
            description = "Right-hand facsimile camera; took the first image from the Martian surface"
        )
    )

    /**
     * Ingenuity's two cameras. As with [perseveranceCameras], fullName is the raw instrument
     * identifier the Mars 2020 feed reports, because filterByCameras matches on that prefix.
     * The helicopter carried nothing else: every frame in the archive is one of these two.
     */
    private val ingenuityCameras = listOf(
        CameraSpec(
            name = "NAVCAM",
            fullName = "HELI_NAV",
            description = "Downward-looking black-and-white camera in the fuselage; tracked the ground during every flight"
        ),
        CameraSpec(
            name = "RTE",
            fullName = "HELI_RTE",
            description = "13-megapixel color camera angled at the horizon — the source of Ingenuity's much smaller color archive"
        )
    )

    /**
     * The two cameras whose frames the app shows. Phoenix also carried an optical microscope; its
     * frames are left out of the catalogue (see `scripts/generate-phoenix-catalog.mjs`).
     */
    private val phoenixCameras = listOf(
        CameraSpec(
            name = "SSI",
            fullName = "Surface Stereo Imager",
            description = "Stereo camera on the lander's mast with a 12-position filter wheel for each eye; shot the panoramas of the landing site"
        ),
        CameraSpec(
            name = "RAC",
            fullName = "Robotic Arm Camera",
            description = "Mounted on the robotic arm; watched the scoop dig trenches and imaged the soil it collected"
        )
    )

    private val pathfinderCameras = listOf(
        CameraSpec(
            name = "IMP",
            fullName = "Imager for Mars Pathfinder",
            description = "Stereo camera on a pop-up mast with a 12-position filter wheel for each eye; shot the panoramas of the landing site and watched Sojourner drive"
        )
    )

    private val sojournerCameras = listOf(
        CameraSpec(
            name = "LEFT",
            fullName = "Front Left Camera",
            description = "Black-and-white camera, one half of the stereo pair used to spot hazards and plan drives"
        ),
        CameraSpec(
            name = "RIGHT",
            fullName = "Front Right Camera",
            description = "Black-and-white camera, the other half of the front stereo pair"
        ),
        CameraSpec(
            name = "REAR",
            fullName = "Rear Color Camera",
            description = "Sojourner's only color camera; its sensor saw green, red and infrared"
        )
    )
}
