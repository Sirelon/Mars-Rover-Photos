import Foundation
import GoogleMobileAds
import UIKit
import shared

/// Swift implementation of the Kotlin `AdBannerFactory` interface declared in the shared module.
/// Builds a `BannerView` configured with the production ad unit and presents it inside the
/// Compose `AdSlot` via the `UIKitView` interop.
final class BannerAdFactoryImpl: NSObject, AdBannerFactory, BannerViewDelegate {

    // MARK: - Production ad unit IDs
    // App ID registered in Info.plist: ca-app-pub-7516059448019339~1086903880

    /// Banner shown alongside list / grid screens (rovers, favorites, popular, about).
    private static let bannerListUnitID = "ca-app-pub-7516059448019339/7887281803"

    private static let adFormat = "banner"

    /// Wait after the first failed load; doubles with each further failure in a row.
    private static let retryBaseSeconds: TimeInterval = 30

    /// Longest wait between retries, so a long session still gets an ad once fill comes back.
    private static let retryMaxSeconds: TimeInterval = 10 * 60

    /// Caps the doubling exponent: 30 s x 2^5 already passes `retryMaxSeconds`.
    private static let retryMaxDoublings = 5

    /// Failed loads in a row; drives the retry backoff. Reset when an ad loads.
    private var failuresInARow = 0

    /// Time before which a failed banner does not ask again. The slot re-enters on every photo
    /// the user opens and closes, and without a wait each re-entry would be a new request.
    private var retryNotBefore = Date.distantPast

    /// The banner outlives the Compose slot that shows it.
    ///
    /// `AdSlot` is navigation chrome, so it leaves composition every time a fullscreen destination
    /// collapses the chrome — on this app's hottest path, every photo opened and closed. Letting
    /// the view go there discards an impression that has already been paid for and makes the
    /// chrome come back to an empty slot and a fresh request, so the loaded banner is kept here
    /// and handed back on re-attach. Keyed by width, so rotating still gets a correctly sized one.
    private var retained: [Int: BannerView] = [:]

    /// Widths whose banner has a request in flight or an ad loaded. A failed load drops out again
    /// so the next attach retries, instead of leaving the slot empty for the rest of the session.
    private var requested: Set<Int> = []

    func createBanner(widthPoints: Double) -> UIView {
        let key = Int(widthPoints.rounded())
        let banner = retained[key] ?? makeBanner(widthPoints: widthPoints, key: key)

        // Compose is re-attaching it, and whichever controller it was created against may be gone.
        banner.removeFromSuperview()
        banner.rootViewController = UIApplication.shared.topMostViewController()

        if !requested.contains(key) && Date() >= retryNotBefore {
            requested.insert(key)
            banner.load(Request())
        }
        return banner
    }

    private func makeBanner(widthPoints: Double, key: Int) -> BannerView {
        let size = currentOrientationAnchoredAdaptiveBanner(width: CGFloat(widthPoints))
        let banner = BannerView(adSize: size)
        // The current single AdSlot placement lives in the main navigation shell,
        // shown alongside list/grid screens — use the List unit.
        banner.adUnitID = Self.bannerListUnitID
        banner.delegate = self
        banner.paidEventHandler = { [weak banner] adValue in
            let precision = Self.precisionName(adValue.precision)
            // The only report of what an impression was actually worth for this user and session;
            // the AdMob console breaks revenue down by day and ad unit, and no further.
            Main_iosKt.trackAdImpression(
                adSource: banner.flatMap(Self.networkName) ?? "unknown",
                adFormat: Self.adFormat,
                adUnitName: Self.bannerListUnitID,
                value: adValue.value.doubleValue,
                currencyCode: adValue.currencyCode,
                precision: precision
            )
            // iOS reports a decimal amount; RevenueCat takes micros, as Android reports them.
            let micros = adValue.value.multiplying(byPowerOf10: 6)
            Main_iosKt.trackRevenueCatAdRevenue(
                adUnitId: Self.bannerListUnitID,
                networkName: banner.flatMap(Self.networkName),
                impressionId: banner.map(Self.impressionId) ?? "",
                revenueMicros: micros.int64Value,
                currency: adValue.currencyCode,
                precision: precision
            )
        }
        retained[key] = banner
        return banner
    }

    private static func precisionName(_ precision: AdValuePrecision) -> String {
        switch precision {
        case .estimated: return "estimated"
        case .publisherProvided: return "publisher_provided"
        case .precise: return "precise"
        default: return "unknown"
        }
    }

    private func key(of bannerView: BannerView) -> Int? {
        retained.first { $0.value === bannerView }?.key
    }

    private static func networkName(_ bannerView: BannerView) -> String? {
        bannerView.responseInfo?.loadedAdNetworkResponseInfo?.adSourceName
    }

    /// AdMob's id for the loaded response: one per ad, so RevenueCat can join its events.
    private static func impressionId(_ bannerView: BannerView) -> String {
        bannerView.responseInfo?.responseIdentifier ?? ""
    }

    // MARK: - BannerViewDelegate

    func bannerViewDidReceiveAd(_ bannerView: BannerView) {
        failuresInARow = 0
        retryNotBefore = .distantPast
        Main_iosKt.trackAdEvent(event: "ad_loaded", params: ["ad_format": Self.adFormat])
        Main_iosKt.trackRevenueCatAdLoaded(
            adUnitId: Self.bannerListUnitID,
            networkName: Self.networkName(bannerView),
            impressionId: Self.impressionId(bannerView)
        )
    }

    func bannerViewDidRecordImpression(_ bannerView: BannerView) {
        Main_iosKt.trackRevenueCatAdDisplayed(
            adUnitId: Self.bannerListUnitID,
            networkName: Self.networkName(bannerView),
            impressionId: Self.impressionId(bannerView)
        )
    }

    func bannerViewDidRecordClick(_ bannerView: BannerView) {
        Main_iosKt.trackRevenueCatAdOpened(
            adUnitId: Self.bannerListUnitID,
            networkName: Self.networkName(bannerView),
            impressionId: Self.impressionId(bannerView)
        )
    }

    func bannerView(_ bannerView: BannerView, didFailToReceiveAdWithError error: Error) {
        if let key = key(of: bannerView) {
            requested.remove(key)
        }
        let doublings = min(failuresInARow, Self.retryMaxDoublings)
        failuresInARow += 1
        let wait = min(Self.retryBaseSeconds * pow(2, Double(doublings)), Self.retryMaxSeconds)
        retryNotBefore = Date().addingTimeInterval(wait)
        let nsError = error as NSError
        Main_iosKt.trackRevenueCatAdFailedToLoad(
            adUnitId: Self.bannerListUnitID,
            errorCode: Int32(truncatingIfNeeded: nsError.code)
        )
        Main_iosKt.trackAdEvent(
            event: "ad_load_failed",
            params: [
                "ad_format": Self.adFormat,
                "error_code": String(nsError.code),
                // GA4 truncates string params at 100 characters, and the head carries the cause.
                "reason": String(nsError.localizedDescription.prefix(100)),
            ]
        )
    }
}

private extension UIApplication {
    /// Best-effort lookup of the topmost UIViewController, mirroring the pattern used by
    /// `IosImageOperations` when presenting the share sheet.
    func topMostViewController() -> UIViewController? {
        let scene = connectedScenes
            .compactMap { $0 as? UIWindowScene }
            .first { $0.activationState == .foregroundActive }
            ?? connectedScenes.compactMap { $0 as? UIWindowScene }.first
        guard var top = scene?.keyWindow?.rootViewController else { return nil }
        while let presented = top.presentedViewController {
            top = presented
        }
        return top
    }
}
