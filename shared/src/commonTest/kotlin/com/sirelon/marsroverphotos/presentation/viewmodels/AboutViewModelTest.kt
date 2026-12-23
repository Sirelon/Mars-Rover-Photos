package com.sirelon.marsroverphotos.presentation.viewmodels

import com.sirelon.marsroverphotos.domain.featureflags.FeatureFlag
import com.sirelon.marsroverphotos.domain.featureflags.FeatureFlags
import com.sirelon.marsroverphotos.domain.settings.AppSettings
import com.sirelon.marsroverphotos.domain.settings.Theme
import com.sirelon.marsroverphotos.platform.AdPrivacyOptions
import com.sirelon.marsroverphotos.platform.FakePreferences
import com.sirelon.marsroverphotos.platform.NoOpPushNotifications
import com.sirelon.marsroverphotos.platform.RecordingTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

private class AboutDefaultFlags : FeatureFlags {
    override fun isEnabled(flag: FeatureFlag): StateFlow<Boolean> = MutableStateFlow(flag.default)
}

/** The settings toggles log through [com.sirelon.marsroverphotos.platform.Tracker] and write the setting. */
@OptIn(ExperimentalCoroutinesApi::class)
class AboutViewModelTest {

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(
        settings: AppSettings,
        tracker: RecordingTracker,
        adPrivacyOptions: AdPrivacyOptions = AdPrivacyOptions(),
    ) = AboutViewModel(settings, tracker, NoOpPushNotifications(), AboutDefaultFlags(), adPrivacyOptions)

    @Test
    fun changingTheThemeWritesItAndLogsOneEventWithTheThemeAsParam() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val settings = AppSettings(FakePreferences())
        val tracker = RecordingTracker()

        viewModel(settings, tracker).setTheme(Theme.DARK)

        assertEquals(Theme.DARK, settings.theme)
        assertEquals(mapOf("theme" to "dark"), tracker.named("theme_changed").single().params)
    }

    @Test
    fun togglingFactsWritesTheSettingAndLogsTheNewState() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val settings = AppSettings(FakePreferences())
        val tracker = RecordingTracker()

        viewModel(settings, tracker).toggleFacts(false)

        assertEquals(false, settings.showFacts)
        assertEquals(mapOf("enabled" to "false"), tracker.named("facts_toggled").single().params)
    }

    @Test
    fun thePrivacyRowFollowsWhatTheConsentSdkRequires() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val options = AdPrivacyOptions()
        val viewModel = viewModel(AppSettings(FakePreferences()), RecordingTracker(), options)

        assertEquals(false, viewModel.privacyOptionsRequired.value)
        options.setRequired(true)
        assertEquals(true, viewModel.privacyOptionsRequired.value)
    }

    @Test
    fun openingPrivacyOptionsReachesTheShellEvenWhenItCollectsLater() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val options = AdPrivacyOptions()
        val tracker = RecordingTracker()

        viewModel(AppSettings(FakePreferences()), tracker, options).openPrivacyOptions()

        options.requests.first()
        assertEquals(1, tracker.named("privacy_options_opened").size)
    }
}
