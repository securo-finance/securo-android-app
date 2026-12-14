package com.usesecuro.feature.onboarding.play

import com.usesecuro.feature.onboarding.repositoryapi.BillingCycle
import com.usesecuro.feature.onboarding.repositoryapi.CurrentSubscription
import com.usesecuro.feature.onboarding.repositoryapi.OfferResult
import com.usesecuro.feature.onboarding.repositoryapi.SubscribeResult
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Locale

class PlaySubscriptionStoreTest {

    private val site = MockWebServer()
    private val play = FakePlayStore()
    private val brazil = Locale.forLanguageTag("pt-BR")
    private val paused = mutableListOf<Long>()

    private val store by lazy {
        PlaySubscriptionStore(
            seller = SellerApi(OkHttpClient(), site.url("/")),
            play = play,
            accountId = { ACCOUNT_ID },
            packageName = "com.usesecuro.securoapp",
            locale = { brazil },
            pause = { paused += it },
        )
    }

    @Before
    fun setUp() = site.start()

    @After
    fun tearDown() = site.close()

    @Test
    fun `renewing opens this app's own subscription on Play`() {
        assertEquals("https://play.google.com/store/account/subscriptions?package=com.usesecuro.securoapp", store.manageUrl)
    }

    @Test
    fun `the subscription held names the site's plan and opens its own page on Play`() = runTest {
        site.enqueue(MockResponse(body = OFFER))
        play.owned = listOf(PlayOwned(listOf("completo"), autoRenewing = false, confirmed = true))

        val held = (store.current() as CurrentSubscription.Active).subscription

        assertEquals("Securo Completo", held.planName)
        assertFalse(held.renews)
        assertEquals(
            "https://play.google.com/store/account/subscriptions?sku=completo&package=com.usesecuro.securoapp",
            held.manageUrl,
        )
    }

    @Test
    fun `the subscription still shows without its name when the site doesn't answer`() = runTest {
        site.enqueue(MockResponse(code = 503))
        play.owned = listOf(PlayOwned(listOf("essencial"), autoRenewing = true, confirmed = true))

        val held = (store.current() as CurrentSubscription.Active).subscription

        assertNull(held.planName)
        assertTrue(held.renews)
    }

    @Test
    fun `a purchase the site never confirmed is not the account's subscription`() = runTest {
        play.owned = listOf(PlayOwned(listOf("essencial"), autoRenewing = true, confirmed = false))
        assertEquals(CurrentSubscription.None, store.current())

        play.owned = null
        assertEquals(CurrentSubscription.Unknown, store.current())
    }

    @Test
    fun `the offer shows Play's prices with the annual plan per month and its savings`() = runTest {
        site.enqueue(MockResponse(body = OFFER))

        val offer = (store.offer() as OfferResult.Ready).offer

        assertEquals(33, offer.trialDays)
        assertEquals(listOf("essencial", "completo"), offer.plans.map { it.id })
        val essencial = offer.plans.first()
        assertEquals("Securo Essencial", essencial.name)
        assertEquals("R$ 35,00", essencial.monthly.price)
        assertEquals("R$ 360,00", essencial.annual.price)
        assertEquals("R$ 30,00", essencial.annual.pricePerMonth.replace('\u00A0', ' '))
        assertEquals(14, essencial.annualSavingsPercent)
        assertEquals(13, offer.plans.last().annualSavingsPercent)
        assertEquals(listOf("essencial", "completo"), play.asked)
        assertEquals("trial-33d", play.askedTrial)
    }

    @Test
    fun `no free days are promised when Play won't give the trial on a plan`() = runTest {
        site.enqueue(MockResponse(body = OFFER))
        play.trialFor = setOf("essencial")

        val offer = (store.offer() as OfferResult.Ready).offer

        assertEquals(0, offer.trialDays)
    }

    @Test
    fun `a plan Play doesn't sell is left out`() = runTest {
        site.enqueue(MockResponse(body = OFFER))
        play.products = setOf("completo")

        val offer = (store.offer() as OfferResult.Ready).offer

        assertEquals(listOf("completo"), offer.plans.map { it.id })
    }

    @Test
    fun `the offer is unavailable when Play sells nothing or the site doesn't answer`() = runTest {
        site.enqueue(MockResponse(body = OFFER))
        play.products = emptySet()
        assertEquals(OfferResult.Unavailable, store.offer())

        site.enqueue(MockResponse(code = 500))
        assertEquals(OfferResult.Unavailable, store.offer())
    }

