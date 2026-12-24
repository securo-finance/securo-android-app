package com.usesecuro.feature.onboarding.ui

import com.usesecuro.core.common.time.DayClock
import com.usesecuro.core.testing.files.FakeDocumentFiles
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.auth.repositoryapi.SignInResult
import com.usesecuro.feature.onboarding.repositoryapi.BillingCycle
import com.usesecuro.feature.onboarding.repositoryapi.ConnectionError
import com.usesecuro.feature.onboarding.repositoryapi.FirstPasswordResult
import com.usesecuro.feature.onboarding.repositoryapi.OfferResult
import com.usesecuro.feature.onboarding.repositoryapi.SubscribeResult
import com.usesecuro.feature.auth.testing.FakeAuthRepository
import com.usesecuro.feature.onboarding.testing.FakeOnboardingRepository
import com.usesecuro.feature.onboarding.testing.FakeSubscriptionStore
import com.usesecuro.feature.onboarding.ui.OnboardingUiState.AccountReady
import com.usesecuro.feature.onboarding.ui.OnboardingUiState.Email
import com.usesecuro.feature.onboarding.ui.OnboardingUiState.Plans
import com.usesecuro.feature.onboarding.ui.OnboardingUiState.Welcome
import kotlinx.coroutines.CompletableDeferred
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.Optional

class SubscribeFlowTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeOnboardingRepository()
    private val store = FakeSubscriptionStore()
    private val auth = FakeAuthRepository()
    private val today = LocalDate(2026, 12, 14)

    private fun viewModel(
        server: String = "https://homolog.usesecuro.com",
        withStore: Boolean = true,
    ) = OnboardingViewModel(
        repository,
        FakeDocumentFiles(),
        DefaultServer.from(server),
        if (withStore) Optional.of(store) else Optional.empty(),
        DayClock { today },
        auth,
        { false },
    )

    private fun OnboardingViewModel.toEmail(email: String = "ana@example.com"): OnboardingViewModel = apply {
        onAction(OnboardingAction.StartSubscription)
        onAction(OnboardingAction.ContinueToEmail)
        onAction(OnboardingAction.EmailChanged(email))
    }

    @Test
    fun buildWithoutStoreOnlySignsIn() {
        val vm = viewModel(withStore = false)

        assertEquals(Welcome(), vm.uiState.value)
        vm.onAction(OnboardingAction.StartSubscription)
        assertEquals(Welcome(), vm.uiState.value)
    }

    @Test
    fun welcomeNamesTheFreeDaysOfTheOffer() {
        assertEquals(Welcome(canSubscribe = true, trialDays = 33), viewModel().uiState.value)
    }

    @Test
    fun plansOpenWithLargerPlanAnnualAndFirstChargeDate() {
        val vm = viewModel()

        vm.onAction(OnboardingAction.StartSubscription)

        val plans = vm.uiState.value as Plans
        assertEquals("completo", plans.selectedPlanId)
        assertEquals(BillingCycle.ANNUAL, plans.cycle)
        assertEquals(LocalDate(2027, 1, 16), plans.firstCharge)
    }

    @Test
    fun choosingPlanAndCycleCarriesToThePurchase() {
        val vm = viewModel()
        vm.onAction(OnboardingAction.StartSubscription)
        vm.onAction(OnboardingAction.PlanSelected("essencial"))
        vm.onAction(OnboardingAction.CycleSelected(BillingCycle.MONTHLY))
        vm.onAction(OnboardingAction.ContinueToEmail)
        vm.onAction(OnboardingAction.EmailChanged(" ana@example.com "))

        vm.onAction(OnboardingAction.Pay)

        assertEquals(listOf(Triple("essencial", BillingCycle.MONTHLY, "ana@example.com")), store.purchases)
        assertEquals(AccountReady(email = "ana@example.com"), vm.uiState.value)
    }

    @Test
    fun invalidEmailNeverOpensThePaymentSheet() {
        val vm = viewModel().toEmail("ana@")

        vm.onAction(OnboardingAction.Pay)

        assertTrue((vm.uiState.value as Email).invalid)
        assertTrue(store.purchases.isEmpty())
        // Typing again clears the error.
        vm.onAction(OnboardingAction.EmailChanged("ana@example.com"))
        assertEquals(false, (vm.uiState.value as Email).invalid)
    }

    @Test
    fun emailStepLocksWhilePaying() {
        val vm = viewModel().toEmail()
        store.subscribeGate = CompletableDeferred()

        vm.onAction(OnboardingAction.Pay)
        assertTrue((vm.uiState.value as Email).isPaying)
        vm.onAction(OnboardingAction.Back)
        vm.onAction(OnboardingAction.EmailChanged("other@example.com"))
        vm.onAction(OnboardingAction.Pay)
        assertEquals("ana@example.com", (vm.uiState.value as Email).email)
        assertEquals(1, store.purchases.size)

        store.subscribeGate!!.complete(Unit)
        assertEquals(AccountReady(email = "ana@example.com"), vm.uiState.value)
    }

    @Test
    fun takenEmailOffersToSignInToIt() {
        val vm = viewModel().toEmail()
        store.nextSubscribeResult = SubscribeResult.EmailTaken

        vm.onAction(OnboardingAction.Pay)
        assertTrue((vm.uiState.value as Email).emailTaken)

        vm.onAction(OnboardingAction.SignInToDefaultServer)
        assertEquals(OnboardingUiState.Completed, vm.uiState.value)
    }

    @Test
    fun takenEmailCanBeChanged() {
        val vm = viewModel().toEmail()
        store.nextSubscribeResult = SubscribeResult.EmailTaken
        vm.onAction(OnboardingAction.Pay)

        vm.onAction(OnboardingAction.DismissPaymentProblem)

        val step = vm.uiState.value as Email
        assertEquals(false, step.emailTaken)
        assertEquals("ana@example.com", step.email)
    }

    @Test
    fun closingThePaymentSheetKeepsTheEmailStepQuietly() {
        val vm = viewModel().toEmail()
        store.nextSubscribeResult = SubscribeResult.Canceled

        vm.onAction(OnboardingAction.Pay)

        val step = vm.uiState.value as Email
        assertEquals(false, step.isPaying)
        assertEquals(false, step.paymentFailed)
    }

    @Test
    fun failedPaymentSaysSoAndCanBeTriedAgain() {
        val vm = viewModel().toEmail()
        store.nextSubscribeResult = SubscribeResult.Failed
        vm.onAction(OnboardingAction.Pay)
        assertTrue((vm.uiState.value as Email).paymentFailed)

        vm.onAction(OnboardingAction.DismissPaymentProblem)
        store.nextSubscribeResult = null
        vm.onAction(OnboardingAction.Pay)

        assertEquals(AccountReady(email = "ana@example.com"), vm.uiState.value)
    }

    @Test
    fun backWalksEmailToPlansToWelcome() {
        val vm = viewModel().toEmail()
        vm.onAction(OnboardingAction.Back)
        assertTrue(vm.uiState.value is Plans)

        vm.onAction(OnboardingAction.Back)
        assertEquals(Welcome(canSubscribe = true, trialDays = 33), vm.uiState.value)
    }

    @Test
    fun unavailableOfferShowsRetry() {
        store.nextOffer = OfferResult.Unavailable
        val vm = viewModel()
        assertEquals(Welcome(canSubscribe = true), vm.uiState.value)

        vm.onAction(OnboardingAction.StartSubscription)
        assertEquals(Plans(unavailable = true), vm.uiState.value)

        store.nextOffer = OfferResult.Ready(FakeSubscriptionStore.SampleOffer)
        vm.onAction(OnboardingAction.StartSubscription)
        assertEquals("completo", (vm.uiState.value as Plans).selectedPlanId)
    }

    @Test
    fun welcomeLeadsWithSignInWhenTheStoreSellsNothingHere() {
        store.nextOffer = OfferResult.NotSoldHere

        assertEquals(Welcome(canSubscribe = false), viewModel().uiState.value)
    }

    @Test
    fun plansSayTheyAreNotSoldHereAndOfferTheWaysIn() {
        // Offline as the welcome screen opened, so the free trial button stayed.
        store.nextOffer = OfferResult.Unavailable
        val vm = viewModel()
        store.nextOffer = OfferResult.NotSoldHere

        vm.onAction(OnboardingAction.StartSubscription)
        assertEquals(Plans(notSoldHere = true), vm.uiState.value)

        vm.onAction(OnboardingAction.Back)
        assertEquals(Welcome(canSubscribe = false), vm.uiState.value)

        vm.onAction(OnboardingAction.UseOwnServer)
        assertTrue(vm.uiState.value is OnboardingUiState.EnterServer)
        vm.onAction(OnboardingAction.BackToWelcome)
        assertEquals(Welcome(canSubscribe = false), vm.uiState.value)
    }

    @Test
    fun signInFromNotSoldHereOpensTheAccount() {
        store.nextOffer = OfferResult.Unavailable
        val vm = viewModel()
        store.nextOffer = OfferResult.NotSoldHere
        vm.onAction(OnboardingAction.StartSubscription)

        vm.onAction(OnboardingAction.SignInToDefaultServer)

        assertEquals(OnboardingUiState.Completed, vm.uiState.value)
    }

    @Test
    fun ownServerFromNotSoldHere() {
        store.nextOffer = OfferResult.Unavailable
        val vm = viewModel()
        store.nextOffer = OfferResult.NotSoldHere
        vm.onAction(OnboardingAction.StartSubscription)

        vm.onAction(OnboardingAction.UseOwnServer)

        assertTrue(vm.uiState.value is OnboardingUiState.EnterServer)
    }

    @Test
    fun signInFromReadyScreenOpensTheAccount() {
        val vm = viewModel().toEmail()
        vm.onAction(OnboardingAction.Pay)

        vm.onAction(OnboardingAction.SignInToDefaultServer)

        assertEquals(OnboardingUiState.Completed, vm.uiState.value)
    }

    @Test
    fun aLostPasswordLinkLeadsToSignInInsteadOfTheEmail() {
        val vm = viewModel().toEmail()
        store.nextSubscribeResult = SubscribeResult.Subscribed("ana@example.com", passwordLinkLost = true)
        vm.onAction(OnboardingAction.Pay)

        val step = vm.uiState.value as AccountReady
        assertTrue(step.passwordLinkLost)
        assertEquals(false, step.choosesPassword)

        vm.onAction(OnboardingAction.SignInToDefaultServer)
        assertEquals(OnboardingUiState.Completed, vm.uiState.value)
    }

    private fun boughtWithFirstAccessLink(): OnboardingViewModel = viewModel().toEmail().apply {
        store.nextSubscribeResult = SubscribeResult.Subscribed("ana@example.com", firstAccessToken = "abc.def")
        onAction(OnboardingAction.Pay)
    }

    @Test
    fun firstPasswordIsChosenInTheAppAndSignsIn() {
        val vm = boughtWithFirstAccessLink()
        assertTrue((vm.uiState.value as AccountReady).choosesPassword)

        vm.onAction(OnboardingAction.FirstPasswordChanged("correct horse"))
        vm.onAction(OnboardingAction.SetFirstPassword)

        assertEquals(listOf("abc.def" to "correct horse"), repository.firstPasswords)
        assertEquals(listOf("ana@example.com" to "correct horse"), auth.signIns)
        assertEquals(listOf(null), auth.completedWith)
        assertEquals(OnboardingUiState.Completed, vm.uiState.value)
    }

    @Test
    fun shortFirstPasswordIsRefusedBeforeAskingTheServer() {
        val vm = boughtWithFirstAccessLink()

        vm.onAction(OnboardingAction.FirstPasswordChanged("short"))
        vm.onAction(OnboardingAction.SetFirstPassword)

        assertTrue((vm.uiState.value as AccountReady).passwordTooShort)
        assertTrue(repository.firstPasswords.isEmpty())
        // Typing again clears the error.
        vm.onAction(OnboardingAction.FirstPasswordChanged("short but longer"))
        assertEquals(false, (vm.uiState.value as AccountReady).passwordTooShort)
    }

    @Test
    fun spentLinkGoesToSignIn() {
        val vm = boughtWithFirstAccessLink()
        repository.nextFirstPasswordResult = FirstPasswordResult.LinkSpent

        vm.onAction(OnboardingAction.FirstPasswordChanged("correct horse"))
        vm.onAction(OnboardingAction.SetFirstPassword)

        assertTrue(auth.signIns.isEmpty())
        assertEquals(OnboardingUiState.Completed, vm.uiState.value)
    }

    @Test
    fun unreachableServerKeepsThePasswordForRetry() {
        val vm = boughtWithFirstAccessLink()
        repository.nextFirstPasswordResult = FirstPasswordResult.Failure(ConnectionError.TIMEOUT)

        vm.onAction(OnboardingAction.FirstPasswordChanged("correct horse"))
        vm.onAction(OnboardingAction.SetFirstPassword)

        val step = vm.uiState.value as AccountReady
        assertEquals(OnboardingFailure.HostedUnavailable, step.failure)
        assertEquals("correct horse", step.password)
        assertEquals(false, step.isConnecting)
    }

    @Test
    fun secondStepAfterFirstPasswordLeavesItToTheSignInScreen() {
        val vm = boughtWithFirstAccessLink()
        auth.nextSignInResult = SignInResult.InvalidCredentials

        vm.onAction(OnboardingAction.FirstPasswordChanged("correct horse"))
        vm.onAction(OnboardingAction.SetFirstPassword)

        assertTrue(auth.completedWith.isEmpty())
        assertEquals(OnboardingUiState.Completed, vm.uiState.value)
    }
}
