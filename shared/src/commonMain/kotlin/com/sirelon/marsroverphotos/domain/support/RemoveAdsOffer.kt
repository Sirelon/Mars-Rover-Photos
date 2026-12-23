package com.sirelon.marsroverphotos.domain.support

import com.sirelon.marsroverphotos.domain.featureflags.FeatureFlag
import com.sirelon.marsroverphotos.domain.featureflags.FeatureFlags
import com.sirelon.marsroverphotos.domain.repositories.SupportRepository
import com.sirelon.marsroverphotos.domain.settings.AppSettings
import com.sirelon.marsroverphotos.platform.BuildInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

/**
 * Whether the lists offer the "Remove ads" card, one answer for every screen that has a slot for it.
 *
 * - Only to a user who gets ads: the build does not hide them, a rover has been opened, and no
 *   Support tier is owned. An ad-free state that is still unknown counts as owned, the opposite of
 *   the ad slot, so a supporter never sees the card flash at launch.
 * - Only while [FeatureFlag.SUPPORT_TIERS] is on: the card leads to the Support screen.
 * - Never on the first launch, the same quiet first visit the release card keeps.
 * - Not for [SNOOZE] after a dismissal. The dismissal counts for all screens at once.
 */
class RemoveAdsOffer(
    supportRepository: SupportRepository,
    featureFlags: FeatureFlags,
    private val appSettings: AppSettings,
    private val clock: Clock = Clock.System,
) {
    val isAvailable: Flow<Boolean> = combine(
        supportRepository.isAdFree,
        featureFlags.isEnabled(FeatureFlag.SUPPORT_TIERS),
        appSettings.roverOpenCountFlow,
        appSettings.removeAdsCardDismissedAtFlow,
    ) { adFree, supportEnabled, roverOpenCount, dismissedAt ->
        !BuildInfo.hideAds &&
            adFree == false &&
            supportEnabled &&
            roverOpenCount > 0 &&
            appSettings.launchCount >= MIN_LAUNCHES &&
            !isSnoozed(dismissedAt)
    }.distinctUntilChanged()

    fun dismiss() {
        appSettings.removeAdsCardDismissedAt = clock.now().toEpochMilliseconds()
    }

    private fun isSnoozed(dismissedAt: Long?): Boolean =
        dismissedAt != null &&
            clock.now().toEpochMilliseconds() - dismissedAt < SNOOZE.inWholeMilliseconds

    private companion object {
        const val MIN_LAUNCHES = 2
        val SNOOZE = 30.days
    }
}
