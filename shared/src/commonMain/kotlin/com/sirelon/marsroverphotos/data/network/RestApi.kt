package com.sirelon.marsroverphotos.data.network

import com.sirelon.marsroverphotos.data.database.entities.MarsImage
import com.sirelon.marsroverphotos.data.network.models.NasaImagesSearchResponse
import com.sirelon.marsroverphotos.domain.models.CURIOSITY_ID
import com.sirelon.marsroverphotos.domain.models.DayPhotos
import com.sirelon.marsroverphotos.domain.models.INGENUITY_ID
import com.sirelon.marsroverphotos.domain.models.INSIGHT_ID
import com.sirelon.marsroverphotos.domain.models.PERSEVERANCE_ID
import com.sirelon.marsroverphotos.domain.models.PhotosQueryRequest
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.get
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.datetime.LocalDate
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlin.random.Random

/** Pages of Ingenuity's closed archive: 14,553 images at the feed's cap of 100 per page. */
private const val INGENUITY_FEED_PAGES = 146

/** Newest feed items scanned for an active rover's cover candidates, before camera filtering. */
private const val COVER_SCAN_SIZE = 50

/**
 * @author romanishin
 * @since 31.10.16 on 15:28
 * Main REST API facade for fetching Mars rover photos and data.
 */
class RestApi {

    private val _perseveranceTotalImages = MutableStateFlow<Long?>(null)

    /**
     * Mission-wide Perseverance photo count.
     *
     * Only fed by UNFILTERED requests. The raw-image feeds return `total_images`/`total` for the
     * *current query*, so a sol- or camera-filtered request reports that slice's count — publishing
     * it here would overwrite the rover's mission total with a per-sol number and make the
     * "Total Photos" stat flip on every page load (SIR-80).
     */
    val perseveranceTotalImages = _perseveranceTotalImages.filterNotNull().distinctUntilChanged()

    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        isLenient = true
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    private val ktor = createAppHttpClient {
        // default validation to throw exceptions for non-2xx responses
        expectSuccess = true

        // set default request parameters
        defaultRequest {
            // add base url for all request
            url("https://api.nasa.gov")
        }

        install(ContentNegotiation) {
            json(json)
        }

        install(HttpTimeout) {
            val timeout = 120_000L // 2 minutes in milliseconds
            connectTimeoutMillis = timeout
            requestTimeoutMillis = timeout
            socketTimeoutMillis = timeout
        }
    }

    private val nasaApi: NasaApi = NasaApi(ktor)

    /**
     * Fetch rover photos from NASA API for a specific query.
     *
     * @param query The photos query request containing rover ID, sol, and camera
     * @return List of Mars images for the specified query
     * @throws IllegalArgumentException if the rover ID has no raw-image endpoint here.
     *         Supported rover IDs: PERSEVERANCE_ID, INGENUITY_ID, INSIGHT_ID, CURIOSITY_ID.
     *         Spirit and Opportunity are served by [searchImages], and the missions with a bundled
     *         catalogue by classes such as `VikingCatalog`; all are routed before this call in `PhotosRepositoryImpl`.
     */
    suspend fun getRoversPhotos(query: PhotosQueryRequest): List<MarsImage> {
        // We should call another api if rover is insight or perseverance
        val sol = query.sol
        return when (query.roverId) {
            PERSEVERANCE_ID -> {
                loadSolFeed(query, category = "mars2020")
            }

            INGENUITY_ID -> {
                loadSolFeed(query, category = "ingenuity")
            }

            INSIGHT_ID -> {
                // `response.total` is the count for THIS sol only — not the mission total.
                nasaApi.getRawImages("insight", from = "$sol:sol", to = "$sol:sol")
                    .list.mapToUi(query.roverId)
            }

            CURIOSITY_ID -> {
                nasaApi.getRawImages("msl", from = "$sol:sol", to = "$sol:sol")
                    .list.mapToUiMsl(query.roverId)
            }

            else -> throw IllegalArgumentException("Unsupported rover id: ${query.roverId}")
        }
    }

