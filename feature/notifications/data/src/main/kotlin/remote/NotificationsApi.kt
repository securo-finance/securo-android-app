package com.usesecuro.feature.notifications.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/** `backend/app/api/notifications.py` (Securo 0.23). Older servers answer 404. */
internal interface NotificationsApi {
    /** `status=all` adds the resolved ones, kept by the server for 90 days. */
    @GET("api/notifications")
    suspend fun list(
        @Query("status") status: String = STATUS_ALL,
        @Query("limit") limit: Int = PAGE_SIZE,
    ): NotificationListDto

    @POST("api/notifications/{id}/read")
    suspend fun markRead(@Path("id") id: String): Response<Unit>

    @POST("api/notifications/read-all")
    suspend fun markAllRead(): Response<Unit>

    /** The kinds offered in this workspace, and each channel that reaches the person. */
    @GET("api/notifications/preferences")
    suspend fun preferences(): List<NotificationPreferenceDto>

    @PUT("api/notifications/preferences/{kind}/{channel}")
    suspend fun setPreference(
        @Path("kind") kind: String,
        @Path("channel") channel: String,
        @Body body: PreferenceUpdateDto,
    ): Response<Unit>

    companion object {
        const val STATUS_ALL = "all"

        /** Inside the app: the only channel Securo 0.23 has. */
        const val CHANNEL_IN_APP = "in_app"

        /** The server's largest page. */
        const val PAGE_SIZE = 100
    }
}

@Serializable
data class NotificationListDto(
    val items: List<NotificationDto> = emptyList(),
    val total: Int = 0,
    @SerialName("unread_count") val unreadCount: Int = 0,
)

/** One notification: its kind and facts (`data`), never a sentence. */
@Serializable
data class NotificationDto(
    val id: String,
    val kind: String,
    val data: JsonObject = JsonObject(emptyMap()),
    @SerialName("notified_at") val notifiedAt: String,
    @SerialName("read_at") val readAt: String? = null,
    @SerialName("resolved_at") val resolvedAt: String? = null,
)

@Serializable
data class NotificationPreferenceDto(
    val kind: String,
    /** Each channel that reaches the person (`in_app` always), and whether they want the kind there. */
    val channels: Map<String, Boolean> = emptyMap(),
)

@Serializable
data class PreferenceUpdateDto(val enabled: Boolean)
