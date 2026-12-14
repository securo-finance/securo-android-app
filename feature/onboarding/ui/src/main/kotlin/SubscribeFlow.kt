package com.usesecuro.feature.onboarding.ui

import com.usesecuro.core.common.account.AccountRules
import com.usesecuro.core.common.time.DayClock
import com.usesecuro.feature.onboarding.repositoryapi.Offer
import com.usesecuro.feature.onboarding.repositoryapi.OfferResult
import com.usesecuro.feature.onboarding.repositoryapi.SubscribeResult
import com.usesecuro.feature.onboarding.repositoryapi.SubscriptionStore
import com.usesecuro.feature.onboarding.ui.OnboardingUiState.AccountReady
import com.usesecuro.feature.onboarding.ui.OnboardingUiState.Email
import com.usesecuro.feature.onboarding.ui.OnboardingUiState.Plans
import com.usesecuro.feature.onboarding.ui.OnboardingUiState.Welcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.plus

/**
 * The steps from "Try it free" to an open account: plan, e-mail, the store's payment sheet, account
 * ready. Kept out of [OnboardingViewModel] so the sign-in steps and these read on their own.
 */
internal class SubscribeFlow(
    private val store: SubscriptionStore,
    private val dayClock: DayClock,
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<OnboardingUiState>,
) {
    /** The offer, once read; the welcome screen names its free days and the plans open at once. */
    private var offer: Offer? = null

    /** The free days of the offer, or 0 until it is read. */
    val trialDays: Int get() = offer?.trialDays ?: 0

    /** Reads the offer as the welcome screen opens, so the plans are there by the time they're tapped. */
    fun preload() {
        scope.launch {
            val loaded = (store.offer() as? OfferResult.Ready)?.offer ?: return@launch
            offer = loaded
            state.update { if (it is Welcome) it.copy(trialDays = loaded.trialDays) else it }
        }
    }

    fun onAction(action: OnboardingAction) {
        when (action) {
            OnboardingAction.StartSubscription -> openPlans()
            is OnboardingAction.PlanSelected -> update<Plans> { it.copy(selectedPlanId = action.planId) }
            is OnboardingAction.CycleSelected -> update<Plans> { it.copy(cycle = action.cycle) }
            OnboardingAction.ContinueToEmail -> update<Plans> { if (it.selectedPlan != null) Email(plans = it) else it }
            is OnboardingAction.EmailChanged -> update<Email> {
                if (it.isPaying) it else it.copy(email = action.email, invalid = false)
            }
            OnboardingAction.Pay -> pay()
            OnboardingAction.DismissPaymentProblem -> update<Email> { it.copy(emailTaken = false, paymentFailed = false) }
            OnboardingAction.Back -> state.update {
                when (it) {
                    is Plans -> Welcome(canSubscribe = true, trialDays = trialDays)
                    is Email -> if (it.isPaying) it else it.plans
                    else -> it
                }
            }
            else -> Unit
        }
    }

    private fun openPlans() {
        val known = offer
        if (known != null) {
            state.value = plansFor(known)
            return
        }
        state.value = Plans()
        scope.launch {
            val result = store.offer()
            state.update { current ->
                if (current !is Plans) return@update current
                when (result) {
                    is OfferResult.Ready -> plansFor(result.offer).also { offer = result.offer }
                    OfferResult.Unavailable -> current.copy(unavailable = true)
                }
            }
        }
    }

    /** The larger plan starts selected: it is the one most people who share money with someone need. */
    private fun plansFor(offer: Offer) = Plans(
        offer = offer,
        selectedPlanId = offer.plans.lastOrNull()?.id,
        firstCharge = dayClock.today().plus(DatePeriod(days = offer.trialDays)),
    )

    private fun pay() {
        val step = state.value as? Email ?: return
        if (step.isPaying) return
        val plan = step.plans.selectedPlan ?: return
        val email = step.email.trim()
        if (!AccountRules.isValidEmail(email)) {
            state.value = step.copy(invalid = true)
            return
        }
        state.value = step.copy(isPaying = true, emailTaken = false, paymentFailed = false)
        scope.launch {
            val result = store.subscribe(plan, step.plans.cycle, email)
            state.update { current ->
                if (current !is Email) return@update current
                when (result) {
                    is SubscribeResult.Subscribed ->
                        AccountReady(
                            email = result.email,
                            firstAccessToken = result.firstAccessToken,
                            passwordLinkLost = result.passwordLinkLost,
                        )
                    SubscribeResult.EmailTaken -> current.copy(isPaying = false, emailTaken = true)
                    SubscribeResult.Canceled -> current.copy(isPaying = false)
                    SubscribeResult.Failed -> current.copy(isPaying = false, paymentFailed = true)
                }
            }
        }
    }

    private inline fun <reified T : OnboardingUiState> update(crossinline transform: (T) -> OnboardingUiState) {
        state.update { current -> if (current is T) transform(current) else current }
    }
}
