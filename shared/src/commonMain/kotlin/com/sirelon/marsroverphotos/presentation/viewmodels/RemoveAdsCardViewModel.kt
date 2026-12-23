package com.sirelon.marsroverphotos.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sirelon.marsroverphotos.domain.support.RemoveAdsOffer
import com.sirelon.marsroverphotos.platform.Tracker
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/**
 * The "Remove ads" card of one screen: whether to draw it, and its analytics. [RemoveAdsOffer]
 * holds the rules and the dismissal, which all screens share.
 */
class RemoveAdsCardViewModel(
    private val offer: RemoveAdsOffer,
    private val tracker: Tracker,
) : ViewModel() {

    val isVisible: StateFlow<Boolean> = offer.isAvailable.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    /** Scrolling the card out of a list and back must not log it again. */
    private var shownReported = false

    /** [screen] is the [com.sirelon.marsroverphotos.presentation.navigation.ScreenNames] name. */
    fun onShown(screen: String) {
        if (shownReported) return
        shownReported = true
        track("remove_ads_card_shown", screen)
    }

    /** The card stays: the user may look at the prices and come back without buying. */
    fun onOpened(screen: String) = track("remove_ads_card_opened", screen)

    fun onDismissed(screen: String) {
        offer.dismiss()
        track("remove_ads_card_dismissed", screen)
    }

    private fun track(event: String, screen: String) =
        tracker.trackEvent(event, mapOf("screen" to screen))
}
