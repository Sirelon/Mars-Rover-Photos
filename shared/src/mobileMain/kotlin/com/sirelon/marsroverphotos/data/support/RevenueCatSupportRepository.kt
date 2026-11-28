package com.sirelon.marsroverphotos.data.support

import com.revenuecat.purchases.kmp.LogLevel
import com.revenuecat.purchases.kmp.Purchases
import com.revenuecat.purchases.kmp.PurchasesConfiguration
import com.revenuecat.purchases.kmp.PurchasesDelegate
import com.revenuecat.purchases.kmp.ktx.awaitCustomerInfo
import com.revenuecat.purchases.kmp.ktx.awaitOfferings
import com.revenuecat.purchases.kmp.ktx.awaitPurchase
import com.revenuecat.purchases.kmp.ktx.awaitRestore
import com.revenuecat.purchases.kmp.ktx.awaitSyncPurchases
import com.revenuecat.purchases.kmp.models.CustomerInfo
import com.revenuecat.purchases.kmp.models.Package
import com.revenuecat.purchases.kmp.models.PurchasesError
import com.revenuecat.purchases.kmp.models.PurchasesErrorCode
import com.revenuecat.purchases.kmp.models.PurchasesException
import com.revenuecat.purchases.kmp.models.PurchasesTransactionException
import com.revenuecat.purchases.kmp.models.StoreProduct
import com.revenuecat.purchases.kmp.models.StoreTransaction
import com.sirelon.marsroverphotos.domain.repositories.SupportRepository
import com.sirelon.marsroverphotos.domain.support.RestoreResult
import com.sirelon.marsroverphotos.domain.support.StorePurchase
import com.sirelon.marsroverphotos.domain.support.SupportPurchaseResult
import com.sirelon.marsroverphotos.domain.support.SupportTier
import com.sirelon.marsroverphotos.domain.support.SupportTierKind
import com.sirelon.marsroverphotos.domain.support.purchasesToReport
import com.sirelon.marsroverphotos.domain.support.tipAdFreeUntil
import com.sirelon.marsroverphotos.platform.PlatformPreferences
import com.sirelon.marsroverphotos.platform.Tracker
import com.sirelon.marsroverphotos.utils.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock

/**
 * [SupportRepository] over the RevenueCat SDK (Play Billing on Android, StoreKit on iOS).
 *
 * Configures the SDK on construction, so the Koin `single` must be created early (the navigation
 * root injects it through `AdGateViewModel` on the first frame). [isAdFree] is seeded from the
 * SDK's on-disk customer cache — instant, no network — and then kept current by the SDK delegate,
 * which fires after every purchase, restore and background refresh.
 *
 * A reinstall gives RevenueCat a fresh anonymous app user id that owns nothing, so the first launch
 * on a device also syncs the store account's purchases once (`syncPurchases`, no store sign-in
 * prompt) and remembers that in [preferences]; a supporter who reinstalls never sees ads again.
 *
 * The current offering is fetched once per process behind a [Mutex]: every Nav3 entry builds its
 * own ViewModel, so without this the About row, the ad gate and the Support screen would each hit
 * the store. An empty result is not cached so a flaky launch retries on the next call.
 *
 * Every completed purchase is reported as `support_transaction`, once per store transaction, from
 * the customer-info update rather than the Support screen: promoted App Store purchases, payments
 * that clear later (Ask to Buy) and purchases that finish after the screen closed all land here.
 */
