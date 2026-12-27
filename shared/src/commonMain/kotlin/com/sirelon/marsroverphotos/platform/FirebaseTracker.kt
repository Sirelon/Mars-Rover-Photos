package com.sirelon.marsroverphotos.platform

import com.sirelon.marsroverphotos.data.database.entities.MarsImage

/**
 * Tracker implementation backed by FirebaseAnalytics.
 * Shared by Android and iOS — platform differences are handled inside FirebaseAnalytics itself.
 *
 * Event names are snake_case. Seven names are PascalCase and frozen: `PhotoSeen`, `Scale`,
 * `SavePhoto`, `SharePhoto`, `FavoritePhoto`, `UnFavoritePhoto`, and the click `UkraineBanner_Root`
 * (`AppNavigation`). Every released version sends them under these names and the app-health
 * funnels read them, so a rename would split the history. Leave them; name new events snake_case.
 */
class FirebaseTracker(private val analytics: FirebaseAnalytics) : Tracker {

    override fun trackClick(event: String) {
        analytics.logEvent(event, emptyMap())
    }

    override fun trackEvent(event: String, params: Map<String, String>) {
        analytics.logEvent(event, params)
    }

    override fun trackScreen(screenName: String, params: Map<String, String>) {
        // GA4 rewrites screen_name/screen_class into firebase_screen/firebase_screen_class in the
        // BigQuery export. screen_class is sent too so the "Screen class" report stops collapsing
        // every Compose destination into the host Activity.
        analytics.logEvent(
            "screen_view",
            params + mapOf("screen_name" to screenName, "screen_class" to screenName),
        )
    }

    /** (screen, rover_id, error_type) of every feed_error sent by this process. */
    private val reportedFeedErrors = mutableSetOf<Triple<String, String?, String>>()

    override fun trackFeedError(screen: String, error: Throwable, params: Map<String, String>) {
        val errorType = error::class.simpleName ?: "Unknown"
        // Once per process session: a retry that fails the same way is the same failure, so
        // feed_error counts distinct failures, not retry taps.
        if (!reportedFeedErrors.add(Triple(screen, params["rover_id"], errorType))) return
        analytics.logEvent(
            "feed_error",
            params + buildMap {
                put("screen", screen)
                put("error_type", errorType)
                // GA4 truncates string params at 100 chars. The head of the message carries the
                // status code / host that identifies which backend broke; the tail does not.
                error.message?.takeIf { it.isNotBlank() }?.let { put("reason", it.take(100)) }
            },
        )
    }

    override fun trackFeedEmpty(screen: String, params: Map<String, String>) {
        analytics.logEvent("feed_empty", params + mapOf("screen" to screen))
    }

    override fun trackFeedLoaded(rover: String, loadMs: Long) {
        analytics.logEvent(
            "feed_loaded",
            mapOf(
                "rover" to rover,
                // Numeric, like trackAdImpression's value: GA4 can only average load_ms this way.
                "load_ms" to loadMs,
            ),
        )
    }

    override fun trackPhotoLoadFailed(
        roverId: Long,
        host: String,
        errorType: String,
        reason: String,
        photosFailed: Int,
        photosLoaded: Int,
    ) {
        analytics.logEvent(
            "photo_load_failed",
            mapOf(
                // A string, like the rover_id every other event carries.
                "rover_id" to roverId.toString(),
                "host" to host,
                "error_type" to errorType,
                // GA4 truncates string params at 100 chars.
                "reason" to reason.take(100),
                "photos_failed" to photosFailed,
                "photos_loaded" to photosLoaded,
            ),
        )
    }

    override fun trackAdImpression(
        adSource: String,
        adFormat: String,
        adUnitName: String,
        value: Double,
        currencyCode: String,
        precision: String,
    ) {
        analytics.logEvent(
            "ad_impression",
            mapOf(
                "ad_platform" to "AdMob",
                "ad_source" to adSource,
                "ad_format" to adFormat,
                "ad_unit_name" to adUnitName,
                "currency" to currencyCode,
                // Numeric, and paired with currency: that is what makes GA4 read it as revenue.
                "value" to value,
                // An average-eCPM estimate and a real auction price both arrive here, and only the
                // latter is worth optimising a placement against.
                "precision" to precision,
            ),
        )
    }

    override fun trackFavorite(photo: MarsImage, from: String, fav: Boolean) {
        val event = if (fav) "FavoritePhoto" else "UnFavoritePhoto"
        analytics.logEvent(event, mapOf("screen" to from, "photo_id" to photo.id))
    }

    override fun trackSeen(photo: MarsImage) {
        analytics.logEvent("PhotoSeen", mapOf("photo_id" to photo.id))
    }

    override fun trackScale(photo: MarsImage) {
        analytics.logEvent("Scale", mapOf("photo_id" to photo.id))
    }

    override fun trackSave(photo: MarsImage) {
        analytics.logEvent("SavePhoto", mapOf("photo_id" to photo.id))
    }

    override fun trackShare(photo: MarsImage, packageName: String?) {
        analytics.logEvent(
            "SharePhoto",
            buildMap {
                put("photo_id", photo.id)
                if (packageName != null) put("package_name", packageName)
            },
        )
    }
}
