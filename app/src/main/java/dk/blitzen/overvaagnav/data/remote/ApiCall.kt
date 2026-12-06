package dk.blitzen.overvaagnav.data.remote

import dk.blitzen.overvaagnav.domain.model.AppError
import dk.blitzen.overvaagnav.domain.model.AppResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.ResponseBody
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

/** Kører et API-kald på IO-tråde og oversætter alle fejl til [AppError]. Annullering slippes igennem. */
internal suspend fun <T> apiCall(block: suspend () -> T): AppResult<T> = withContext(Dispatchers.IO) {
    try {
        AppResult.Success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: HttpException) {
        AppResult.Failure(mapHttpError(e.code(), e.response()?.errorBody()?.safeString()))
    } catch (e: IOException) {
        AppResult.Failure(AppError.Network)
    } catch (e: SerializationException) {
        AppResult.Failure(AppError.Parse)
    } catch (e: IllegalArgumentException) {
        // Fx koordinater uden for gyldigt område i et svar.
        AppResult.Failure(AppError.Parse)
    }
}

/** Til endpoints, hvor kun statuskoden betyder noget. */
internal suspend fun apiCallUnit(block: suspend () -> Response<ResponseBody>): AppResult<Unit> =
    when (val result = apiCall(block)) {
        is AppResult.Failure -> result
        is AppResult.Success -> {
            val response = result.value
            if (response.isSuccessful) {
                response.body()?.close()
                AppResult.Success(Unit)
            } else {
                val body = withContext(Dispatchers.IO) { response.errorBody()?.safeString() }
                AppResult.Failure(mapHttpError(response.code(), body))
            }
        }
    }

internal fun mapHttpError(code: Int, body: String?): AppError = when (code) {
    409 -> AppError.Conflict
    404 -> AppError.NotFound
    401, 403 -> AppError.Forbidden
    400, 422 -> AppError.Invalid(extractFastApiDetail(body))
    else -> AppError.Server(code)
}

private val errorJson = Json { ignoreUnknownKeys = true }

/** FastAPI svarer med `{"detail": "tekst"}` eller `{"detail": [{"msg": "…"}, …]}`. */
internal fun extractFastApiDetail(body: String?): String? {
    if (body.isNullOrBlank()) return null
    val root = runCatching { errorJson.parseToJsonElement(body) }.getOrNull() as? JsonObject ?: return null
    return when (val detail = root["detail"]) {
        is JsonPrimitive -> detail.contentOrNull
        is JsonArray -> detail.mapNotNull { item ->
            (item as? JsonObject)?.get("msg")?.jsonPrimitive?.contentOrNull
        }.joinToString("; ").ifBlank { null }
        else -> null
    }
}

private fun ResponseBody.safeString(): String? = runCatching { use { it.string() } }.getOrNull()
