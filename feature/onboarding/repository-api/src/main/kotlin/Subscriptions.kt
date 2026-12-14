package com.usesecuro.feature.onboarding.repositoryapi

/** How often a plan is charged. */
enum class BillingCycle { MONTHLY, ANNUAL }

/**
 * One way to pay for a plan, as the store sells it.
 *
 * @property price what each charge costs, already formatted by the store in the person's currency.
 * @property pricePerMonth the same price spread per month (equal to [price] on [BillingCycle.MONTHLY]).
 */
data class PlanPrice(
    val cycle: BillingCycle,
    val price: String,
    val pricePerMonth: String,
)

/**
 * A plan of the hosted Securo.
 *
 * @property id the plan id the site uses (`essencial`, `completo`).
 * @property annualSavingsPercent how much less the annual plan costs per month than the monthly one.
 */
data class OfferPlan(
    val id: String,
    val name: String,
    val monthly: PlanPrice,
    val annual: PlanPrice,
    val annualSavingsPercent: Int,
) {
    fun price(cycle: BillingCycle): PlanPrice = if (cycle == BillingCycle.ANNUAL) annual else monthly
}

/**
 * What someone without an account is offered. The site decides it (`GET /api/offer`), so a longer
 * trial or a new plan reaches the app without a new build.
 *
 * @property trialDays days of free use before the first charge; 0 charges at once.
 */
data class Offer(
    val trialDays: Int,
    val plans: List<OfferPlan>,
)

sealed interface OfferResult {
    data class Ready(val offer: Offer) : OfferResult
    data object Unavailable : OfferResult
}

sealed interface SubscribeResult {
    /**
     * Paid (or trial started) and the account was opened for [email].
     *
     * @property firstAccessToken the token that sets the account's first password, when the site hands
     * it back so the password is chosen in the app; `null` when the link went to [email] instead.
     * @property passwordLinkLost no link here and none e-mailed: an earlier answer carried it and was
     * lost on the way, so the password is set with "forgot password" when signing in.
     */
    data class Subscribed(
        val email: String,
        val firstAccessToken: String? = null,
        val passwordLinkLost: Boolean = false,
    ) : SubscribeResult {
        /** Never print the token: whoever holds it can take the account until it is used. */
        override fun toString(): String =
            "Subscribed(email=$email, firstAccessToken=${firstAccessToken?.let { "***" }}, passwordLinkLost=$passwordLinkLost)"
    }

    /** The e-mail already has an account. The purchase was not confirmed, so the store refunds it. */
    data object EmailTaken : SubscribeResult

    /** The person closed the store's payment sheet. */
    data object Canceled : SubscribeResult
    data object Failed : SubscribeResult
}

/**
 * A subscription the store holds for the person signed in to the store on this phone.
 *
 * @property planName the plan's name as the site sells it; `null` when the site couldn't be asked.
 * @property renews `false` once the person cancelled it: it still runs until the end of the paid
 * period, then the hosted account is suspended.
 * @property manageUrl the store's page for this subscription: cancel, change plan, payment method.
 */
data class StoreSubscription(
    val planName: String?,
    val renews: Boolean,
    val manageUrl: String,
)

sealed interface CurrentSubscription {
    data class Active(val subscription: StoreSubscription) : CurrentSubscription

    /** The store holds none for this phone's store account: paid on the site, or on another account. */
    data object None : CurrentSubscription

    /** The store couldn't be asked (no store app, offline). */
    data object Unknown : CurrentSubscription
}

/**
 * Selling the hosted Securo through an app store. Only builds sold in a store have one; the others
 * only sign in.
 */
interface SubscriptionStore {
    /**
     * The store's own page where the person renews or manages their subscription (a lapsed one
     * suspends the account). The store keeps the payment, so renewing happens there, not in the app.
     */
    val manageUrl: String

    suspend fun offer(): OfferResult

    /** The subscription this store charges for, as the store tells it to this phone. */
    suspend fun current(): CurrentSubscription

    /** Opens the store's payment sheet for [plan] on [cycle], then opens the account for [email]. */
    suspend fun subscribe(plan: OfferPlan, cycle: BillingCycle, email: String): SubscribeResult
}
