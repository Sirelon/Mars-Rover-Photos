package com.sirelon.marsroverphotos.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sirelon.marsroverphotos.domain.featureflags.FeatureFlag
import com.sirelon.marsroverphotos.domain.featureflags.FeatureFlags
import com.sirelon.marsroverphotos.presentation.navigation.AppDestination
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Decides which top-level tabs the navigation bar or rail hides, so the navigation root only
 * collects [hiddenTabs]. A tab hides while its feature flag is off.
 */
class NavigationTabsViewModel(featureFlags: FeatureFlags) : ViewModel() {

    private val digEnabled = featureFlags.isEnabled(FeatureFlag.DIG)

    private fun hidden(digEnabled: Boolean): Set<AppDestination> =
        if (digEnabled) emptySet() else setOf(AppDestination.Dig)

    val hiddenTabs: StateFlow<Set<AppDestination>> = digEnabled
        .map(::hidden)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = hidden(digEnabled.value),
        )
}
