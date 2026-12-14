package com.usesecuro.feature.onboarding.testing

import com.usesecuro.feature.onboarding.repositoryapi.BillingCycle
import com.usesecuro.feature.onboarding.repositoryapi.CurrentSubscription
import com.usesecuro.feature.onboarding.repositoryapi.Offer
import com.usesecuro.feature.onboarding.repositoryapi.OfferPlan
import com.usesecuro.feature.onboarding.repositoryapi.OfferResult
import com.usesecuro.feature.onboarding.repositoryapi.PlanPrice
import com.usesecuro.feature.onboarding.repositoryapi.SubscribeResult
import com.usesecuro.feature.onboarding.repositoryapi.SubscriptionStore
import kotlinx.coroutines.CompletableDeferred

/** Test double for [SubscriptionStore]. Set the `next*` results before exercising the code. */
class FakeSubscriptionStore : SubscriptionStore {

    override val manageUrl: String = "https://store.example/subscriptions"

    var nextOffer: OfferResult = OfferResult.Ready(SampleOffer)
    var nextSubscribeResult: SubscribeResult? = null
    var nextCurrent: CurrentSubscription = CurrentSubscription.None

    /** When set, the purchase waits for it, so a test can look at the "paying" state. */
    var subscribeGate: CompletableDeferred<Unit>? = null

    /** Every purchase started: plan id, cycle and e-mail. */
    val purchases = mutableListOf<Triple<String, BillingCycle, String>>()

    override suspend fun offer(): OfferResult = nextOffer

    override suspend fun current(): CurrentSubscription = nextCurrent

    override suspend fun subscribe(plan: OfferPlan, cycle: BillingCycle, email: String): SubscribeResult {
        purchases += Triple(plan.id, cycle, email)
        subscribeGate?.await()
        return nextSubscribeResult ?: SubscribeResult.Subscribed(email)
    }

    companion object {
        /** The personal plans at the site's prices, with the 33-day trial. */
        val SampleOffer = Offer(
            trialDays = 33,
            plans = listOf(
                OfferPlan(
                    id = "essencial",
                    name = "Securo Essencial",
                    monthly = PlanPrice(BillingCycle.MONTHLY, "R$ 35,00", "R$ 35,00"),
                    annual = PlanPrice(BillingCycle.ANNUAL, "R$ 360,00", "R$ 30,00"),
                    annualSavingsPercent = 14,
                ),
                OfferPlan(
                    id = "completo",
                    name = "Securo Completo",
                    monthly = PlanPrice(BillingCycle.MONTHLY, "R$ 75,00", "R$ 75,00"),
                    annual = PlanPrice(BillingCycle.ANNUAL, "R$ 780,00", "R$ 65,00"),
                    annualSavingsPercent = 13,
                ),
            ),
        )
    }
}
