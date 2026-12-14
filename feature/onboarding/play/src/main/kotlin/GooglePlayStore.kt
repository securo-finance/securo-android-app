package com.usesecuro.feature.onboarding.play

import android.content.Context
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.ProductDetails.RecurrenceMode
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.resume

/** [PlayStore] on the Google Play Billing Library. */
internal class GooglePlayStore(context: Context) : PlayStore {

    /** The purchase the payment sheet is open for; Play answers it through the client's listener. */
    private var pending: CompletableDeferred<PlayPurchase>? = null
    private val buying = Mutex()
    private val details = mutableMapOf<String, ProductDetails>()

    private val client: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener { result, purchases -> pending?.complete(outcomeOf(result, purchases)) }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    override suspend fun basePlans(productIds: List<String>, trialOfferId: String?): List<PlayBasePlan> {
        if (productIds.isEmpty() || !connect()) return emptyList()
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                productIds.map {
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(it)
                        .setProductType(BillingClient.ProductType.SUBS)
                        .build()
                },
            )
            .build()
        val result = client.queryProductDetails(params)
        if (result.billingResult.responseCode != BillingResponseCode.OK) return emptyList()
        return result.productDetailsList.orEmpty().flatMap { product ->
            details[product.productId] = product
            product.subscriptionOfferDetails.orEmpty()
                .groupBy { it.basePlanId }
                .mapNotNull { (basePlanId, offers) ->
                    // Play lists only the offers this person can take: the trial when they never had one.
                    val chosen = offers.firstOrNull { trialOfferId != null && it.offerId == trialOfferId }
                        ?: offers.firstOrNull { it.offerId == null }
                        ?: return@mapNotNull null
                    val recurring = chosen.pricingPhases.pricingPhaseList
                        .lastOrNull { it.recurrenceMode == RecurrenceMode.INFINITE_RECURRING }
                        ?: return@mapNotNull null
                    PlayBasePlan(
                        productId = product.productId,
                        basePlanId = basePlanId,
                        formattedPrice = recurring.formattedPrice,
                        priceMicros = recurring.priceAmountMicros,
                        currencyCode = recurring.priceCurrencyCode,
                        trialOfferId = chosen.offerId,
                    )
                }
        }
    }

    override suspend fun buy(plan: PlayBasePlan, accountId: String): PlayPurchase = buying.withLock {
        val activity = ForegroundActivity.current ?: return PlayPurchase.Failed
        val product = details[plan.productId] ?: return PlayPurchase.Failed
        val offer = product.subscriptionOfferDetails.orEmpty()
            .firstOrNull { it.basePlanId == plan.basePlanId && it.offerId == plan.trialOfferId }
            ?: return PlayPurchase.Failed
        if (!connect()) return PlayPurchase.Failed
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(product)
                        .setOfferToken(offer.offerToken)
                        .build(),
                ),
            )
            .setObfuscatedAccountId(accountId)
            .build()
        val answer = CompletableDeferred<PlayPurchase>()
        pending = answer
        try {
            val launched = client.launchBillingFlow(activity, params)
            if (launched.responseCode != BillingResponseCode.OK) return outcomeOf(launched, null)
            answer.await()
        } finally {
            pending = null
        }
    }

    override suspend fun unconfirmed(): List<String> = subscriptions().orEmpty()
        .filter { it.purchaseState == Purchase.PurchaseState.PURCHASED && !it.isAcknowledged }
        .map { it.purchaseToken }

    override suspend fun owned(): List<PlayOwned>? = subscriptions()
        ?.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
        ?.map { purchase ->
            PlayOwned(
                productIds = purchase.productsList.map { it.productId },
                autoRenewing = purchase.productsList.any { it.isAutoRenewing == true },
                confirmed = purchase.isAcknowledged,
            )
        }

    /** Play's current subscriptions (active, in grace or cancelled until the period ends). */
    private suspend fun subscriptions(): List<Purchase>? {
        if (!connect()) return null
        val params = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()
        val result = client.queryPurchasesAsync(params)
        if (result.billingResult.responseCode != BillingResponseCode.OK) return null
        return result.purchasesList
    }

    private suspend fun connect(): Boolean {
        if (client.isReady) return true
        return suspendCancellableCoroutine { continuation ->
            client.startConnection(
                object : BillingClientStateListener {
                    override fun onBillingSetupFinished(result: BillingResult) {
                        if (continuation.isActive) continuation.resume(result.responseCode == BillingResponseCode.OK)
                    }

                    override fun onBillingServiceDisconnected() {
                        if (continuation.isActive) continuation.resume(false)
                    }
                },
            )
        }
    }

    private fun outcomeOf(result: BillingResult, purchases: List<Purchase>?): PlayPurchase = when (result.responseCode) {
        BillingResponseCode.OK -> {
            val purchase = purchases?.firstOrNull()
            when (purchase?.purchaseState) {
                Purchase.PurchaseState.PURCHASED -> PlayPurchase.Bought(purchase.purchaseToken)
                Purchase.PurchaseState.PENDING -> PlayPurchase.Pending
                else -> PlayPurchase.Failed
            }
        }
        BillingResponseCode.USER_CANCELED -> PlayPurchase.Canceled
        else -> PlayPurchase.Failed
    }
}
