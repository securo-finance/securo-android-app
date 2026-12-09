package com.usesecuro.feature.settings.data.remote

import retrofit2.http.Path
import retrofit2.http.Part
import retrofit2.http.PUT
import retrofit2.http.Multipart
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.RequestBody
import okhttp3.MultipartBody
import okhttp3.MediaType.Companion.toMediaType
import com.usesecuro.feature.settings.repositoryapi.StoredBackup
import com.usesecuro.feature.settings.repositoryapi.RestoreResult
import com.usesecuro.feature.settings.repositoryapi.RestoreMode
import com.usesecuro.feature.settings.repositoryapi.RESTORE_CONFIRMATION
import com.usesecuro.feature.settings.repositoryapi.BackupSchedule
import com.usesecuro.feature.settings.repositoryapi.BackupPreview
import com.usesecuro.feature.settings.repositoryapi.BackupContent
import com.usesecuro.core.network.filePart
import com.usesecuro.core.network.HttpStatus
import com.usesecuro.core.network.sanitizedServerText
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.datastore.ServerConfigDataSource
import com.usesecuro.core.network.NetworkFailure
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.toNetworkFailure
import com.usesecuro.feature.settings.repositoryapi.AccessLogPage
import com.usesecuro.feature.settings.repositoryapi.SettingsError
import com.usesecuro.feature.settings.repositoryapi.SettingsResult
import com.usesecuro.feature.settings.repositoryapi.map
import com.usesecuro.feature.settings.repositoryapi.TwoFactorSetup
import com.usesecuro.feature.settings.repositoryapi.SignedInUser
import java.io.IOException
import java.io.OutputStream
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.datetime.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.ResponseBody
import retrofit2.HttpException
import retrofit2.Response
import retrofit2.http.DELETE
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Query
import retrofit2.http.Streaming

internal interface SettingsApi {
    @GET("api/users/me")
    suspend fun me(): UserMeDto

    /** fastapi-users: sets the password. Securo 0.24+ ends older sessions and answers with a new token in `X-Session-Token`, which the auth interceptor takes over. */
    @PATCH("api/users/me")
    suspend fun changePassword(@Body body: PasswordDto): JsonElement

    /** fastapi-users replaces `preferences` whole, so it's sent complete. */
    @PATCH("api/users/me")
    suspend fun updatePreferences(@Body body: JsonObject): JsonElement

    /** `backend/app/api/export.py`: the workspace as a zip, AES-256 when a password is given. */
    @Streaming
    @POST("api/export/backup")
    suspend fun backup(@Body body: BackupRequestDto): ResponseBody

    /**
     * Securo 0.21 `backend/app/api/export.py`: a zip with transactions and a profit-and-loss CSV for
     * an accountant, over [start]..[end], in the workspace currency. Business workspaces only (403).
     */
    @Streaming
    @GET("api/export/accountant")
    suspend fun accountantExport(
        @Query("start_date") start: String,
        @Query("end_date") end: String,
    ): ResponseBody

    /** `backend/app/api/two_factor.py`. */
    @POST("api/auth/2fa/setup")
    suspend fun twoFactorSetup(): TwoFactorSetupDto

    @POST("api/auth/2fa/enable")
    suspend fun twoFactorEnable(@Body body: TwoFactorCodeDto): JsonElement

    @POST("api/auth/2fa/disable")
    suspend fun twoFactorDisable(@Body body: TwoFactorDisableDto): JsonElement

    // --- Securo 0.21 `backend/app/api/backups.py` ---

    @GET("api/backups/config")
    suspend fun backupConfig(): BackupConfigDto

    @PUT("api/backups/config")
    suspend fun saveBackupConfig(@Body body: BackupConfigUpdateDto): BackupConfigDto

    @GET("api/backups")
    suspend fun backups(): List<BackupItemDto>

    @POST("api/backups/run")
    suspend fun runBackup(@Body body: BackupRunDto): BackupItemDto

    @GET("api/backups/{id}/preview")
    suspend fun previewBackup(@Path("id") id: String): BackupPreviewDto

