package com.sirelon.marsroverphotos.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.toBitmap
import com.sirelon.marsroverphotos.data.database.entities.MarsImage
import com.sirelon.marsroverphotos.data.network.RestApi
import com.sirelon.marsroverphotos.data.pathfinder.PathfinderCatalog
import com.sirelon.marsroverphotos.data.phoenix.PhoenixCatalog
import com.sirelon.marsroverphotos.data.viking.VikingCatalog
import com.sirelon.marsroverphotos.data.network.toMarsImages
import com.sirelon.marsroverphotos.data.paging.MER_KEYWORDS
import com.sirelon.marsroverphotos.data.paging.pageQuery
import com.sirelon.marsroverphotos.domain.models.CURIOSITY_ID
import com.sirelon.marsroverphotos.domain.models.INGENUITY_ID
import com.sirelon.marsroverphotos.domain.models.INSIGHT_ID
import com.sirelon.marsroverphotos.domain.models.OPPORTUNITY_ID
import com.sirelon.marsroverphotos.domain.models.PATHFINDER_ID
import com.sirelon.marsroverphotos.domain.models.PERSEVERANCE_ID
import com.sirelon.marsroverphotos.domain.models.PHOENIX_ID
import com.sirelon.marsroverphotos.domain.models.SOJOURNER_ID
import com.sirelon.marsroverphotos.domain.models.SPIRIT_ID
import com.sirelon.marsroverphotos.domain.models.VIKING_1_ID
import com.sirelon.marsroverphotos.domain.models.VIKING_2_ID
import com.sirelon.marsroverphotos.domain.repositories.ImagesRepository
import com.sirelon.marsroverphotos.utils.Logger
import com.sirelon.marsroverphotos.utils.nasaImageSmallFallbackUrls
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

public class MarsPhotoWidgetWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params), KoinComponent {

    private val imagesRepository: ImagesRepository by inject()
    private val api: RestApi by inject()
    private val vikingCatalog: VikingCatalog by inject()
    private val phoenixCatalog: PhoenixCatalog by inject()
    private val pathfinderCatalog: PathfinderCatalog by inject()

    override suspend fun doWork(): Result {
        val glanceManager = GlanceAppWidgetManager(applicationContext)
        val glanceIds = glanceManager.getGlanceIds(MarsPhotoWidget::class.java)
        if (glanceIds.isEmpty()) {
            return Result.success()
        }

        val widgetDir = File(applicationContext.filesDir, "mars_widget")

        var updatedCount = 0
        var hadFailure = false

        glanceIds.forEach { glanceId ->
            val state = getAppWidgetState(applicationContext, PreferencesGlanceStateDefinition, glanceId)
            val roverId = state[MarsPhotoWidgetState.roverIdKey] ?: DefaultRoverId

            val latestPhoto = try {
                fetchLatestPhoto(roverId)
            } catch (error: Exception) {
                hadFailure = true
                Logger.e("MarsPhotoWidgetWorker", error) { "Failed to load latest photo for rover $roverId" }
                null
            }

            if (latestPhoto == null) {
                return@forEach
            }

            val bitmap = loadBitmap(applicationContext, latestPhoto.imageUrl)
            val imagePath = bitmap?.let { saveBitmap(widgetDir, glanceId.hashCode().toString(), it) }

            try {
                imagesRepository.saveImages(listOf(latestPhoto))
                if (imagePath == null) {
                    hadFailure = true
                    return@forEach
                }
                updateAppWidgetState(applicationContext, glanceId) { prefs ->
                    prefs[MarsPhotoWidgetState.roverIdKey] = roverId
                    prefs[MarsPhotoWidgetState.roverNameKey] = roverNameForId(roverId)
                    prefs[MarsPhotoWidgetState.imageIdKey] = latestPhoto.id
                    prefs[MarsPhotoWidgetState.solKey] = latestPhoto.sol
                    prefs[MarsPhotoWidgetState.earthDateKey] = latestPhoto.earthDate
                    prefs[MarsPhotoWidgetState.imagePathKey] = imagePath
                }
                MarsPhotoWidget().update(applicationContext, glanceId)
                updatedCount += 1
            } catch (error: Exception) {
                hadFailure = true
                Logger.e("MarsPhotoWidgetWorker", error) { "Failed to update widget state for rover $roverId" }
            }
        }

        return if (updatedCount == 0 && hadFailure) {
            Result.retry()
        } else {
            Result.success()
        }
    }