    /**
     * One sol of the Mars 2020 raw-image feed, for whichever mission [category] selects
     * (`mars2020` or `ingenuity`). Both share the feed, the record shape and the mapper.
     */
    private suspend fun loadSolFeed(
        query: PhotosQueryRequest,
        category: String,
    ): List<MarsImage> {
        // `response.totalImages` counts only the photos matching this sol/camera query, so it is
        // deliberately NOT published to [perseveranceTotalImages].
        val response = nasaApi.getPerseveranceRawImages(
            sol = "${query.sol}:sol:in",
            category = category,
        )
        return response.photos.preveranceToUI(query.roverId)
    }

    /**
     * A random page of Ingenuity frames, for the widget and the Dig deck.
     *
     * Ingenuity's campaign closed in 2024, so there is no "latest" to track — a latest-photo
     * widget would show one frozen image forever. Like the Viking landers, it draws from the
     * whole archive instead: 14,553 images at the feed's hard cap of 100 per page means pages
     * 0..145 carry data.
     *
     * Deliberately does not go through [getPerseveranceLatestPhotos] and never writes to
     * [_perseveranceTotalImages]: this response's `total_images` is Ingenuity's 14,553, and
     * publishing it there would overwrite Perseverance's "Total Photos" stat (SIR-80).
     */
    suspend fun getIngenuityRandomPhoto(): List<MarsImage> {
        val response = nasaApi.getPerseveranceRawImages(
            category = "ingenuity",
            page = Random.nextInt(0, INGENUITY_FEED_PAGES),
        )
        return response.photos.preveranceToUI(INGENUITY_ID)
    }

    /**
     * The full frames one dense raw-feed mission (Perseverance, InSight, Curiosity) took on [sol],
     * thumbnails excluded; empty for any other rover id or a sol without photos. For the Dig
     * deck, which shows each photo large. Ingenuity is too sparse for a random sol to hit often;
     * [getIngenuityRandomPhoto] serves it instead.
     *
     * A sol filter keeps this fast: the Mars 2020 feed answers a deep `page` with the full-frame
     * filter in about 15 seconds, and a sol-filtered request in well under one (measured
     * 2026-11-28). Never writes to [_perseveranceTotalImages]: the count is this sol's (SIR-80).
     */
    suspend fun getFullFramesForSol(roverId: Long, sol: Long): List<MarsImage> = when (roverId) {
        PERSEVERANCE_ID -> nasaApi.getPerseveranceRawImages(sol = "$sol:sol:in", fullFramesOnly = true)
            .photos.preveranceToUI(roverId)

        INSIGHT_ID -> nasaApi.getRawImages("insight", from = "$sol:sol", to = "$sol:sol", fullFramesOnly = true)
            .list.mapToUi(roverId)

        CURIOSITY_ID -> nasaApi.getRawImages("msl", from = "$sol:sol", to = "$sol:sol", fullFramesOnly = true)
            .list.mapToUiMsl(roverId)

        else -> emptyList()
    }

    /**
     * First sol at or after [fromSol] holding an Ingenuity photo, or null when the lookup fails
     * or there is none. Used to pick an opening anchor on Ingenuity's sparse feed.
     */
    suspend fun getIngenuityNearestSolAtOrAfter(fromSol: Long): Long? =
        nasaApi.getIngenuityNearestSolAtOrAfter(fromSol)

