package com.sirelon.marsroverphotos.platform

import com.sirelon.marsroverphotos.data.database.entities.MarsImage
import com.sirelon.marsroverphotos.utils.Logger

class DesktopTracker : Tracker {
    override fun trackClick(event: String) { Logger.d("Tracker") { "trackClick: $event" } }
    override fun trackEvent(event: String, params: Map<String, String>) { Logger.d("Tracker") { "trackEvent: $event $params" } }
    override fun trackScreen(screenName: String, params: Map<String, String>) { Logger.d("Tracker") { "trackScreen: $screenName $params" } }
    override fun trackFeedError(screen: String, error: Throwable, params: Map<String, String>) { Logger.d("Tracker") { "trackFeedError: $screen ${error::class.simpleName} $params" } }
    override fun trackFeedEmpty(screen: String, params: Map<String, String>) { Logger.d("Tracker") { "trackFeedEmpty: $screen $params" } }
    override fun trackFeedLoaded(rover: String, loadMs: Long) { Logger.d("Tracker") { "trackFeedLoaded: rover=$rover load_ms=$loadMs" } }
    override fun trackPhotoLoadFailed(roverId: Long, host: String, errorType: String, reason: String, photosFailed: Int, photosLoaded: Int) { Logger.d("Tracker") { "trackPhotoLoadFailed: rover_id=$roverId host=$host error_type=$errorType failed=$photosFailed loaded=$photosLoaded reason=$reason" } }
    override fun trackAdImpression(adSource: String, adFormat: String, adUnitName: String, value: Double, currencyCode: String, precision: String) { Logger.d("Tracker") { "trackAdImpression: $adFormat $value $currencyCode ($precision) from $adSource" } }
    override fun trackFavorite(photo: MarsImage, from: String, fav: Boolean) { Logger.d("Tracker") { "trackFavorite: ${photo.id} fav=$fav from=$from" } }
    override fun trackSeen(photo: MarsImage) { Logger.d("Tracker") { "trackSeen: ${photo.id}" } }
    override fun trackScale(photo: MarsImage) { Logger.d("Tracker") { "trackScale: ${photo.id}" } }
    override fun trackSave(photo: MarsImage) { Logger.d("Tracker") { "trackSave: ${photo.id}" } }
    override fun trackShare(photo: MarsImage, packageName: String?) { Logger.d("Tracker") { "trackShare: ${photo.id}" } }
}
