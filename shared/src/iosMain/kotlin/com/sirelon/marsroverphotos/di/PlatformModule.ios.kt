package com.sirelon.marsroverphotos.di

import com.sirelon.marsroverphotos.platform.AppReview
import com.sirelon.marsroverphotos.platform.NoOpAppUpdate
import com.sirelon.marsroverphotos.platform.AppUpdate
import com.sirelon.marsroverphotos.platform.FirebaseAnalytics
import com.sirelon.marsroverphotos.platform.IosAppReview
import com.sirelon.marsroverphotos.platform.IosPushNotifications
import com.sirelon.marsroverphotos.platform.PushNotifications
import com.sirelon.marsroverphotos.platform.FirebaseTracker
import com.sirelon.marsroverphotos.platform.ImageOperations
import com.sirelon.marsroverphotos.platform.PlatformPreferences
import com.sirelon.marsroverphotos.platform.Tracker
import com.sirelon.marsroverphotos.platform.createImageOperations
import com.sirelon.marsroverphotos.platform.createPlatformPreferences
import org.koin.dsl.module

/**
 * iOS platform-specific Koin module.
 * Provides iOS implementations of platform abstractions.
 */
val platformModule = module {
    // Platform preferences (NSUserDefaults)
    single<PlatformPreferences> {
        createPlatformPreferences()
    }

    // Firebase Analytics (stub for now)
    single {
        FirebaseAnalytics()
    }

    // Image Operations (Photos framework)
    single<ImageOperations> {
        createImageOperations()
    }

    // Tracker (backed by FirebaseAnalytics — shared FirebaseTracker from commonMain)
    single<Tracker> { FirebaseTracker(get()) }

    // In-app review — uses SKStoreReviewController; falls back to App Store URL if unavailable
    single<AppReview> { IosAppReview() }

    // In-app update — none on iOS (caller opens the App Store listing)
    single<AppUpdate> { NoOpAppUpdate() }

    // Push notifications (FCM topic + UNUserNotificationCenter authorization)
    single<PushNotifications> { IosPushNotifications() }
}
