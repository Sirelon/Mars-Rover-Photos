# Monetization: support tiers, ads and consent

Read before touching the Support screen, RevenueCat, feature flags, the ad slot, or the UMP / ATT
prompts. A change to when a prompt shows, to what a purchase unlocks or to which SDK collects data
also changes the App Store answers in
[iosApp/APP_STORE_PRIVACY_CHECKLIST.md](../iosApp/APP_STORE_PRIVACY_CHECKLIST.md): update it in the
same commit.

## Support tiers, ad-free and feature flags
"Support the developer" sells four tiers through RevenueCat (project `Mars Rover Photos`), one
package each (`support_small` … `support_huge`). Coffee (`support_small`, store product `tip_coffee`,
$0.99) is a consumable tip: buyable any number of times, each purchase removes ads for 30 days, and
purchases stack (`tipAdFreeUntil`). Lunch, Dinner and Feast (`support_medium` $1.99, `support_large`
$4.99, `support_huge` $9.99) are non-consumables that activate the `ad_free` entitlement for good and
restore on a new device. `tip_coffee` stays off that entitlement: RevenueCat would report it as
permanent, and App Review expects a permanent unlock to be a restorable non-consumable. The repository
derives the Coffee window from `CustomerInfo.nonSubscriptionTransactions`. `SupportRepository.isAdFree`
combines both, and `AdGateViewModel` turns it (with the persisted rover-open count and `BuildInfo.hideAds`) into the `showAds` flag the navigation root reads to draw or drop the ad slot. Restore reports one of three outcomes (`RestoreResult`): `Restored`, `NothingToRestore` (the store answered, no ad-free purchase owned) and `Failed` (the store could not be reached); the Support screen shows a different snackbar for each. The UI keys icons and wording on the package id, not the
store product id, so a store-side rename never reaches the screen. Price, type and tier changes are
the owner's decision — propose, do not implement. The
Android and iOS entry points also skip the consent (UMP) and ATT prompts for supporters. Public SDK
keys are per build type: `BuildConfig.REVENUECAT_API_KEY` on Android, the `#if DEBUG` branch in
`MarsRoverApp.swift` on iOS — debug builds talk to RevenueCat's Test Store, so nothing is charged and
purchases can be made on any device with no store account setup.

User-facing copy says "support" or "tip", never "donation": both stores classify in-app donations as
a restricted category, and the purchase must not be tied to a cause.

The feature sits behind the Remote Config boolean `support_tiers_enabled` (`FeatureFlag.SUPPORT_TIERS`,
default `false`). The About row and the Support screen entry point are hidden while it is off; the
ad-free gate is not, so an owner keeps ad-free whatever the flag says. Flip it in the Firebase console
(project `mars-rover-photos`); debug builds pin it on (`FeatureFlag.enabledInDebug`) and refetch every
launch, release builds honour the remote value and refetch at most every 12 hours. The flag must be
on in production before a build carrying the in-app purchases is submitted to App Review, and the
review notes must say where the purchase UI is (About → Support the Developer): reviewers who cannot
reach an IAP reject the submission. Desktop has no Remote Config and no store: the flag is forced on and billing is faked so the
screen can be iterated through Compose Hot Reload.

## The "Remove ads" card
A dismissible `AppNoticeCard` (`RemoveAdsCard`) offers the Support screen inside four lists, one card
per list:

| List | Slot |
| --- | --- |
| Missions | the top, only when no release or announcement card shows, never while searching |
| Photo feed | after the 12th photo of the page the feed opened on, or after that page's last photo |
| Popular | between the top three and "More popular" |
| Favorites | under the stats and the mission chips |

`RemoveAdsOffer` holds the rules for all of them. The card shows only while `support_tiers_enabled` is
on, to a user who gets ads (a rover opened, no Support tier owned, ownership already known), from the
second launch on. The close button hides it on every screen at once and for 30 days
(`AppSettings.removeAdsCardDismissedAt`); a purchase hides it at once. A tap keeps the card, because
opening the prices is not a decision. Each step logs `remove_ads_card_shown`, `_opened` or `_dismissed`
with the `screen` it happened on.

