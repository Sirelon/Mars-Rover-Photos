package com.sirelon.marsroverphotos.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sirelon.marsroverphotos.domain.repositories.SupportRepository
import com.sirelon.marsroverphotos.domain.settings.AppSettings
import com.sirelon.marsroverphotos.platform.BuildInfo
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * Decides whether the banner ad slot is drawn, so the navigation root only collects [showAds].
 *
 * Ads show when the build does not hide them (store screenshots), the user owns no Support tier
 * (live, the moment a purchase completes) and has opened a rover at least once: a first launch
 * shows the bare rover list, not an ad. Unknown ad-free state (billing cache not read yet) counts
 * as not ad-free.
 */
class AdGateViewModel(
    supportRepository: SupportRepository,
    appSettings: AppSettings,
) : ViewModel() {

    private fun gate(adFree: Boolean?, roverOpenCount: Int): Boolean =
        !BuildInfo.hideAds && adFree != true && roverOpenCount > 0

    val showAds: StateFlow<Boolean> = combine(
        supportRepository.isAdFree,
        appSettings.roverOpenCountFlow,
        ::gate,
    ).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = gate(supportRepository.isAdFree.value, appSettings.roverOpenCountFlow.value),
    )
}
