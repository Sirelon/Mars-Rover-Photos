package com.sirelon.marsroverphotos.di

import com.sirelon.marsroverphotos.platform.AdPrivacyOptions
import com.sirelon.marsroverphotos.platform.ConsentPromptGate
import com.sirelon.marsroverphotos.presentation.review.ReviewPrompter
import com.sirelon.marsroverphotos.data.LastViewedPhotoStore
import com.sirelon.marsroverphotos.data.paging.RoverFeedPager
import com.sirelon.marsroverphotos.data.repositories.CoverFrameCheck
import com.sirelon.marsroverphotos.data.repositories.DayOnMarsRepositoryImpl
import com.sirelon.marsroverphotos.data.repositories.FactsRepositoryImpl
import com.sirelon.marsroverphotos.data.repositories.ImagesRepositoryImpl
import com.sirelon.marsroverphotos.data.repositories.MissionRepositoryImpl
import com.sirelon.marsroverphotos.data.repositories.PhotosRepositoryImpl
import com.sirelon.marsroverphotos.data.repositories.ReleaseNotesRepositoryImpl
import com.sirelon.marsroverphotos.data.repositories.RoverCoversRepositoryImpl
import com.sirelon.marsroverphotos.data.repositories.RoversRepositoryImpl
import com.sirelon.marsroverphotos.data.pathfinder.PathfinderCatalog
import com.sirelon.marsroverphotos.data.phoenix.PhoenixCatalog
import com.sirelon.marsroverphotos.data.viking.VikingCatalog
import com.sirelon.marsroverphotos.domain.repositories.DayOnMarsRepository
import com.sirelon.marsroverphotos.domain.repositories.FactsRepository
import com.sirelon.marsroverphotos.domain.repositories.ImagesRepository
import com.sirelon.marsroverphotos.domain.repositories.MissionRepository
import com.sirelon.marsroverphotos.domain.repositories.PhotosRepository
import com.sirelon.marsroverphotos.domain.repositories.ReleaseNotesRepository
import com.sirelon.marsroverphotos.domain.repositories.AnnouncementsRepository
import com.sirelon.marsroverphotos.data.repositories.AnnouncementsRepositoryImpl
import com.sirelon.marsroverphotos.domain.settings.AppSettings
import com.sirelon.marsroverphotos.domain.support.RemoveAdsOffer
import com.sirelon.marsroverphotos.platform.FirebasePhotosImpl
import com.sirelon.marsroverphotos.platform.IFirebasePhotos
import com.sirelon.marsroverphotos.platform.currentAppStore
import com.sirelon.marsroverphotos.domain.repositories.RoverCoversRepository
import com.sirelon.marsroverphotos.domain.repositories.RoversRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.dsl.module

/**
 * Koin module for repository dependencies.
 * Provides repository implementations with their dependencies.
 */
val repositoryModule = module {
    // Application-wide CoroutineScope for background tasks
    single<CoroutineScope> {
        CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }

    // Parsed once per lander and held for the process — see the class KDoc.
    single { VikingCatalog() }
    single { PhoenixCatalog() }
    single { PathfinderCatalog() }

    // Settings over the platform's PlatformPreferences
    single { AppSettings(preferences = get()) }

    // Firestore access (GitLive KMP) — one implementation for every platform
    single<IFirebasePhotos> { FirebasePhotosImpl() }

    // Repositories
    single<PhotosRepository> {
        PhotosRepositoryImpl(
            api = get(),
            vikingCatalog = get(),
            phoenixCatalog = get(),
            pathfinderCatalog = get(),
            isGoodCover = CoverFrameCheck(api = get())::isGoodCover,
        )
    }

    // Shared rover-feed pager — one instance feeds both the photos list and the detail pager
    single {
        RoverFeedPager(
            photosRepository = get(),
            imagesDao = get(),
            restApi = get(),
            appScope = get()
        )
    }

    // Shared marker for the last photo viewed in the fullscreen viewer — lets the Favorites/Popular
    // lists restore their scroll position on return (the rover feed uses RoverFeedPager's own).
    single { LastViewedPhotoStore() }

    // One per process: it carries the session flags that gate the store-review prompt.
    single { ReviewPrompter(appSettings = get(), appReview = get(), tracker = get()) }

    // The rules and the shared dismissal of the "Remove ads" card, read by every list that shows it.
    single { RemoveAdsOffer(supportRepository = get(), featureFlags = get(), appSettings = get()) }

    // One per process: the latch the ad-consent prompts wait for (opened on the second rover tap).
    single { ConsentPromptGate() }

    // One per process: links the About row to the platform shell that presents the consent form.
    single { AdPrivacyOptions() }

    single<RoversRepository> {
        RoversRepositoryImpl(
            roverDao = get(),
            api = get(),
            applicationScope = get()
        )
    }

    // One per process: it holds the once-per-launch refresh of the rover cards' photos.
    single<RoverCoversRepository> {
        RoverCoversRepositoryImpl(
            photosRepository = get(),
            preferences = get(),
            appScope = get()
        )
    }

    single<ImagesRepository> {
        ImagesRepositoryImpl(
            imagesDao = get(),
            firebasePhotos = get(),
            appScope = get()
        )
    }

    single<FactsRepository> {
        FactsRepositoryImpl(
            firebasePhotos = get(),
            factDisplayDao = get()
        )
    }

    // Caches each date's answer for the process — see the class KDoc.
    single<DayOnMarsRepository> {
        DayOnMarsRepositoryImpl(
            roversRepository = get(),
            photosRepository = get(),
        )
    }

    // Caches for the process — see the class KDoc on why one instance matters here.
    single<ReleaseNotesRepository> {
        ReleaseNotesRepositoryImpl(currentAppStore)
    }

    // Caches for the process, like release notes.
    single<AnnouncementsRepository> {
        AnnouncementsRepositoryImpl(currentAppStore)
    }

    // Mission facts (Firestore — GitLive KMP). Stateless, so one instance is enough.
    single<MissionRepository> { MissionRepositoryImpl() }
}
