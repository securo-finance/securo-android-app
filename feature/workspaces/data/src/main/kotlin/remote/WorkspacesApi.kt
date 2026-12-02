package com.usesecuro.feature.workspaces.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path

/** Securo's workspace endpoints (`backend/app/api/workspaces.py`). All need the session token. */
internal interface WorkspacesApi {
    @GET("api/workspaces")
    suspend fun list(): List<WorkspaceDto>

    @GET("api/workspaces/current")
    suspend fun current(): WorkspaceDto

    @POST("api/workspaces")
    suspend fun create(@Body body: WorkspaceCreateDto): WorkspaceDto

    @PATCH("api/workspaces/{id}")
    suspend fun update(@Path("id") id: String, @Body body: WorkspaceUpdateDto): WorkspaceDto

    @GET("api/workspaces/{id}/stats")
    suspend fun stats(@Path("id") id: String): WorkspaceStatsDto

    @GET("api/workspaces/{id}/members")
    suspend fun members(@Path("id") id: String): List<MemberDto>

    /** Before Securo 0.24: adds an existing account at once. 0.24 replaced it with invitations. */
    @POST("api/workspaces/{id}/members")
    suspend fun invite(@Path("id") id: String, @Body body: InviteDto): MemberDto

    /** Securo 0.24 `workspaces.py`: invites [InviteDto.email]; they join when they accept it. */
    @POST("api/workspaces/{id}/invitations")
    suspend fun createInvitation(@Path("id") id: String, @Body body: InviteDto): InvitationDto

    @GET("api/workspaces/{id}/invitations")
    suspend fun invitations(@Path("id") id: String): List<InvitationDto>

    @DELETE("api/workspaces/{id}/invitations/{invitationId}")
    suspend fun revokeInvitation(@Path("id") id: String, @Path("invitationId") invitationId: String): Response<Unit>

    @PATCH("api/workspaces/{id}/members/{userId}")
    suspend fun changeRole(@Path("id") id: String, @Path("userId") userId: String, @Body body: RoleDto): MemberDto

    @DELETE("api/workspaces/{id}/members/{userId}")
    suspend fun removeMember(@Path("id") id: String, @Path("userId") userId: String): Response<Unit>

    @POST("api/workspaces/{id}/archive")
    suspend fun archive(@Path("id") id: String): WorkspaceDto
}

/** `WorkspaceRead` in `backend/app/schemas/workspace.py`. */
@Serializable
data class WorkspaceDto(
    val id: String,
    val name: String,
    val kind: String = "personal",
    @SerialName("default_currency") val defaultCurrency: String,
    val locale: String? = null,
    val icon: String? = null,
    val color: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("managed_by_user_id") val managedByUserId: String? = null,
    /** Resolved by Securo (`module_service.py`); older servers don't send it. */
    @SerialName("enabled_modules") val enabledModules: List<String>? = null,
    val role: String? = null,
    /** Securo 0.24: `active` or `suspended` (read and exported, not changed); older servers don't send it. */
    val status: String? = null,
)

@Serializable
internal data class WorkspaceCreateDto(
    val name: String,
    val kind: String = "personal",
    // Like the web: the creator becomes an owner, not only its external manager.
    @SerialName("self_membership") val selfMembership: Boolean = true,
)

@Serializable
internal data class WorkspaceUpdateDto(
    val name: String,
    val icon: String?,
    val color: String?,
    @SerialName("default_currency") val defaultCurrency: String,
    val locale: String?,
)

@Serializable
data class WorkspaceStatsDto(val members: Int = 0, val accounts: Int = 0, val transactions: Int = 0)

/** `MemberRead`. */
@Serializable
data class MemberDto(
    @SerialName("user_id") val userId: String,
    val email: String,
    @SerialName("display_name") val displayName: String? = null,
    val role: String,
)

@Serializable
internal data class InviteDto(val email: String, val role: String)

/** `InvitationRead` (Securo 0.24): a pending invitation, as the workspace's owner sees it. */
@Serializable
data class InvitationDto(
    val id: String,
    val email: String,
    val role: String,
    @SerialName("expires_at") val expiresAt: String? = null,
    /** Only when the server can't send email: the owner passes it on. */
    val link: String? = null,
)

@Serializable
internal data class RoleDto(val role: String)

@Serializable
internal data class ErrorDto(val detail: JsonElement? = null)
