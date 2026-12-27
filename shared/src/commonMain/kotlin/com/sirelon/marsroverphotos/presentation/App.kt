package com.sirelon.marsroverphotos.presentation

import androidx.compose.foundation.ComposeFoundationFlags
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.pointerInput
import coil3.ImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.compose.setSingletonImageLoaderFactory
import coil3.memory.MemoryCache
import coil3.network.DeDupeConcurrentRequestStrategy
import coil3.network.ktor3.KtorNetworkFetcherFactory
import com.sirelon.marsroverphotos.domain.settings.AppSettings
import com.sirelon.marsroverphotos.domain.settings.Theme
import com.sirelon.marsroverphotos.platform.BuildInfo
import com.sirelon.marsroverphotos.presentation.navigation.AboutCallbacks
import com.sirelon.marsroverphotos.presentation.navigation.AppNavigation
import com.sirelon.marsroverphotos.presentation.navigation.DeepLink
import com.sirelon.marsroverphotos.presentation.navigation.LocalAboutCallbacks
import com.sirelon.marsroverphotos.platform.PushNotifications
import com.sirelon.marsroverphotos.platform.Tracker
import com.sirelon.marsroverphotos.data.network.createAppHttpClient
import com.sirelon.marsroverphotos.presentation.theme.AppSpacing
import com.sirelon.marsroverphotos.presentation.theme.MarsRoverPhotosTheme
import com.sirelon.marsroverphotos.presentation.theme.supportsDynamicColor
import com.sirelon.marsroverphotos.presentation.ui.PhotoLoadReporter
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import com.sirelon.marsroverphotos.presentation.screens.ForceUpdateScreen
import com.sirelon.marsroverphotos.presentation.viewmodels.ForceUpdateViewModel
import kotlin.time.Clock

/**
 * Main app composable.
 * Root of the Compose UI hierarchy.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalCoilApi::class)
@Composable
fun App(
    deepLink: DeepLink? = null,
    onDeepLinkConsumed: (() -> Unit)? = null,
    onRateApp: () -> Unit = {},
    appVersion: String = "",
    rateAppUrl: String = "",
    debugLabel: String = ""
) {
    // Lazy grids default to the cache-window prefetcher, which keeps composed every line from the
    // window's start up to the first visible one. When the rover feed prepends a sol, the grid
    // holds its place, so the first visible index jumps by a whole page while the window start
    // stays put: every prepended cell is composed, reads its item, and makes Paging prepend again.
    // The loop runs until the app is out of memory. The classic prefetcher has no such window.
    // Set here, before any grid composes. Lists get the same prefetcher so both behave alike.
    ComposeFoundationFlags.isPreferDefaultCacheWindowOverPrefetchStrategyLazyGrid = false
    ComposeFoundationFlags.isPreferDefaultCacheWindowOverPrefetchStrategyLazyList = false

    // Keep the in-memory image cache large enough that the fullscreen viewer's big bitmaps don't
    // evict the list/grid thumbnails. The list screens are disposed while the viewer is on top (a
    // normal Nav3 push — needed for the shared-element morph), so on return they recompose and
    // reload their images; with the thumbnails still cached this is instant (no placeholder flash).
    // Coil's default is ~25% of app memory.
    val tracker: Tracker = koinInject()
    setSingletonImageLoaderFactory { context ->
        ImageLoader.Builder(context)
            .eventListener(PhotoLoadReporter(tracker))
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.40)
                    .build()
            }
            // Images go through the app's own client, so its per-host cap and retry apply to them.
            // A photo the grid prefetches and then shows is downloaded once: the second request waits
            // for the first and reads the disk cache.
            .components {
                add(
                    KtorNetworkFetcherFactory(
                        httpClient = { createAppHttpClient() },
                        concurrentRequestStrategy = { DeDupeConcurrentRequestStrategy() },
                    )
                )
            }
            .build()
    }

    val appSettings: AppSettings = koinInject()
    val pushNotifications: PushNotifications = koinInject()

    // Re-assert the topic subscription on every launch. Topic membership is tied to the FCM
    // registration token, which a reinstall or a restore-from-backup replaces while the "enabled"
    // preference comes back — so without this the setting reads on and nothing ever arrives.
    // Idempotent, and it pairs with the per-launch APNs re-registration in the iOS app delegate:
    // that supplies the token this subscription needs.
    //
    // The same effect counts this open, once: the flag survives Activity recreation (rotation is
    // not in configChanges), so a rotated session is not counted twice, while a new process is.
    var launchRecorded by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!launchRecorded) {
            appSettings.recordLaunch(
                versionName = BuildInfo.versionName,
                nowMillis = Clock.System.now().toEpochMilliseconds(),
            )
            launchRecorded = true
        }
        if (appSettings.notificationsEnabled) pushNotifications.setSubscribed(true)
    }

    val theme by appSettings.themeFlow.collectAsStateWithLifecycle()
    val systemDarkTheme = isSystemInDarkTheme()
    val dynamicColor = supportsDynamicColor()

    val useDarkTheme = when (theme) {
        Theme.DARK -> true
        Theme.WHITE -> false
        Theme.SYSTEM -> systemDarkTheme
    }

    MarsRoverPhotosTheme(
        darkTheme = useDarkTheme,
        dynamicColor = dynamicColor
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                CompositionLocalProvider(
                    LocalAboutCallbacks provides AboutCallbacks(
                        onRateApp = onRateApp,
                        appVersion = appVersion,
                        rateAppUrl = rateAppUrl
                    )
                ) {
                    AppContent(
                        deepLink = deepLink,
                        onDeepLinkConsumed = onDeepLinkConsumed
                    )
                }
                if (BuildInfo.isDebug && debugLabel.isNotBlank()) {
                    DebugBuildLabel(
                        label = debugLabel,
                        modifier = Modifier.align(Alignment.TopEnd)
                    )
                }
            }
        }
    }
}

@Composable
private fun AppContent(
    deepLink: DeepLink?,
    onDeepLinkConsumed: (() -> Unit)?
) {
    // Whether this build is too old to use is ForceUpdateViewModel's call. The blocking screen
    // replaces the whole app, so nothing behind it can be reached; a pending deep link waits.
    val forceUpdateViewModel: ForceUpdateViewModel = koinViewModel()
    val updateRequired by forceUpdateViewModel.updateRequired.collectAsStateWithLifecycle()
    if (updateRequired) {
        ForceUpdateScreen(viewModel = forceUpdateViewModel)
        return
    }
    AppNavigation(
        modifier = Modifier.fillMaxSize(),
        deepLink = deepLink,
        onDeepLinkConsumed = onDeepLinkConsumed
    )
}

@Composable
private fun DebugBuildLabel(label: String, modifier: Modifier = Modifier) {
    val bgColor = MaterialTheme.colorScheme.errorContainer
    val textColor = MaterialTheme.colorScheme.onErrorContainer
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = textColor,
        maxLines = 1,
        modifier = modifier
            .statusBarsPadding()
            .padding(end = AppSpacing.sm, top = AppSpacing.xs)
            .pointerInput(Unit) {}
            .clip(CircleShape)
            .drawBehind { drawRect(bgColor.copy(alpha = 0.9f)) }
            .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs)
    )
}