    @Test
    fun `a purchase is confirmed by the site, which opens the account`() = runTest {
        val plan = readyPlan("completo")
        site.enqueue(MockResponse(body = """{"active":true,"trial":true,"endsAt":null,"firstAccess":"email"}"""))

        val result = store.subscribe(plan, BillingCycle.ANNUAL, "ana@example.com")

        assertEquals(SubscribeResult.Subscribed("ana@example.com"), result)
        assertEquals(listOf("completo/annual/trial-33d" to ACCOUNT_ID), play.bought)
        assertEquals("/api/offer", site.takeRequest().url.encodedPath)
        assertEquals("/api/play/subscribe", site.takeRequest().url.encodedPath)
    }

    @Test
    fun `a first-access link handed back by the site gives the app its token`() = runTest {
        val plan = readyPlan("essencial")
        site.enqueue(
            MockResponse(
                body = """{"active":true,"trial":true,"endsAt":null,""" +
                    """"firstAccess":{"link":"https://homolog.usesecuro.com/reset-password?token=abc.def&lang=pt-BR"}}""",
            ),
        )

        val result = store.subscribe(plan, BillingCycle.MONTHLY, "ana@example.com")

        assertEquals(SubscribeResult.Subscribed("ana@example.com", firstAccessToken = "abc.def"), result)
    }

    @Test
    fun `a retry after the link was already handed out says the password link was lost`() = runTest {
        val plan = readyPlan("essencial")
        site.enqueue(MockResponse(body = """{"active":true,"trial":true,"endsAt":null,"firstAccess":"sign_in"}"""))

        val result = store.subscribe(plan, BillingCycle.MONTHLY, "ana@example.com")

        assertEquals(SubscribeResult.Subscribed("ana@example.com", passwordLinkLost = true), result)
    }

    @Test
    fun `a link without a token leaves the password to the e-mail`() = runTest {
        val plan = readyPlan("essencial")
        site.enqueue(MockResponse(body = """{"firstAccess":{"link":"not a link"}}"""))

        assertEquals(
            SubscribeResult.Subscribed("ana@example.com"),
            store.subscribe(plan, BillingCycle.MONTHLY, "ana@example.com"),
        )
    }

    @Test
    fun `the purchase token and e-mail go to the site`() = runTest {
        val plan = readyPlan("essencial")
        site.enqueue(MockResponse(body = "{}"))

        store.subscribe(plan, BillingCycle.MONTHLY, "ana@example.com")

        site.takeRequest()
        val body = site.takeRequest().body!!.utf8()
        assertTrue(body, body.contains("\"purchaseToken\":\"token-essencial-monthly\""))
        assertTrue(body, body.contains("\"email\":\"ana@example.com\""))
        assertTrue(body, body.contains("\"locale\":\"pt-BR\""))
    }

    @Test
    fun `an e-mail with an account already is told apart from other failures`() = runTest {
        val plan = readyPlan("essencial")
        site.enqueue(MockResponse(code = 409, body = """{"error":"email_taken"}"""))
        assertEquals(SubscribeResult.EmailTaken, store.subscribe(plan, BillingCycle.MONTHLY, "ana@example.com"))

        site.enqueue(MockResponse(code = 409, body = """{"error":"not_active"}"""))
        assertEquals(SubscribeResult.Failed, store.subscribe(plan, BillingCycle.MONTHLY, "ana@example.com"))

        repeat(3) { site.enqueue(MockResponse(code = 502, body = """{"error":"sync_failed"}""")) }
        assertEquals(SubscribeResult.Failed, store.subscribe(plan, BillingCycle.MONTHLY, "ana@example.com"))
    }

    @Test
    fun `a site that fails for a moment is asked again with the same token`() = runTest {
        val plan = readyPlan("essencial")
        site.enqueue(MockResponse(code = 503, body = """{"error":"not_configured"}"""))
        site.enqueue(MockResponse(code = 502, body = """{"error":"sync_failed"}"""))
        site.enqueue(MockResponse(body = """{"active":true,"firstAccess":"email"}"""))

        val result = store.subscribe(plan, BillingCycle.MONTHLY, "ana@example.com")

        assertEquals(SubscribeResult.Subscribed("ana@example.com"), result)
        assertEquals(listOf(1_000L, 3_000L), paused)
        site.takeRequest()
        repeat(3) { assertTrue(site.takeRequest().body!!.utf8().contains("token-essencial-monthly")) }
        assertEquals(1, play.bought.size)
    }

    @Test
    fun `a refusal from the site is not asked again`() = runTest {
        val plan = readyPlan("essencial")
        site.enqueue(MockResponse(code = 400, body = """{"error":"unknown_purchase"}"""))

        assertEquals(SubscribeResult.Failed, store.subscribe(plan, BillingCycle.MONTHLY, "ana@example.com"))

        assertEquals(2, site.requestCount)
        assertTrue(paused.isEmpty())
    }

