package com.sirelon.marsroverphotos.presentation.ui

import coil3.EventListener
import coil3.Extras
import coil3.decode.DataSource
import coil3.getExtra
import coil3.network.HttpException
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.sirelon.marsroverphotos.platform.ERROR_CONNECTION
import com.sirelon.marsroverphotos.platform.ERROR_OFFLINE
import com.sirelon.marsroverphotos.platform.ERROR_TIMEOUT
import com.sirelon.marsroverphotos.platform.Tracker
import com.sirelon.marsroverphotos.platform.platformNetworkErrorType
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.http.Url
import kotlinx.io.IOException

/**
 * Reports photos the user was meant to see and did not, as `photo_load_failed`.
 *
 * Installed on the image loader, it looks only at requests marked with [missionPhoto]. A photo that
 * has more URLs to try has not failed yet, a request cancelled by scrolling never gets here, and a
 * device with no connection says nothing about a mission, so none of these is reported.
 *
 * One dead host fails every photo on it, so a mission, host and error type are reported at most
 * twice per app process: at the first failed photo, and at the [MANY_FAILURES]th. The second event
 * separates a mission that has gone blank (`photos_loaded` = 0) from a single broken file.
 *
 * Not thread-safe: Coil calls it on the main thread for the requests the UI makes.
 */
internal class PhotoLoadReporter(private val tracker: Tracker) : EventListener() {
    private data class Source(val roverId: Long, val host: String)

    private val loadedUrls = mutableMapOf<Source, MutableSet<String>>()
    private val failedUrls = mutableMapOf<Pair<Source, String>, MutableSet<String>>()

    override fun onSuccess(request: ImageRequest, result: SuccessResult) {
        val photo = request.getExtra(MissionPhotoKey) ?: return
        // A cached photo shows even when the host is down, so only a download counts as loaded.
        if (result.dataSource == DataSource.NETWORK) onLoaded(photo.roverId, request.data.toString())
    }

    override fun onError(request: ImageRequest, result: ErrorResult) {
        val photo = request.getExtra(MissionPhotoKey) ?: return
        if (photo.isLastUrl) onFailed(photo.roverId, request.data.toString(), result.throwable)
    }

    fun onLoaded(roverId: Long, url: String) {
        loadedUrls.getOrPut(Source(roverId, hostOf(url))) { mutableSetOf() } += url
    }

    fun onFailed(roverId: Long, url: String, error: Throwable) {
        val errorType = error.photoErrorType()
        if (errorType == ERROR_OFFLINE) return
        val source = Source(roverId, hostOf(url))
        // A set, so a photo that fails again when it scrolls back is still one photo.
        val failed = failedUrls.getOrPut(source to errorType) { mutableSetOf() }
        if (!failed.add(url)) return
        if (failed.size != 1 && failed.size != MANY_FAILURES) return
        tracker.trackPhotoLoadFailed(
            roverId = roverId,
            host = source.host,
            errorType = errorType,
            reason = error.message.orEmpty(),
            photosFailed = failed.size,
            photosLoaded = loadedUrls[source]?.size ?: 0,
        )
    }

    private fun hostOf(url: String): String = runCatching { Url(url).host }.getOrDefault("")
}

/**
 * Marks a request as a photo of the mission [roverId], for [PhotoLoadReporter]. [isLastUrl] is
 * false while a failure would only move on to the photo's next URL, and for a prefetch, whose photo
 * is requested again once it is on screen.
 */
internal fun ImageRequest.Builder.missionPhoto(roverId: Long, isLastUrl: Boolean): ImageRequest.Builder =
    apply { extras[MissionPhotoKey] = MissionPhoto(roverId, isLastUrl) }

private data class MissionPhoto(val roverId: Long, val isLastUrl: Boolean)

private val MissionPhotoKey = Extras.Key<MissionPhoto?>(default = null)

/** What went wrong, as a stable analytics value: `tls`, `dns`, `http_403`, …, or `other`. */
internal fun Throwable.photoErrorType(): String {
    val chain = generateSequence(this) { it.cause }.take(MAX_CAUSES).toList()
    return chain.firstNotNullOfOrNull { it.knownErrorType() }
        ?: if (chain.any { it is IOException }) ERROR_CONNECTION else "other"
}

private fun Throwable.knownErrorType(): String? = when (this) {
    // With no connection Coil asks for a cached copy only, and OkHttp answers 504 by itself. No
    // server wrote that answer, so it has no headers.
    is HttpException if response.code == 504 && response.headers.asMap().isEmpty() -> ERROR_OFFLINE
    is HttpException -> "http_${response.code}"
    is HttpRequestTimeoutException, is ConnectTimeoutException, is SocketTimeoutException -> ERROR_TIMEOUT
    else -> platformNetworkErrorType()
}

internal const val MANY_FAILURES = 5

/** Stops at a cause chain that loops. */
private const val MAX_CAUSES = 10