    @Streaming
    @GET("api/backups/{id}/download")
    suspend fun downloadBackup(@Path("id") id: String): ResponseBody

    @POST("api/backups/{id}/restore")
    suspend fun restoreBackup(@Path("id") id: String, @Body body: BackupRestoreDto): BackupRestoreResultDto

    @Multipart
    @POST("api/backups/preview-upload")
    suspend fun previewUpload(@Part file: MultipartBody.Part, @Part("password") password: RequestBody?): BackupPreviewDto

    @Multipart
    @POST("api/backups/restore-upload")
    suspend fun restoreUpload(
        @Part file: MultipartBody.Part,
        @Part("content") content: RequestBody,
        @Part("mode") mode: RequestBody,
        @Part("confirmation") confirmation: RequestBody?,
        @Part("password") password: RequestBody?,
    ): BackupRestoreResultDto

    /** Securo 0.23 `account_email.py`: moves the account to the address an administrator asked for. */
    @POST("api/users/me/email-change")
    suspend fun confirmEmailChange(@Body body: EmailChangeDto): JsonElement

    /** Keeps the current address; the request is dropped. */
    @DELETE("api/users/me/email-change")
    suspend fun declineEmailChange(): Response<Unit>

    /** Securo 0.23 `access_log.py`: administrative actions on the account, newest first. */
    @GET("api/access-log/mine")
    suspend fun accessLog(@Query("page") page: Int, @Query("limit") limit: Int): AccessLogPageDto
}

@Serializable
internal data class UserMeDto(
    val email: String,
    val name: String? = null,
    @SerialName("is_2fa_enabled") val isTwoFactorEnabled: Boolean = false,
    val preferences: JsonObject? = null,
    /** Securo 0.23: an address an administrator asked to move the account to, until its owner answers. */
    @SerialName("pending_email") val pendingEmail: String? = null,
    /** A managed instance's operator scheduled the account's closing for this day (ISO date). */
    @SerialName("closing_on") val closingOn: LocalDate? = null,
)

@Serializable
internal data class EmailChangeDto(val email: String)

@Serializable
internal data class PasswordDto(val password: String)

/** `password` null is left out (no encryption). */
@Serializable
internal data class BackupRequestDto(val password: String? = null)

@Serializable
internal data class TwoFactorSetupDto(val secret: String, @SerialName("otpauth_uri") val otpauthUri: String)

@Serializable
internal data class TwoFactorCodeDto(val code: String)

@Serializable
internal data class TwoFactorDisableDto(val password: String, val code: String)

@Serializable
internal data class ErrorDto(val detail: JsonElement? = null)