    /**
     * The newest full frames of a raw-feed mission (Perseverance, Ingenuity, InSight, Curiosity),
     * newest first; empty for any other rover id. Thumbnails are excluded.
     *
     * The active rovers return several candidates from their main color cameras, because their
     * newest frame is often unusable as a cover: partly downlinked, or a grey raw frame. The
     * caller picks one. Perseverance: Mastcam-Z only (its API has no camera filter, so the list
     * is filtered here). Curiosity: Mastcam, without the raw Bayer frames (file name `…C00_…`),
     * which are greyscale. The closed missions (Ingenuity, InSight) return their final photo.
     *
     * Never writes to [_perseveranceTotalImages]: the Ingenuity response counts Ingenuity's
     * images (SIR-80).
     */
    suspend fun getLatestFullFrames(roverId: Long): List<MarsImage> = when (roverId) {
        PERSEVERANCE_ID -> nasaApi.getPerseveranceRawImages(count = COVER_SCAN_SIZE, fullFramesOnly = true)
            .photos.preveranceToUI(roverId)
            .filter { it.camera?.fullName?.startsWith("MCZ_") == true }

        INGENUITY_ID -> nasaApi.getPerseveranceRawImages(count = 1, category = "ingenuity", fullFramesOnly = true)
            .photos.preveranceToUI(roverId)

        INSIGHT_ID -> nasaApi.getRawImages("insight", perPage = 1, fullFramesOnly = true)
            .list.mapToUi(roverId)

        CURIOSITY_ID -> nasaApi.getRawImages(
            "msl",
            perPage = COVER_SCAN_SIZE,
            fullFramesOnly = true,
            instruments = listOf("MAST_LEFT", "MAST_RIGHT"),
        ).list.mapToUiMsl(roverId).filterNot { "C00_" in it.imageUrl.substringAfterLast('/') }

        else -> emptyList()
    }

    /**
     * Full frames a raw-feed mission took on [date] (UTC): one page (at most 100, newest sol
     * first) and the date's total. Every raw feed filters by `date_taken` server-side, so no sol
     * estimate is involved. Never writes to [_perseveranceTotalImages]: this total counts one date.
     *
     * @throws IllegalArgumentException for a rover with no raw-image feed.
     */
    suspend fun getPhotosTakenOn(roverId: Long, date: LocalDate): DayPhotos = when (roverId) {
        PERSEVERANCE_ID -> mars2020TakenOn("mars2020", roverId, date)
        INGENUITY_ID -> mars2020TakenOn("ingenuity", roverId, date)
        INSIGHT_ID -> nasaApi.getRawImages(
            "insight",
            from = date.takenFromCondition(),
            to = date.takenBeforeCondition(),
            fullFramesOnly = true,
        ).let { DayPhotos(it.list.mapToUi(roverId), it.total?.toInt() ?: it.list.size) }
        CURIOSITY_ID -> nasaApi.getRawImages(
            "msl",
            from = date.takenFromCondition(),
            to = date.takenBeforeCondition(),
            fullFramesOnly = true,
        ).let { DayPhotos(it.list.mapToUiMsl(roverId), it.total?.toInt() ?: it.list.size) }
        else -> throw IllegalArgumentException("No raw-image feed for rover id: $roverId")
    }

    private suspend fun mars2020TakenOn(category: String, roverId: Long, date: LocalDate): DayPhotos {
        val response = nasaApi.getMars2020RawImagesTakenOn(category, date)
        val images = response.photos.preveranceToUI(roverId)
        return DayPhotos(images, response.totalResults?.toInt() ?: images.size)
    }

    /** Raw bytes at [url], for the cover check that has to look at a frame's pixels. */
    suspend fun downloadBytes(url: String): ByteArray = ktor.get(url).body()

    suspend fun getInsightLatestPhotos(): List<MarsImage> {
        return nasaApi.getRawImages("insight").list.mapToUi(INSIGHT_ID)
    }

    suspend fun getCuriosityLatestPhotos(): List<MarsImage> {
        return nasaApi.getRawImages("msl").list.mapToUiMsl(CURIOSITY_ID)
    }

    /** Returns the latest Curiosity sol from the MSL raw feed (feed is ordered newest-first). */
    suspend fun getCuriosityLatestSol(): Long? {
        return nasaApi.getRawImages("msl").list.firstOrNull()?.sol
    }

    /** Fetches one page of images.nasa.gov search results (1-based page index). */
    suspend fun searchImages(
        query: String,
        page: Int,
        pageSize: Int = 100,
        keywords: String? = null,
        yearStart: Int? = null,
    ): NasaImagesSearchResponse = nasaApi.searchImages(query, page, pageSize, keywords, yearStart)

    suspend fun getPerseveranceLatestPhotos(count: Int = 1): List<MarsImage> {
        val response = nasaApi.getPerseveranceRawImages(count = count)
        _perseveranceTotalImages.value = response.totalImages
        return response.photos.preveranceToUI(PERSEVERANCE_ID)
    }
}