Keep the card inside the scrolling list and away from the ad slot, and keep "support" out of its
wording: AdMob forbids [asking for support next to an ad](https://support.google.com/admob/answer/48182)
and [buttons that touch one](https://support.google.com/admob/answer/6275335).

## Ads & consent prompts
Banner ads (AdMob) sit in the app chrome on every non-fullscreen screen and load only once consent
is on record: `AndroidAdConsent.canRequestAds` on Android, `IosAdSlot.factory` on iOS. The consent
state is refreshed on every launch (`GdprHelper.init()` from `MainActivity`, `refreshConsent()` in
`MarsRoverApp.swift`), so a returning user gets ads at once. The prompts themselves — the UMP consent
form for EEA/UK users on both platforms, then App Tracking Transparency on iOS — wait for the
second rover the user opens, counted across sessions in `AppSettings` (`platform/ConsentPromptGate`,
opened by `RoversViewModel` on that tap and never at launch), so a first launch shows the rover
list and a whole first visit before any sheet. Ads wait for UMP only: on iOS they start as soon as
`canRequestAds` is true, so outside the EEA/UK the banner is up before ATT is asked. Until the user
allows tracking iOS gives the SDK no IDFA, the same as after a "no"; requests made after a "yes" carry
it. Google recommends loading ads only after the ATT answer, but one-rover users then never saw an
ad (SIR-69). The prompt order on iOS is fixed: UMP before ATT, where UMP requires a form
`MobileAds.start` comes after both, and both prompts need the app foreground-active. Debug builds force EEA geography
so the form is always testable; the `hideAds` launch argument (a Maestro run, see `.maestro/README.md`) skips the ads and
both prompts entirely.

About shows a "Privacy Settings" row while UMP reports that a privacy options entry point is required
(`privacyOptionsRequirementStatus`, EEA/UK users), so a user can change the recorded choice.
`platform/AdPrivacyOptions` links the row to the shell that presents the form: `GdprHelper` on Android,
`MarsRoverApp.swift` on iOS. Supporters skip the consent refresh, so they do not get the row.

On Android the Mobile Ads SDK starts lazily: `AdSlot` calls `AdMobSdk.initialize()` once consent
allows ads, and creates the `AdView` only after `AdMobSdk.initialized` turns true. Never start the SDK
in `Application.onCreate`, and never touch it on the main thread while it initializes. Its worker
thread brings up WebView, which waits on the main thread; a main-thread SDK call in that window
deadlocks into an ANR. Google's ad inspector triggered exactly that by launching the process straight
into the SDK's `OutOfContextTestingActivity` (Crashlytics `MarsRoverApplication$onCreate$7`, Pixel 8
Pro robots on release days). A failed banner load retries with backoff (30 s, doubling, capped at
10 min) in `RetainedBanner`, because the slot re-enters composition on every photo open/close and
would otherwise re-request each time. Most failures are `No fill` (code 3): AdMob had no ad, not a bug.

### Ad revenue reporting
Each banner reports to two places. Firebase gets the `ad_impression` event with its paid value
(`Tracker.trackAdImpression`). RevenueCat's Ads dashboard gets the load, display, click, revenue
and load-failure events through `data/support/RevenueCatAdEvents` (`mobileMain`). RevenueCat has no
AdMob adapter for Kotlin Multiplatform, so the Android slot calls it directly and
`BannerAdFactory.swift` reaches it through the `trackRevenueCatAd*` functions in `Main.ios.kt`.
The dashboard needs all five events: revenue alone shows money but no impressions, clicks or fill
rate. AdMob's response id is the impression id that joins them. The events also need AdMob's
"Impression-level ad revenue" setting turned on. Data from debug builds shows up under the
dashboard's "Sandbox data" toggle.
