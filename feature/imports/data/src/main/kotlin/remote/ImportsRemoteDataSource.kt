package com.usesecuro.feature.imports.data.remote

import com.usesecuro.core.network.filePart
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.datastore.ServerConfigDataSource
import com.usesecuro.core.files.GENERIC_MIME_TYPE
import com.usesecuro.core.files.safeFileName
import com.usesecuro.core.network.HttpStatus
import com.usesecuro.core.network.NetworkFailure
import com.usesecuro.core.network.READ_ONLY_ROLE_DETAIL
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.sanitizedServerText
import com.usesecuro.core.network.toNetworkFailure
import com.usesecuro.feature.imports.repositoryapi.ImportsError
import com.usesecuro.feature.imports.repositoryapi.ImportsResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

/** Talks to `/api/transactions/import` and `/api/import-logs` with the session token. */
class ImportsRemoteDataSource @Inject constructor(
    private val serverConfigDataSource: ServerConfigDataSource,
    private val clientFactory: SecuroHttpClientFactory,
    private val json: Json,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
) {
    /**
     * Uploads the statement. Securo picks the format from [fileName]'s extension, so the name is
     * sent (made safe), never a path. Options left `null` are not sent.
     */
    suspend fun preview(
        bytes: ByteArray,
        fileName: String,
        dateFormat: String?,
        flipAmount: Boolean,
        inflowColumn: String?,
        outflowColumn: String?,
        columnMapping: Map<String, String>,
    ): ImportsResult<ImportPreviewDto> = call { api ->
        val text = TEXT_PLAIN.toMediaType()
        val mapping = columnMapping.takeIf { it.isNotEmpty() }?.let { json.encodeToString(MappingSerializer, it) }
        api.preview(
            file = filePart(bytes, fileName, GENERIC_MIME_TYPE, fallbackName = DEFAULT_FILE_NAME),
            dateFormat = dateFormat?.toRequestBody(text),
            // Securo reads any value as "on": only send it when it is.
            flipAmount = if (flipAmount) "true".toRequestBody(text) else null,
            inflowColumn = inflowColumn?.toRequestBody(text),
            outflowColumn = outflowColumn?.toRequestBody(text),
            columnMapping = mapping?.toRequestBody(text),
        )
    }

    suspend fun import(body: ImportRequestDto): ImportsResult<ImportResultDto> = call { it.import(body.copy(filename = safeFileName(body.filename, DEFAULT_FILE_NAME))) }

    suspend fun logs(): ImportsResult<List<ImportLogDto>> = call { it.logs() }

    suspend fun deleteLog(id: String): ImportsResult<Unit> = call { api ->
        val response = api.deleteLog(id)
        if (!response.isSuccessful) throw HttpException(response)
    }

    private suspend fun <T> call(block: suspend (ImportsApi) -> T): ImportsResult<T> = withContext(ioDispatcher) {
        val config = serverConfigDataSource.serverConfig.first()
            ?: return@withContext ImportsResult.Failure(ImportsError.OFFLINE)
        val api = clientFactory.retrofit(config, authenticated = true).create(ImportsApi::class.java)
        try {
            ImportsResult.Success(block(api))
        } catch (exception: HttpException) {
            exception.toFailure()
        } catch (_: SerializationException) {
            ImportsResult.Failure(ImportsError.SERVER_ERROR)
        } catch (_: IllegalArgumentException) {
            // A date or decimal in the answer that isn't one (NumberFormatException included).
            ImportsResult.Failure(ImportsError.SERVER_ERROR)
        } catch (exception: IOException) {
            ImportsResult.Failure(
                when (exception.toNetworkFailure()) {
                    NetworkFailure.UNTRUSTED_CERTIFICATE, NetworkFailure.HOSTNAME_MISMATCH -> ImportsError.UNTRUSTED_CERTIFICATE
                    NetworkFailure.TOO_LARGE -> ImportsError.TOO_LARGE
                    else -> ImportsError.OFFLINE
                },
            )
        }
    }

    /** Securo answers `{"detail": "..."}`; nginx's 413 has no JSON, so it has no message. */
    private fun HttpException.toFailure(): ImportsResult.Failure {
        val detail = try {
            response()?.errorBody()?.string()
                ?.let { json.decodeFromString(ErrorDto.serializer(), it).detail.sanitizedServerText() as? JsonPrimitive }
                ?.contentOrNull
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: IOException) {
            null
        }
        val error = when (code()) {
            HttpStatus.FORBIDDEN -> if (detail == READ_ONLY_ROLE_DETAIL) ImportsError.READ_ONLY else ImportsError.REJECTED
            HttpStatus.NOT_FOUND -> ImportsError.NOT_FOUND
            HttpStatus.PAYLOAD_TOO_LARGE -> ImportsError.TOO_LARGE
            HttpStatus.BAD_REQUEST, HttpStatus.CONFLICT, HttpStatus.UNPROCESSABLE_ENTITY -> ImportsError.REJECTED
            HttpStatus.UNAUTHORIZED -> ImportsError.OFFLINE
            else -> ImportsError.SERVER_ERROR
        }
        // A 422's detail is a list of field errors (not text), and a 404's "Not found" says nothing.
        val message = detail?.takeIf { error == ImportsError.REJECTED }
        return ImportsResult.Failure(error, message)
    }

    private companion object {
        const val TEXT_PLAIN = "text/plain"

        /** Sent when the picked file's name had nothing usable (Securo then tries every format). */
        const val DEFAULT_FILE_NAME = "statement"

        val MappingSerializer = MapSerializer(String.serializer(), String.serializer())
    }
}
