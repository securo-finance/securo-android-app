package com.usesecuro.feature.onboarding.play

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/**
 * The site that sells the hosted Securo. It decides what is on offer, and it opens the account once
 * it has checked the purchase with Google itself: the app's word alone opens nothing.
 */
internal class SellerApi(
    private val client: OkHttpClient,
    private val baseUrl: HttpUrl,
) {
    suspend fun offer(): OfferDto? = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(baseUrl.resolve("api/offer")!!).get().build()
        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                json.decodeFromString(OfferDto.serializer(), response.body.string())
            }
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    suspend fun subscribe(body: SubscribeDto): SubscribeAnswer = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(baseUrl.resolve("api/play/subscribe")!!)
            .post(json.encodeToString(SubscribeDto.serializer(), body).toRequestBody(JSON))
            .build()
        try {
            client.newCall(request).execute().use { response ->
                when {
                    response.isSuccessful -> openedOf(response.body.string())
                    response.code == HTTP_CONFLICT && errorOf(response.body.string()) == "email_taken" ->
                        SubscribeAnswer.EmailTaken
                    response.code >= HTTP_SERVER_ERROR -> SubscribeAnswer.Unavailable
                    else -> SubscribeAnswer.Failed
                }
            }
        } catch (_: IOException) {
            SubscribeAnswer.Unavailable
        }
    }

    /**
     * The token of the first-access link, when the site hands the link back (`firstAccess: { link }`)
     * instead of e-mailing it. The link is the server's `/reset-password?token=…` page; only the token
     * is kept, so the app sets the password itself.
     */
    private fun openedOf(body: String): SubscribeAnswer.Opened {
        val firstAccess = runCatching { json.decodeFromString(OpenedDto.serializer(), body).firstAccess }.getOrNull()
        val token = runCatching {
            (firstAccess as? JsonObject)?.get("link")?.jsonPrimitive?.contentOrNull
                ?.toHttpUrlOrNull()?.queryParameter("token")?.takeIf { it.isNotBlank() }
        }.getOrNull()
        val signIn = token == null && (firstAccess as? JsonPrimitive)?.contentOrNull == FIRST_ACCESS_SIGN_IN
        return SubscribeAnswer.Opened(token, linkHandedOutBefore = signIn)
    }

    private fun errorOf(body: String): String? =
        runCatching { json.decodeFromString(ErrorDto.serializer(), body).error }.getOrNull()

    private companion object {
        val JSON = "application/json".toMediaType()
        const val HTTP_CONFLICT = 409
        const val HTTP_SERVER_ERROR = 500

        /** The link was handed out by an earlier call for the same purchase, and no e-mail went out. */
        const val FIRST_ACCESS_SIGN_IN = "sign_in"
        val json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }
    }
}

internal sealed interface SubscribeAnswer {
    /**
     * [firstAccessToken]: set when the site handed back the first-access link instead of e-mailing it.
     * [linkHandedOutBefore]: the site handed the link to an earlier call for this purchase (whose answer
     * was lost) and sent no e-mail, so the person may have no password yet.
     */
    data class Opened(val firstAccessToken: String? = null, val linkHandedOutBefore: Boolean = false) : SubscribeAnswer {
        override fun toString(): String =
            "Opened(firstAccessToken=${firstAccessToken?.let { "***" }}, linkHandedOutBefore=$linkHandedOutBefore)"
    }
    data object EmailTaken : SubscribeAnswer

    /** The site or the network failed (5xx, timeout): nothing was acknowledged, the same token can be sent again. */
    data object Unavailable : SubscribeAnswer
    data object Failed : SubscribeAnswer
}

/** `firstAccess` is `{ link }`, or a word (`email`, `sign_in`) when there is no link to hand back. */
@Serializable
internal data class OpenedDto(val firstAccess: JsonElement? = null)

@Serializable
internal data class OfferDto(
    val trialDays: Int = 0,
    val plans: List<PlanDto> = emptyList(),
) {
    @Serializable
    data class PlanDto(
        val id: String,
        val name: String,
        val productId: String,
        val basePlans: List<BasePlanDto> = emptyList(),
    )

    @Serializable
    data class BasePlanDto(
        val id: String,
        val cycle: String,
        val trialOfferId: String? = null,
    )
}

@Serializable
internal data class SubscribeDto(
    val purchaseToken: String,
    val email: String,
    val name: String? = null,
    val locale: String? = null,
)

@Serializable
internal data class ErrorDto(val error: String? = null)
