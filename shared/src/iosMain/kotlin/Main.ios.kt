import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.window.ComposeUIViewController
import com.sirelon.marsroverphotos.data.support.RevenueCatAdEvents
import com.sirelon.marsroverphotos.domain.settings.AppSettings
import com.sirelon.marsroverphotos.platform.APP_STORE_URL
import com.sirelon.marsroverphotos.platform.AdPrivacyOptions
import com.sirelon.marsroverphotos.platform.BuildInfo
import com.sirelon.marsroverphotos.platform.ConsentPromptGate
import com.sirelon.marsroverphotos.platform.PushNotifications
import com.sirelon.marsroverphotos.platform.Tracker
import com.sirelon.marsroverphotos.presentation.App
import com.sirelon.marsroverphotos.presentation.navigation.DeepLink
import com.sirelon.marsroverphotos.presentation.navigation.parseDeepLink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.mp.KoinPlatform
import platform.UIKit.UIViewController

/**
 * Internal bus so the iOS app shell can push deep links into the running Compose content
 * without recreating the UIViewController.
 */
private val pendingDeepLink = MutableStateFlow<DeepLink?>(null)

/**
 * Called by the iOS app shell (MarsRoverApp.swift) when the OS delivers a deep-link URL.
 *
 * Supported schemes:
 *   marsrover://rover/{roverId}   — navigate to a rover's photo grid
 *   marsrover://whatsnew[/{version}] — open the release notes
 */
fun pushDeepLink(urlString: String) {
    pendingDeepLink.value = parseDeepLink(urlString) ?: return
}

/**
 * Called by the app delegate once FCM holds a registration token — the earliest point a topic
 * subscription can succeed, since FCM refuses to mint a token before APNs has issued a device one.
 *
 * Re-asserted on every token the delegate reports, so a rotated or reinstalled token re-subscribes
 * without the user touching the toggle again.
 */
fun onFcmRegistrationTokenAvailable() {
    val koin = KoinPlatform.getKoin()
    if (!koin.get<AppSettings>().notificationsEnabled) return
    CoroutineScope(Dispatchers.Main).launch {
        koin.get<PushNotifications>().setSubscribed(true)
    }
}

/**
 * Called by the iOS app shell to learn when the ad-consent prompts (UMP form, ATT) may go up. Runs
 * [listener] on the main thread once `ConsentPromptGate` opens (the second rover tap, counted
 * across sessions) — at once if it already has.
 */
fun onConsentPromptsAllowed(listener: () -> Unit) {
    val gate = KoinPlatform.getKoin().get<ConsentPromptGate>()
    CoroutineScope(Dispatchers.Main).launch {
        gate.opened.first { it }
        listener()
    }
}

/** Called by the iOS app shell with UMP's answer on whether About must offer "Privacy Settings". */
fun setPrivacyOptionsRequired(required: Boolean) {
    KoinPlatform.getKoin().get<AdPrivacyOptions>().setRequired(required)
}

/**
 * Called once by the iOS app shell. Runs [listener] on the main thread for every tap on About's
 * "Privacy Settings" row; the shell answers by presenting UMP's privacy options form.
 */
fun onPrivacyOptionsRequested(listener: () -> Unit) {
    val privacyOptions = KoinPlatform.getKoin().get<AdPrivacyOptions>()
    CoroutineScope(Dispatchers.Main).launch {
        privacyOptions.requests.collect { listener() }
    }
}

/**
 * Called by `BannerAdFactory.swift` for every AdMob paid event.
 *
 * The banner itself has to live in Swift, where the GoogleMobileAds SDK is, so its revenue comes
 * back across the bridge to land on the same `ad_impression` event the Android slot logs.
 */
fun trackAdImpression(
    adSource: String,
    adFormat: String,
    adUnitName: String,
    value: Double,
    currencyCode: String,
    precision: String,
) {
    KoinPlatform.getKoin().get<Tracker>().trackAdImpression(
        adSource = adSource,
        adFormat = adFormat,
        adUnitName = adUnitName,
        value = value,
        currencyCode = currencyCode,
        precision = precision,
    )
}

/**
 * Banner lifecycle events from `BannerAdFactory.swift`, forwarded to RevenueCat's Ads dashboard.
 * The Swift side has no RevenueCat SDK of its own; the KMP one lives here.
 */
fun trackRevenueCatAdLoaded(adUnitId: String, networkName: String?, impressionId: String) =
    RevenueCatAdEvents.loaded(adUnitId, networkName, impressionId)

fun trackRevenueCatAdDisplayed(adUnitId: String, networkName: String?, impressionId: String) =
    RevenueCatAdEvents.displayed(adUnitId, networkName, impressionId)

fun trackRevenueCatAdOpened(adUnitId: String, networkName: String?, impressionId: String) =
    RevenueCatAdEvents.opened(adUnitId, networkName, impressionId)

fun trackRevenueCatAdFailedToLoad(adUnitId: String, errorCode: Int) =
    RevenueCatAdEvents.failedToLoad(adUnitId, errorCode)

fun trackRevenueCatAdRevenue(
    adUnitId: String,
    networkName: String?,
    impressionId: String,
    revenueMicros: Long,
    currency: String,
    precision: String,
) = RevenueCatAdEvents.revenue(adUnitId, networkName, impressionId, revenueMicros, currency, precision)

/** Banner load outcomes from the same Swift factory — the fill rate the console can't break down. */
fun trackAdEvent(event: String, params: Map<String, String>) {
    KoinPlatform.getKoin().get<Tracker>().trackEvent(event, params)
}

/**
 * Main entry point for iOS app.
 * Creates a UIViewController hosting the Compose UI.
 */
fun MainViewController(): UIViewController {
    return ComposeUIViewController {
        val deepLink by pendingDeepLink.collectAsState()
        App(
            deepLink = deepLink,
            onDeepLinkConsumed = { pendingDeepLink.value = null },
            appVersion = BuildInfo.versionName,
            rateAppUrl = APP_STORE_URL
        )
    }
}
