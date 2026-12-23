package com.sirelon.marsroverphotos

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.sirelon.marsroverphotos.domain.repositories.SupportRepository
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.sirelon.marsroverphotos.gdpr.GdprHelper
import com.sirelon.marsroverphotos.platform.ActivityProvider
import com.sirelon.marsroverphotos.platform.AdPrivacyOptions
import com.sirelon.marsroverphotos.platform.BuildInfo
import com.sirelon.marsroverphotos.platform.ConsentPromptGate
import com.sirelon.marsroverphotos.presentation.App
import com.sirelon.marsroverphotos.presentation.navigation.DeepLink
import com.sirelon.marsroverphotos.presentation.navigation.parseDeepLink
import com.sirelon.marsroverphotos.utils.Logger
import com.sirelon.marsroverphotos.widget.WidgetExtraImageId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

/**
 * Main activity for the Mars Rover Photos app.
 * Hosts the Compose UI from the shared module.
 */
class MainActivity : ComponentActivity() {
    private var pendingDeepLink: DeepLink? by mutableStateOf(null)
    private val adPrivacyOptions: AdPrivacyOptions by inject()
    private val gdprHelper by lazy { GdprHelper(this, adPrivacyOptions) }
    private val supportRepository: SupportRepository by inject()
    private val consentPromptGate: ConsentPromptGate by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        // Install Android 12+ splash screen
        installSplashScreen()

        super.onCreate(savedInstanceState)
        // Register early too: a restored screen composes (and sets the status bar) before onResume.
        ActivityProvider.set(this)
        // A Maestro run can pass `hideAds` (launch argument → intent extra) to hide all ads.
        // Maestro forwards it as a string extra, so accept either a boolean or "true".
        val hideAds = intent?.getBooleanExtra("hideAds", false) == true ||
            intent?.getStringExtra("hideAds")?.equals("true", ignoreCase = true) == true
        if (hideAds) BuildInfo.hideAds = true
        enableEdgeToEdge()
        // Prevent the system from adding a translucent scrim over the NavigationBar —
        // the app's NavigationBar background provides the necessary contrast.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        // Screenshot capture shows no ads, so it has no consent to collect either. Supporters (any
        // "Support the developer" tier) see no ads and no consent form too; that answer comes from
        // the billing SDK's local cache — milliseconds — and the wait is bounded so a first launch
        // without a cache still shows the form promptly. Everyone else has the consent state
        // refreshed now, while the form itself waits for ConsentPromptGate to open (the second
        // rover tap, counted across sessions). The wait dies with the Activity; a recreated one
        // re-registers.
        if (!hideAds) {
            lifecycleScope.launch {
                val adFree = withTimeoutOrNull(AD_FREE_WAIT_MS) {
                    supportRepository.isAdFree.filterNotNull().first()
                } ?: false
                if (adFree) return@launch
                gdprHelper.init()
                launch {
                    repeatOnLifecycle(Lifecycle.State.STARTED) {
                        adPrivacyOptions.requests.collect { gdprHelper.showPrivacyOptions() }
                    }
                }
                consentPromptGate.opened.first { it }
                gdprHelper.onPromptsAllowed()
            }
        }

        // Only on a fresh start. On Activity recreation (rotation isn't in configChanges) Nav3
        // restores the back stack, so re-reading the launch intent would navigate a second time
        // to somewhere the user has already moved on from.
        if (savedInstanceState == null) handleDeepLink(intent)

        val debugLabel = if (BuildConfig.DEBUG) {
            try { assets.open("debug_label.txt").bufferedReader().readText().trim() } catch (_: Exception) { "" }
        } else ""

        setContent {
            // Expose Compose testTags as resource-ids so UI-test tooling (Maestro) can target
            // elements by id. Propagates to all descendants; negligible runtime cost.
            @OptIn(ExperimentalComposeUiApi::class)
            Box(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
                App(
                    deepLink = pendingDeepLink,
                    onDeepLinkConsumed = { pendingDeepLink = null },
                    onRateApp = ::openStoreListing,
                    appVersion = BuildConfig.VERSION_NAME,
                    rateAppUrl = "https://play.google.com/store/apps/details?id=${BuildConfig.APPLICATION_ID}",
                    debugLabel = debugLabel
                )
            }
        }

    }

    private fun openStoreListing() {
        val packageName = applicationContext.packageName
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName")))
        } catch (_: Exception) {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$packageName")))
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Replace the intent this Activity was started with, so a later recreation doesn't fall
        // back to the stale launch intent.
        setIntent(intent)
        handleDeepLink(intent)
    }

    override fun onResume() {
        super.onResume()
        // Register this Activity so shared-module code (e.g. Play in-app review)
        // can reach an Activity reference without leaking it.
        ActivityProvider.set(this)
    }

    override fun onDestroy() {
        // Identity-guarded: a second instance that finishes never wipes the live one.
        ActivityProvider.clear(this)
        super.onDestroy()
    }

    /**
     * Resolves a launch [Intent] into a [DeepLink], if it carries one.
     *
     * Three sources: the home-screen widget's image extra, a notification tap's link extra, and
     * the VIEW-intent URI declared by the manifest's intent filters. URI forms are parsed by the
     * shared [parseDeepLink] so Android and iOS stay in step.
     */
    private fun handleDeepLink(intent: Intent?) {
        if (intent == null) return

        // Widget taps carry an image id rather than a URI — no public URI form exists for them.
        val widgetImageId = intent.getStringExtra(WidgetExtraImageId)
        if (!widgetImageId.isNullOrBlank()) {
            Logger.d(TAG) { "Widget deep link received: $widgetImageId" }
            pendingDeepLink = DeepLink.Image(widgetImageId)
            return
        }

        // FCM hands a notification's data payload over as intent extras on tap. Messages composed
        // in the Firebase console can only set data, so the link arrives here rather than as an
        // intent URI.
        val uri = intent.getStringExtra(NotificationLinkExtra) ?: intent.data?.toString()
        if (uri == null) {
            Logger.d(TAG) { "No deep link data" }
            return
        }

        val parsed = parseDeepLink(uri)
        if (parsed == null) {
            Logger.w(TAG) { "Unrecognised deep link: $uri" }
            return
        }
        Logger.d(TAG) { "Deep link received: $uri" }
        pendingDeepLink = parsed
    }

    private companion object {
        private const val AD_FREE_WAIT_MS = 1_500L
        const val TAG = "MainActivity"

        /** Key FCM gives a notification's `data.link` value once it becomes an intent extra. */
        const val NotificationLinkExtra = "link"
    }
}