    @Test
    fun `a purchase the site never confirmed is sent again instead of charging twice`() = runTest {
        val plan = readyPlan("completo")
        play.unconfirmed = listOf("token-left-behind")
        site.enqueue(MockResponse(body = """{"active":true,"firstAccess":"email"}"""))

        val result = store.subscribe(plan, BillingCycle.ANNUAL, "ana@example.com")

        assertEquals(SubscribeResult.Subscribed("ana@example.com"), result)
        assertTrue(play.bought.isEmpty())
        site.takeRequest()
        val body = site.takeRequest().body!!.utf8()
        assertTrue(body, body.contains("\"purchaseToken\":\"token-left-behind\""))
        assertTrue(body, body.contains("\"email\":\"ana@example.com\""))
    }

    @Test
    fun `closing Play's sheet or a pending payment opens no account`() = runTest {
        val plan = readyPlan("essencial")

        play.nextPurchase = PlayPurchase.Canceled
        assertEquals(SubscribeResult.Canceled, store.subscribe(plan, BillingCycle.MONTHLY, "ana@example.com"))
        play.nextPurchase = PlayPurchase.Pending
        assertEquals(SubscribeResult.Failed, store.subscribe(plan, BillingCycle.MONTHLY, "ana@example.com"))

        assertEquals(1, site.requestCount)
    }

    private suspend fun readyPlan(id: String) = run {
        site.enqueue(MockResponse(body = OFFER))
        (store.offer() as OfferResult.Ready).offer.plans.first { it.id == id }
    }

    private class FakePlayStore : PlayStore {
        var products = setOf("essencial", "completo")
        var trialFor = setOf("essencial", "completo")
        var nextPurchase: PlayPurchase? = null
        var asked: List<String> = emptyList()
        var askedTrial: String? = null
        val bought = mutableListOf<Pair<String, String>>()
        var unconfirmed: List<String> = emptyList()

        private val prices = mapOf(
            "essencial" to mapOf("monthly" to 35_000_000L, "annual" to 360_000_000L),
            "completo" to mapOf("monthly" to 75_000_000L, "annual" to 780_000_000L),
        )

        override suspend fun basePlans(productIds: List<String>, trialOfferId: String?): List<PlayBasePlan> {
            asked = productIds
            askedTrial = trialOfferId
            return productIds.filter { it in products }.flatMap { product ->
                prices.getValue(product).map { (basePlan, micros) ->
                    PlayBasePlan(
                        productId = product,
                        basePlanId = basePlan,
                        formattedPrice = "R$ %d,00".format(micros / 1_000_000),
                        priceMicros = micros,
                        currencyCode = "BRL",
                        trialOfferId = trialOfferId.takeIf { product in trialFor },
                    )
                }
            }
        }

        override suspend fun buy(plan: PlayBasePlan, accountId: String): PlayPurchase {
            bought += "${plan.productId}/${plan.basePlanId}/${plan.trialOfferId}" to accountId
            return nextPurchase ?: PlayPurchase.Bought("token-${plan.productId}-${plan.basePlanId}")
        }

        override suspend fun unconfirmed(): List<String> = unconfirmed

        var owned: List<PlayOwned>? = emptyList()

        override suspend fun owned(): List<PlayOwned>? = owned
    }

    private companion object {
        const val ACCOUNT_ID = "3f1c9a52-7d4e-4b8a-9c1e-2a6b5d7e8f90"

        /** What the site answers on GET /api/offer (securo-landing src/lib/play/catalog.ts). */
        val OFFER = """
            {"trialDays":33,"plans":[
              {"id":"essencial","name":"Securo Essencial","productId":"essencial","basePlans":[
                {"id":"monthly","cycle":"monthly","trialOfferId":"trial-33d","referencePrice":{"currency":"BRL","amountMinor":3500,"perMonth":35}},
                {"id":"annual","cycle":"annual","trialOfferId":"trial-33d","referencePrice":{"currency":"BRL","amountMinor":36000,"perMonth":30}}]},
              {"id":"completo","name":"Securo Completo","productId":"completo","basePlans":[
                {"id":"monthly","cycle":"monthly","trialOfferId":"trial-33d","referencePrice":{"currency":"BRL","amountMinor":7500,"perMonth":75}},
                {"id":"annual","cycle":"annual","trialOfferId":"trial-33d","referencePrice":{"currency":"BRL","amountMinor":78000,"perMonth":65}}]}
            ]}
        """.trimIndent()
    }
}
