package com.sirelon.marsroverphotos.presentation.ui

import coil3.network.HttpException
import coil3.network.NetworkHeaders
import coil3.network.NetworkResponse
import com.sirelon.marsroverphotos.data.database.entities.MarsImage
import com.sirelon.marsroverphotos.platform.Tracker
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals

private const val VIKING = 8L
private const val PHOENIX = 11L

class PhotoLoadReporterTest {
    private val tracker = PhotoFailureTracker()
    private val reporter = PhotoLoadReporter(tracker)

    private fun fail(photo: Int, roverId: Long = VIKING, error: Throwable = http(403)) =
        reporter.onFailed(roverId, "https://planetarydata.jpl.nasa.gov/$photo.jpg", error)

    @Test
    fun blankMissionIsReportedAtTheFirstAndTheFifthPhotoOnly() {
        repeat(200) { fail(photo = it) }

        assertEquals(listOf(1 to 0, MANY_FAILURES to 0), tracker.counts())
        assertEquals("planetarydata.jpl.nasa.gov", tracker.events.first().host)
        assertEquals("http_403", tracker.events.first().errorType)
    }

    @Test
    fun samePhotoFailingAgainIsOneFailure() {
        repeat(20) { fail(photo = 1) }

        assertEquals(listOf(1 to 0), tracker.counts())
    }

    @Test
    fun loadedPhotosOfTheSameMissionAreCounted() {
        repeat(3) { reporter.onLoaded(VIKING, "https://planetarydata.jpl.nasa.gov/ok$it.jpg") }
        reporter.onLoaded(PHOENIX, "https://planetarydata.jpl.nasa.gov/other.jpg")
        fail(photo = 1)

        assertEquals(listOf(1 to 3), tracker.counts())
    }

    @Test
    fun eachMissionAndErrorTypeIsReportedOnItsOwn() {
        fail(photo = 1)
        fail(photo = 2, roverId = PHOENIX)
        fail(photo = 3, error = http(500))

        assertEquals(
            listOf(VIKING to "http_403", PHOENIX to "http_403", VIKING to "http_500"),
            tracker.events.map { it.roverId to it.errorType },
        )
    }

    @Test
    fun deviceWithNoConnectionIsNotReported() {
        repeat(20) { fail(photo = it, error = http(504, headers = NetworkHeaders.EMPTY)) }

        assertEquals(emptyList(), tracker.events)
    }

    @Test
    fun errorTypeIsFoundInTheCauseChain() {
        assertEquals("http_504", http(504).photoErrorType())
        assertEquals("http_404", IllegalStateException(http(404)).photoErrorType())
        assertEquals("connection", IOException("reset").photoErrorType())
        assertEquals("other", IllegalStateException("not an image").photoErrorType())
    }

    private fun http(
        code: Int,
        headers: NetworkHeaders = NetworkHeaders.Builder().set("server", "nginx").build(),
    ) = HttpException(NetworkResponse(code = code, headers = headers))
}

private class PhotoFailureTracker : Tracker {
    class Event(val roverId: Long, val host: String, val errorType: String, val failed: Int, val loaded: Int)

    val events = mutableListOf<Event>()

    fun counts() = events.map { it.failed to it.loaded }

    override fun trackPhotoLoadFailed(
        roverId: Long,
        host: String,
        errorType: String,
        reason: String,
        photosFailed: Int,
        photosLoaded: Int,
    ) {
        events += Event(roverId, host, errorType, photosFailed, photosLoaded)
    }

    override fun trackClick(event: String) = Unit
    override fun trackEvent(event: String, params: Map<String, String>) = Unit
    override fun trackScreen(screenName: String, params: Map<String, String>) = Unit
    override fun trackFeedError(screen: String, error: Throwable, params: Map<String, String>) = Unit
    override fun trackFeedEmpty(screen: String, params: Map<String, String>) = Unit
    override fun trackFeedLoaded(rover: String, loadMs: Long) = Unit
    override fun trackAdImpression(
        adSource: String,
        adFormat: String,
        adUnitName: String,
        value: Double,
        currencyCode: String,
        precision: String,
    ) = Unit
    override fun trackFavorite(photo: MarsImage, from: String, fav: Boolean) = Unit
    override fun trackSeen(photo: MarsImage) = Unit
    override fun trackScale(photo: MarsImage) = Unit
    override fun trackSave(photo: MarsImage) = Unit
    override fun trackShare(photo: MarsImage, packageName: String?) = Unit
}
