package com.sirelon.marsroverphotos.presentation.viewmodels

import com.sirelon.marsroverphotos.domain.featureflags.FeatureFlag
import com.sirelon.marsroverphotos.domain.featureflags.FeatureFlags
import com.sirelon.marsroverphotos.domain.repositories.SupportRepository
import com.sirelon.marsroverphotos.domain.settings.AppSettings
import com.sirelon.marsroverphotos.domain.support.RemoveAdsOffer
import com.sirelon.marsroverphotos.domain.support.RestoreResult
import com.sirelon.marsroverphotos.domain.support.SupportPurchaseResult
import com.sirelon.marsroverphotos.domain.support.SupportTier
import com.sirelon.marsroverphotos.platform.BuildInfo
import com.sirelon.marsroverphotos.platform.FakePreferences
import com.sirelon.marsroverphotos.platform.FixedClock
import com.sirelon.marsroverphotos.platform.RecordingTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days

private class OwnershipRepository(initial: Boolean?) : SupportRepository {
    val adFree = MutableStateFlow(initial)
    override val isAdFree: StateFlow<Boolean?> = adFree
    override suspend fun tiers(): List<SupportTier> = emptyList()
    override suspend fun purchase(tierId: String): SupportPurchaseResult = SupportPurchaseResult.Cancelled
    override suspend fun restore(): RestoreResult = RestoreResult.NothingToRestore
}

private class SupportFlag(enabled: Boolean) : FeatureFlags {
    val support = MutableStateFlow(enabled)
    override fun isEnabled(flag: FeatureFlag): StateFlow<Boolean> =
        if (flag == FeatureFlag.SUPPORT_TIERS) support else MutableStateFlow(flag.default)
}

/** The rules of [RemoveAdsOffer], read through the ViewModel the screens use. */
@OptIn(ExperimentalCoroutinesApi::class)
class RemoveAdsCardViewModelTest {

    private val preferences = FakePreferences()
    private val tracker = RecordingTracker()
    private val clock = FixedClock(nowMillis = 1_000_000L)
    private val repository = OwnershipRepository(false)
    private val flags = SupportFlag(enabled = true)

    @AfterTest
    fun tearDown() {
        BuildInfo.hideAds = false
        Dispatchers.resetMain()
    }

    private fun settings(launches: Int = 2, roversOpened: Int = 1) = AppSettings(preferences).apply {
        repeat(launches) { recordLaunch(versionName = "5.6.0", nowMillis = 1_000L) }
        repeat(roversOpened) { recordRoverOpened() }
    }

    private fun offer(settings: AppSettings = settings()) =
        RemoveAdsOffer(repository, flags, settings, clock)

    /** A ViewModel with a live collector, settled. */
    private fun TestScope.viewModel(offer: RemoveAdsOffer = offer()): RemoveAdsCardViewModel {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val viewModel = RemoveAdsCardViewModel(offer, tracker)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.isVisible.collect {} }
        advanceUntilIdle()
        return viewModel
    }

    @Test
    fun showsToAReturningUserWhoGetsAds() = runTest {
        assertTrue(viewModel().isVisible.value)
    }

    @Test
    fun hiddenOnTheFirstLaunch() = runTest {
        assertFalse(viewModel(offer(settings(launches = 1))).isVisible.value)
    }

    @Test
    fun hiddenUntilARoverWasOpened() = runTest {
        val settings = settings(roversOpened = 0)
        val viewModel = viewModel(offer(settings))
        assertFalse(viewModel.isVisible.value)

        settings.recordRoverOpened()
        advanceUntilIdle()

        assertTrue(viewModel.isVisible.value)
    }

    @Test
    fun hiddenWhileTheSupportFlagIsOff() = runTest {
        flags.support.value = false
        assertFalse(viewModel().isVisible.value)
    }

    @Test
    fun hiddenInABuildWithoutAds() = runTest {
        BuildInfo.hideAds = true
        assertFalse(viewModel().isVisible.value)
    }

    @Test
    fun hiddenUntilOwnershipIsKnown() = runTest {
        repository.adFree.value = null
        val viewModel = viewModel()
        assertFalse(viewModel.isVisible.value)

        repository.adFree.value = false
        advanceUntilIdle()

        assertTrue(viewModel.isVisible.value)
    }

    @Test
    fun aPurchaseHidesItLive() = runTest {
        val viewModel = viewModel()

        repository.adFree.value = true
        advanceUntilIdle()

        assertFalse(viewModel.isVisible.value)
    }

    @Test
    fun oneDismissalHidesItOnEveryScreen() = runTest {
        val offer = offer()
        val missions = viewModel(offer)
        val popular = viewModel(offer)

        missions.onDismissed("rovers")
        advanceUntilIdle()

        assertFalse(missions.isVisible.value)
        assertFalse(popular.isVisible.value)
    }

    @Test
    fun aDismissalLastsThirtyDaysAcrossLaunches() = runTest {
        viewModel().onDismissed("rovers")

        clock.nowMillis += 30.days.inWholeMilliseconds - 1
        assertFalse(viewModel().isVisible.value)

        clock.nowMillis += 1
        assertTrue(viewModel().isVisible.value)
    }

    @Test
    fun openingItKeepsIt() = runTest {
        val viewModel = viewModel()

        viewModel.onOpened("photos")
        advanceUntilIdle()

        assertTrue(viewModel.isVisible.value)
        assertEquals(mapOf("screen" to "photos"), tracker.named("remove_ads_card_opened").single().params)
    }

    @Test
    fun reportsShownOncePerScreen() = runTest {
        val viewModel = viewModel()

        viewModel.onShown("photos")
        viewModel.onShown("photos")

        assertEquals(mapOf("screen" to "photos"), tracker.named("remove_ads_card_shown").single().params)
    }
}