class SettingsRemoteDataSource @Inject constructor(
    private val serverConfigDataSource: ServerConfigDataSource,
    private val clientFactory: SecuroHttpClientFactory,
    private val json: Json,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun signedInUser(): SettingsResult<SignedInUser> = call { api ->
        api.me().let {
            SignedInUser(
                email = it.email,
                isTwoFactorEnabled = it.isTwoFactorEnabled,
                name = it.name?.takeIf(String::isNotBlank),
                primaryCurrency = (it.preferences?.get(CURRENCY_KEY) as? JsonPrimitive)?.contentOrNull,
                pendingEmail = it.pendingEmail?.takeIf(String::isNotBlank),
                closingOn = it.closingOn,
            )
        }
    }

    /** Reads the preferences first and sends them back with the new currency: Securo replaces them whole. */
    suspend fun setPrimaryCurrency(code: String): SettingsResult<Unit> = call { api ->
        val preferences = api.me().preferences.orEmpty()
        api.updatePreferences(JsonObject(mapOf("preferences" to JsonObject(preferences + (CURRENCY_KEY to JsonPrimitive(code))))))
    }

    suspend fun changePassword(newPassword: CharArray): SettingsResult<Unit> = try {
        call { api -> api.changePassword(PasswordDto(String(newPassword))) }.map { }
    } finally {
        newPassword.fill('\u0000')
    }

    suspend fun exportBackup(password: CharArray?, destination: OutputStream): SettingsResult<Unit> = try {
        call { api ->
            val body = api.backup(BackupRequestDto(password?.let(::String)?.ifEmpty { null }))
            try {
                body.byteStream().use { input -> input.copyTo(destination) }
                Unit
            } catch (exception: IOException) {
                throw WriteFailed(exception)
            }
        }
    } finally {
        password?.fill('\u0000')
    }

    suspend fun exportAccountant(start: LocalDate, end: LocalDate, destination: OutputStream): SettingsResult<Unit> =
        call { api ->
            val body = api.accountantExport(start.toString(), end.toString())
            try {
                body.byteStream().use { input -> input.copyTo(destination) }
                Unit
            } catch (exception: IOException) {
                throw WriteFailed(exception)
            }
        }

    suspend fun startTwoFactorSetup(): SettingsResult<TwoFactorSetup> =
        call { api -> api.twoFactorSetup().let { TwoFactorSetup(it.secret, it.otpauthUri) } }

    suspend fun enableTwoFactor(code: String): SettingsResult<Unit> = call { api -> api.twoFactorEnable(TwoFactorCodeDto(code)) }.map { }.twoFactorErrors()

    suspend fun disableTwoFactor(password: CharArray, code: String): SettingsResult<Unit> = try {
        call { api -> api.twoFactorDisable(TwoFactorDisableDto(String(password), code)) }.map { }.twoFactorErrors()
    } finally {
        password.fill('\u0000')
    }

    /** `null` from a server before 0.21 (no such route). */
    suspend fun backupSchedule(): SettingsResult<BackupSchedule?> = call { api ->
        try {
            api.backupConfig().toModel()
        } catch (exception: HttpException) {
            if (exception.code() == HttpStatus.NOT_FOUND) null else throw exception
        }
    }

    /** [email] is the address the user was shown: the server refuses it if the request changed since. */
    suspend fun acceptEmailChange(email: String): SettingsResult<Unit> =
        call { api -> api.confirmEmailChange(EmailChangeDto(email)) }.map { }

    suspend fun declineEmailChange(): SettingsResult<Unit> = call { api ->
        val response = api.declineEmailChange()
        if (!response.isSuccessful) throw HttpException(response)
    }

    /** One page of the access log; `null` from a server older than Securo 0.23, which has none. */
    suspend fun accessLog(page: Int): SettingsResult<AccessLogPage?> = call { api ->
        try {
            api.accessLog(page, ACCESS_LOG_PAGE_SIZE).toModel()
        } catch (exception: HttpException) {
            if (exception.code() == HttpStatus.NOT_FOUND) null else throw exception
        }
    }

    suspend fun saveBackupSchedule(schedule: BackupSchedule): SettingsResult<BackupSchedule> =
        call { api -> api.saveBackupConfig(schedule.toUpdate()).toModel() }

    suspend fun storedBackups(): SettingsResult<List<StoredBackup>> =
        call { api -> api.backups().map { it.toModel() }.sortedByDescending { it.createdAtEpochMillis } }

    suspend fun runBackup(content: BackupContent): SettingsResult<StoredBackup> =
        call { api -> api.runBackup(BackupRunDto(content.wireName)).toModel() }

    suspend fun previewStoredBackup(id: String): SettingsResult<BackupPreview> = call { api -> api.previewBackup(id).toModel() }

    suspend fun downloadStoredBackup(id: String, destination: OutputStream): SettingsResult<Unit> = call { api ->
        val body = api.downloadBackup(id)
        try {
            body.byteStream().use { input -> input.copyTo(destination) }
            Unit
        } catch (exception: IOException) {
            throw WriteFailed(exception)
        }
    }

    suspend fun restoreStoredBackup(id: String, content: BackupContent, mode: RestoreMode): SettingsResult<RestoreResult> = call { api ->
        api.restoreBackup(id, BackupRestoreDto(content.wireName, mode.wireName, mode.confirmation)).toModel()
    }

    suspend fun previewBackupFile(file: ByteArray, fileName: String, password: CharArray?): SettingsResult<BackupPreview> = try {
        call { api -> api.previewUpload(file.zipPart(fileName), password.textPart()).toModel() }
    } finally {
        password?.fill('\u0000')
    }

    suspend fun restoreBackupFile(
        file: ByteArray,
        fileName: String,
        content: BackupContent,
        mode: RestoreMode,
        password: CharArray?,
    ): SettingsResult<RestoreResult> = try {
        call { api ->
            api.restoreUpload(
                file = file.zipPart(fileName),
                content = content.wireName.toRequestBody(TEXT),
                mode = mode.wireName.toRequestBody(TEXT),
                confirmation = mode.confirmation?.toRequestBody(TEXT),
                password = password.textPart(),
            ).toModel()
        }
    } finally {
        password?.fill('\u0000')
    }

    private fun ByteArray.zipPart(fileName: String) = filePart(this, fileName, ZIP, fallbackName = "securo-backup.zip")

    private fun CharArray?.textPart(): RequestBody? = this?.takeIf { it.isNotEmpty() }?.let { String(it).toRequestBody(TEXT) }

    private val RestoreMode.confirmation: String?
        get() = RESTORE_CONFIRMATION.takeIf { this == RestoreMode.CURRENT_WORKSPACE }

    private suspend fun <T> call(block: suspend (SettingsApi) -> T): SettingsResult<T> = withContext(ioDispatcher) {
        val config = serverConfigDataSource.serverConfig.first()
            ?: return@withContext SettingsResult.Failure(SettingsError.OFFLINE)
        val api = clientFactory.retrofit(config, authenticated = true).create(SettingsApi::class.java)
        try {
            SettingsResult.Success(block(api))
        } catch (_: WriteFailed) {
            SettingsResult.Failure(SettingsError.WRITE_FAILED)
        } catch (exception: HttpException) {
            val message = exception.errorMessage()
            SettingsResult.Failure(
                if (exception.code() in HttpStatus.BAD_REQUEST..HttpStatus.UNPROCESSABLE_ENTITY && exception.code() != HttpStatus.UNAUTHORIZED) SettingsError.REJECTED else SettingsError.SERVER_ERROR,
                message,
            )
        } catch (_: SerializationException) {
            SettingsResult.Failure(SettingsError.SERVER_ERROR)
        } catch (exception: IOException) {
            SettingsResult.Failure(
                when (exception.toNetworkFailure()) {
                    NetworkFailure.UNTRUSTED_CERTIFICATE, NetworkFailure.HOSTNAME_MISMATCH -> SettingsError.UNTRUSTED_CERTIFICATE
                    NetworkFailure.TOO_LARGE -> SettingsError.TOO_LARGE
                    else -> SettingsError.OFFLINE
                },
            )
        }
    }

    /** FastAPI `detail`: a string, or fastapi-users' `{code, reason}` for password rules. */
    private fun HttpException.errorMessage(): String? = try {
        val detail = response()?.errorBody()?.string()?.let { json.decodeFromString(ErrorDto.serializer(), it).detail.sanitizedServerText() }
        (detail as? JsonPrimitive)?.contentOrNull
            ?: ((detail as? JsonObject)?.get("reason") as? JsonPrimitive)?.contentOrNull
    } catch (_: SerializationException) {
        null
    } catch (_: IOException) {
        null
    }

    private class WriteFailed(cause: IOException) : IOException(cause)

    private companion object {
        const val CURRENCY_KEY = "currency_display"
        const val ZIP = "application/zip"
        val TEXT = "text/plain".toMediaType()

        /** As the web app asks for them. */
        const val ACCESS_LOG_PAGE_SIZE = 50
    }
}

/** Securo answers a wrong code or password with a 400 and these details (`two_factor.py`). */
private fun <T> SettingsResult<T>.twoFactorErrors(): SettingsResult<T> {
    if (this !is SettingsResult.Failure || error != SettingsError.REJECTED) return this
    return when (message) {
        INVALID_CODE_DETAIL -> SettingsResult.Failure(SettingsError.INVALID_CODE)
        INVALID_PASSWORD_DETAIL -> SettingsResult.Failure(SettingsError.INVALID_PASSWORD)
        else -> this
    }
}

private const val INVALID_CODE_DETAIL = "Invalid 2FA code"
private const val INVALID_PASSWORD_DETAIL = "Invalid password"