class RevenueCatSupportRepository(
    apiKey: String,
    private val isDebug: Boolean,
    private val scope: CoroutineScope,
    private val preferences: PlatformPreferences,
    private val tracker: Tracker,
) : SupportRepository {

    private companion object {
        const val TAG = "SupportRepository"
        const val AD_FREE_ENTITLEMENT = "ad_free"
        const val KEY_PURCHASES_SYNCED = "supportPurchasesSynced"
        const val KEY_TRACKING_SINCE = "supportTransactionsTrackedSince"
        const val KEY_REPORTED_TRANSACTIONS = "supportReportedTransactions"
        const val EVENT_TRANSACTION = "support_transaction"

        /** The store titles are "Support: Lunch" / "Tip: Coffee"; the screen already says "Support". */
        val TITLE_PREFIXES = listOf("Support: ", "Tip: ")

        /** The one package whose product is a consumable tip rather than an ad-free unlock. */
        const val TIP_PACKAGE = "support_small"

        /** The Coffee store product; its purchases give a time-limited ad-free window. */
        const val TIP_PRODUCT = "tip_coffee"

        const val TIER_UNAVAILABLE = "This tier isn't available right now."

        /** Google Play appends " (App Name)" to every product title. */
        val PLAY_APP_NAME_SUFFIX = Regex("""\s*\([^)]*\)\s*$""")
    }

    private val _isAdFree = MutableStateFlow<Boolean?>(null)
    override val isAdFree: StateFlow<Boolean?> = _isAdFree.asStateFlow()

    /** Flips ad-free off when the Coffee window ends while the app is running. */
    private var tipExpiryJob: Job? = null

    private val offeringMutex = Mutex()
    private var cachedPackages: List<Package>? = null

    /** Purchases older than this install's first launch with tracking are history, not news. */
    private val trackingSinceMillis: Long =
        preferences.getLong(KEY_TRACKING_SINCE, 0L).takeIf { it > 0 }
            ?: Clock.System.now().toEpochMilliseconds().also { preferences.setLong(KEY_TRACKING_SINCE, it) }

    init {
        if (!Purchases.isConfigured) {
            Purchases.logLevel = if (isDebug) LogLevel.DEBUG else LogLevel.WARN
            Purchases.configure(PurchasesConfiguration.Builder(apiKey).build())
        }
        Purchases.sharedInstance.delegate = object : PurchasesDelegate {
            override fun onCustomerInfoUpdated(customerInfo: CustomerInfo) = apply(customerInfo)

            // App Store promoted purchases started from the store page: let them proceed; the
            // delegate above picks up the resulting entitlement.
            override fun onPurchasePromoProduct(
                product: StoreProduct,
                startPurchase: (
                    onError: (error: PurchasesError, userCancelled: Boolean) -> Unit,
                    onSuccess: (storeTransaction: StoreTransaction, customerInfo: CustomerInfo) -> Unit,
                ) -> Unit,
            ) {
                startPurchase({ error, _ -> Logger.w(TAG) { "Promo purchase failed: ${error.message}" } }, { _, _ -> })
            }
        }
        scope.launch {
            runCatching { Purchases.sharedInstance.awaitCustomerInfo() }
                .onSuccess(::apply)
                .onFailure {
                    Logger.w(TAG) { "Customer info unavailable at start: ${it.message}" }
                    // Unknown is not "supporter": ads stay on until a purchase or restore says otherwise.
                    _isAdFree.compareAndSet(null, false)
                }
            syncPurchasesOnce()
        }
    }

    /**
     * One sync per install, and only when the cached customer owns nothing: a supporter's new
     * anonymous id gets aliased to the one that bought the tier. Failures (offline) retry on the
     * next launch; RevenueCat only warns against syncing on *every* launch.
     */
    private suspend fun syncPurchasesOnce() {
        if (preferences.getBoolean(KEY_PURCHASES_SYNCED, false)) return
        if (_isAdFree.value == true) {
            preferences.setBoolean(KEY_PURCHASES_SYNCED, true)
            return
        }
        runCatching { Purchases.sharedInstance.awaitSyncPurchases() }
            .onSuccess {
                apply(it)
                preferences.setBoolean(KEY_PURCHASES_SYNCED, true)
                Logger.d(TAG) { "Purchases synced after install; adFree=${_isAdFree.value}" }
            }
            .onFailure { Logger.w(TAG) { "Purchase sync after install failed: ${it.message}" } }
    }

    // Cheapest first: the dashboard's package order is not something the UI should depend on.
    override suspend fun tiers(): List<SupportTier> =
        packages().sortedBy { it.storeProduct.price.amountMicros }.map { it.toTier() }

    override suspend fun purchase(tierId: String): SupportPurchaseResult {
        val pkg = packages().firstOrNull { it.storeProduct.id == tierId }
            ?: return SupportPurchaseResult.Failure(TIER_UNAVAILABLE, code = "TierMissing")
        return try {
            val result = Purchases.sharedInstance.awaitPurchase(packageToPurchase = pkg)
            apply(result.customerInfo)
            SupportPurchaseResult.Success
        } catch (e: PurchasesTransactionException) {
            if (e.userCancelled) SupportPurchaseResult.Cancelled else e.toFailure(tierId)
        } catch (e: PurchasesException) {
            e.toFailure(tierId)
        }
    }

    private suspend fun PurchasesException.toFailure(tierId: String): SupportPurchaseResult {
        Logger.w(TAG) { "Purchase of $tierId failed: $code $underlyingErrorMessage" }
        return when (code) {
            PurchasesErrorCode.PurchaseCancelledError -> SupportPurchaseResult.Cancelled
            // The store account already owns it (e.g. bought on another device): that is a restore.
            PurchasesErrorCode.ProductAlreadyPurchasedError -> {
                runCatching { Purchases.sharedInstance.awaitRestore() }.onSuccess(::apply)
                if (_isAdFree.value == true) {
                    SupportPurchaseResult.Success
                } else {
                    SupportPurchaseResult.Failure(
                        message = "This store account already owns it, but it couldn't be restored. Try Restore purchases.",
                        code = code.name,
                    )
                }
            }
            else -> SupportPurchaseResult.Failure(message = code.userMessage(), code = code.name)
        }
    }

    private fun PurchasesErrorCode.userMessage(): String = when (this) {
        PurchasesErrorCode.StoreProblemError,
        PurchasesErrorCode.NetworkError,
        PurchasesErrorCode.UnknownBackendError -> "The store didn't respond. Nothing was charged — try again in a moment."
        PurchasesErrorCode.PurchaseNotAllowedError,
        PurchasesErrorCode.InsufficientPermissionsError -> "Purchases aren't allowed on this device."
        PurchasesErrorCode.PaymentPendingError -> "Your payment is pending. Ads switch off once the store confirms it."
        PurchasesErrorCode.ProductNotAvailableForPurchaseError -> TIER_UNAVAILABLE
        else -> "The purchase didn't go through — nothing was charged."
    }

    override suspend fun restore(): RestoreResult {
        val info = try {
            Purchases.sharedInstance.awaitRestore()
        } catch (e: PurchasesException) {
            Logger.w(TAG) { "Restore failed: ${e.message}" }
            return RestoreResult.Failed
        }
        apply(info)
        return if (_isAdFree.value == true) RestoreResult.Restored else RestoreResult.NothingToRestore
    }

    /**
     * Ad-free is the `ad_free` entitlement (Lunch or more, permanent) or an open Coffee window.
     * Coffee is kept off the entitlement on purpose: RevenueCat would report it as unlocked forever.
     */
    private fun apply(customerInfo: CustomerInfo) {
        reportNewPurchases(customerInfo)
        val owned = customerInfo.entitlements.active.containsKey(AD_FREE_ENTITLEMENT)
        val tipUntil = tipAdFreeUntil(
            customerInfo.nonSubscriptionTransactions
                .filter { it.productIdentifier == TIP_PRODUCT }
                .map { it.purchaseDateMillis },
        )
        val remaining = (tipUntil ?: 0L) - Clock.System.now().toEpochMilliseconds()
        _isAdFree.value = owned || remaining > 0
        tipExpiryJob?.cancel()
        if (!owned && remaining > 0) {
            tipExpiryJob = scope.launch {
                delay(remaining)
                apply(customerInfo)
            }
        }
    }

    private fun reportNewPurchases(customerInfo: CustomerInfo) {
        val reported = preferences.getString(KEY_REPORTED_TRANSACTIONS, "").split(',').filterTo(mutableSetOf()) { it.isNotEmpty() }
        val owned = customerInfo.nonSubscriptionTransactions.map {
            StorePurchase(it.transactionIdentifier, it.productIdentifier, it.purchaseDateMillis)
        }
        val fresh = purchasesToReport(owned, reported, trackingSinceMillis)
        if (fresh.isEmpty()) return
        preferences.setString(KEY_REPORTED_TRANSACTIONS, (reported + fresh.map { it.transactionId }).joinToString(","))
        fresh.forEach { purchase ->
            tracker.trackEvent(
                EVENT_TRANSACTION,
                buildMap {
                    put("product", purchase.productId)
                    put("kind", if (purchase.productId == TIP_PRODUCT) "tip" else "ad_free")
                    // Debug builds buy from RevenueCat's Test Store; keep them out of revenue counts.
                    if (isDebug) put("test_store", "true")
                },
            )
        }
    }

    private suspend fun packages(): List<Package> = offeringMutex.withLock {
        cachedPackages ?: fetchPackages().also { if (it.isNotEmpty()) cachedPackages = it }
    }

    private suspend fun fetchPackages(): List<Package> = try {
        Purchases.sharedInstance.awaitOfferings().current?.availablePackages.orEmpty()
    } catch (e: PurchasesException) {
        Logger.w(TAG) { "Offerings unavailable: ${e.error.code} ${e.underlyingErrorMessage}" }
        emptyList()
    }

    private fun Package.toTier() = SupportTier(
        id = storeProduct.id,
        packageId = identifier,
        kind = if (identifier == TIP_PACKAGE) SupportTierKind.TIP else SupportTierKind.AD_FREE,
        title = TITLE_PREFIXES.fold(storeProduct.title.replace(PLAY_APP_NAME_SUFFIX, "")) { t, p -> t.removePrefix(p) }.trim(),
        price = storeProduct.price.formatted,
    )
}
