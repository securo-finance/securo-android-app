package com.usesecuro.feature.onboarding.play

/**
 * One way Google Play sells a plan: a base plan of a subscription, with the offer this person can
 * take on it (the free trial when they never had one, else the base plan itself).
 *
 * @property formattedPrice the recurring price, formatted by Play in the person's currency.
 * @property trialOfferId the offer picked, or null when it is the base plan with no trial.
 */
internal data class PlayBasePlan(
    val productId: String,
    val basePlanId: String,
    val formattedPrice: String,
    val priceMicros: Long,
    val currencyCode: String,
    val trialOfferId: String?,
)

internal sealed interface PlayPurchase {
    /** Play took the payment (or started the free trial); the site still has to confirm it. */
    data class Bought(val purchaseToken: String) : PlayPurchase

    data object Canceled : PlayPurchase

    /** Waiting for a payment that clears later (cash, bank slip): no account is opened yet. */
    data object Pending : PlayPurchase
    data object Failed : PlayPurchase
}

/**
 * A subscription Play holds for the Google account on this phone.
 *
 * @property confirmed the site acknowledged it, so an account was opened for it.
 */
internal data class PlayOwned(
    val productIds: List<String>,
    val autoRenewing: Boolean,
    val confirmed: Boolean,
)

/** What the app asks of Google Play. Kept narrow so the selling logic is tested without Play. */
internal interface PlayStore {
    /**
     * The base plans of [productIds] this person can buy, each with [trialOfferId] when Play offers
     * it to them. Empty when Play can't be reached.
     */
    suspend fun basePlans(productIds: List<String>, trialOfferId: String?): List<PlayBasePlan>

    /** Opens Play's payment sheet for [plan], tagging the purchase with [accountId]. */
    suspend fun buy(plan: PlayBasePlan, accountId: String): PlayPurchase

    /**
     * Tokens of subscriptions Play charged (or whose trial started) that nobody acknowledged yet: the
     * site never confirmed them, so no account was opened. Play refunds them by itself after a few
     * days. Empty when Play can't be reached.
     */
    suspend fun unconfirmed(): List<String>

    /** The subscriptions Play holds and charges for; `null` when Play can't be reached. */
    suspend fun owned(): List<PlayOwned>?
}
