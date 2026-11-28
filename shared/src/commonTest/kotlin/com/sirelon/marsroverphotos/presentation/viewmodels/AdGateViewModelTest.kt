package com.sirelon.marsroverphotos.presentation.viewmodels

import com.sirelon.marsroverphotos.domain.repositories.SupportRepository
import com.sirelon.marsroverphotos.domain.settings.AppSettings
import com.sirelon.marsroverphotos.domain.support.RestoreResult
import com.sirelon.marsroverphotos.domain.support.SupportPurchaseResult
import com.sirelon.marsroverphotos.domain.support.SupportTier
import com.sirelon.marsroverphotos.platform.BuildInfo
import com.sirelon.marsroverphotos.platform.FakePreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private class AdFreeRepository(initial: Boolean?) : SupportRepository {
    val adFree = MutableStateFlow(initial)
    override val isAdFree: StateFlow<Boolean?> = adFree
    override suspend fun tiers(): List<SupportTier> = emptyList()
    override suspend fun purchase(tierId: String): SupportPurchaseResult = SupportPurchaseResult.Cancelled
    override suspend fun restore(): RestoreResult = RestoreResult.NothingToRestore
}

@OptIn(ExperimentalCoroutinesApi::class)
class AdGateViewModelTest {

    private val settings = AppSettings(FakePreferences())

    @AfterTest
    fun tearDown() {
        BuildInfo.hideAds = false
        Dispatchers.resetMain()
    }

    private fun TestScope.viewModel(repository: SupportRepository): AdGateViewModel {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        return AdGateViewModel(repository, settings)
    }

    /** Collects [AdGateViewModel.showAds] so the WhileSubscribed upstream is live. */
    private fun TestScope.collect(viewModel: AdGateViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.showAds.collect {} }
    }

    @Test
    fun noAdsBeforeTheFirstRoverIsOpened() = runTest {
        val viewModel = viewModel(AdFreeRepository(false))
        collect(viewModel)
        advanceUntilIdle()

        assertFalse(viewModel.showAds.value)
    }

    @Test
    fun adsShowOnceARoverWasOpened() = runTest {
        val viewModel = viewModel(AdFreeRepository(false))
        collect(viewModel)

        settings.recordRoverOpened()
        advanceUntilIdle()

        assertTrue(viewModel.showAds.value)
    }

    @Test
    fun unknownAdFreeStateStillShowsAds() = runTest {
        settings.recordRoverOpened()
        val viewModel = viewModel(AdFreeRepository(null))
        collect(viewModel)
        advanceUntilIdle()

        assertTrue(viewModel.showAds.value)
    }

    @Test
    fun aPurchaseSwitchesAdsOffLive() = runTest {
        settings.recordRoverOpened()
        val repository = AdFreeRepository(false)
        val viewModel = viewModel(repository)
        collect(viewModel)
        advanceUntilIdle()
        assertTrue(viewModel.showAds.value)

        repository.adFree.value = true
        advanceUntilIdle()

        assertFalse(viewModel.showAds.value)
    }

    @Test
    fun hiddenAdsBuildNeverShowsAds() = runTest {
        BuildInfo.hideAds = true
        settings.recordRoverOpened()
        val viewModel = viewModel(AdFreeRepository(false))
        collect(viewModel)
        advanceUntilIdle()

        assertFalse(viewModel.showAds.value)
    }
}
