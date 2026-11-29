package com.sirelon.marsroverphotos.presentation.viewmodels

import com.sirelon.marsroverphotos.domain.featureflags.FeatureFlag
import com.sirelon.marsroverphotos.domain.featureflags.FeatureFlags
import com.sirelon.marsroverphotos.presentation.navigation.AppDestination
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

private class SwitchableDigFlag(initial: Boolean) : FeatureFlags {
    val dig = MutableStateFlow(initial)
    override fun isEnabled(flag: FeatureFlag): StateFlow<Boolean> =
        if (flag == FeatureFlag.DIG) dig else MutableStateFlow(flag.default)
}

/** The Dig tab follows [FeatureFlag.DIG]: hidden while off, shown the moment the flag turns on. */
@OptIn(ExperimentalCoroutinesApi::class)
class NavigationTabsViewModelTest {

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun digIsOffByDefault() {
        assertEquals(false, FeatureFlag.DIG.default)
        assertEquals(true, FeatureFlag.DIG.enabledInDebug)
    }

    @Test
    fun digTabIsHiddenWhileTheFlagIsOffAndShownWhenItTurnsOn() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val flags = SwitchableDigFlag(initial = false)
        val viewModel = NavigationTabsViewModel(flags)
        backgroundScope.launch { viewModel.hiddenTabs.collect {} }

        assertEquals(setOf<AppDestination>(AppDestination.Dig), viewModel.hiddenTabs.value)

        flags.dig.value = true
        runCurrent()
        assertEquals(emptySet(), viewModel.hiddenTabs.value)
    }
}