    private suspend fun fetchLatestPhoto(roverId: Long): MarsImage? {
        return when (roverId) {
            INSIGHT_ID -> api.getInsightLatestPhotos().firstOrNull()
            PERSEVERANCE_ID -> api.getPerseveranceLatestPhotos().firstOrNull()
            CURIOSITY_ID -> api.getCuriosityLatestPhotos().firstOrNull()
            SPIRIT_ID, OPPORTUNITY_ID ->
                api.searchImages(roverId.pageQuery(), 1, 1, keywords = MER_KEYWORDS)
                    .toMarsImages(roverId = roverId).firstOrNull()
            // The Viking (1980/1982), Pathfinder (1997) and Phoenix (2008) missions are long over,
            // so there is no "latest" to track — the widget shows a different frame from the
            // archive on each refresh instead.
            VIKING_1_ID, VIKING_2_ID -> vikingCatalog.randomPhoto(roverId)
            PHOENIX_ID -> phoenixCatalog.randomPhoto()
            PATHFINDER_ID, SOJOURNER_ID -> pathfinderCatalog.randomPhoto(roverId)
            // Ingenuity stopped flying in 2024, so the same reasoning applies: draw a random
            // frame from the closed archive rather than pinning one final photo forever.
            INGENUITY_ID -> api.getIngenuityRandomPhoto().randomOrNull()
            else -> api.getCuriosityLatestPhotos().firstOrNull()
        }
    }

    private suspend fun loadBitmap(context: Context, url: String): Bitmap? = withContext(Dispatchers.IO) {
        if (url.isBlank()) {
            return@withContext null
        }
        val loader = ImageLoader(context)
        // NASA doesn't generate every size variant for every Spirit/Opportunity asset, so the
        // stored ~small URL can 403 — walk the same small→thumb→orig chain the grid uses (a no-op
        // single-element list for every other rover's non-NASA-Image-Library URL).
        for (candidate in nasaImageSmallFallbackUrls(url)) {
            val request = ImageRequest.Builder(context)
                .data(candidate)
                .size(640)
                .build()
            val bitmap = loader.execute(request).image?.toBitmap()
            if (bitmap != null) return@withContext bitmap
        }
        null
    }

    private fun saveBitmap(directory: File, key: String, bitmap: Bitmap): String? {
        if (!directory.exists() && !directory.mkdirs()) {
            return null
        }
        val file = File(directory, "mars_photo_widget_$key.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 90, out)
        }
        return file.absolutePath
    }

    companion object {
        private const val UniqueWorkName = "mars_photo_widget_daily"
        private const val UniqueImmediateWork = "mars_photo_widget_now"

        fun enqueuePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<MarsPhotoWidgetWorker>(1, TimeUnit.DAYS)
                .setConstraints(constraints)
                .build()

            enqueueSafely(context, "periodic") { workManager ->
                workManager.enqueueUniquePeriodicWork(
                    UniqueWorkName,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    request
                )
            }
        }

        /** Stops the daily refresh; called when the last widget is removed. */
        fun cancelPeriodic(context: Context) {
            enqueueSafely(context, "cancel") { workManager ->
                workManager.cancelUniqueWork(UniqueWorkName)
            }
        }

        fun enqueueOnce(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<MarsPhotoWidgetWorker>()
                .setConstraints(constraints)
                .build()

            enqueueSafely(context, "immediate") { workManager ->
                workManager.enqueueUniqueWork(
                    UniqueImmediateWork,
                    ExistingWorkPolicy.REPLACE,
                    request
                )
            }
        }

        /**
         * Catches [Throwable], not [Exception], on purpose. Building WorkManager reschedules
         * persisted jobs, and on devices whose framework is missing `JobScheduler#forNamespace`
         * despite reporting API 34+ that step throws [NoSuchMethodError] — a [LinkageError], which
         * an `Exception` catch would let through. A widget that stops refreshing itself is a far
         * better outcome than taking the app down with it.
         */
        private inline fun enqueueSafely(
            context: Context,
            label: String,
            enqueue: (WorkManager) -> Unit,
        ) {
            try {
                enqueue(WorkManager.getInstance(context))
            } catch (error: Throwable) {
                Logger.e("MarsPhotoWidgetWorker", error) {
                    "Could not schedule $label widget work; widget will not auto-refresh"
                }
            }
        }
    }
}
