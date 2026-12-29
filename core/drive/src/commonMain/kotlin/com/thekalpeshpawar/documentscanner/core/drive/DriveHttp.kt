package com.thekalpeshpawar.documentscanner.core.drive

import com.thekalpeshpawar.documentscanner.core.common.Result
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.prepareRequest
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import okio.IOException

/** Creates the HTTP client for Drive on [engine]. */
internal fun driveHttpClient(engine: HttpClientEngine): HttpClient = HttpClient(engine) {
    expectSuccess = false
    install(HttpTimeout) {
        connectTimeoutMillis = 15.seconds.inWholeMilliseconds
        socketTimeoutMillis = 60.seconds.inWholeMilliseconds
    }
}

/** Sends requests to Drive with the token of the connected account. */
internal class DriveHttp(private val client: HttpClient, private val tokens: DriveTokenProvider) {

    /** Sends one request and gives the answer to [read]; a refused token is replaced once. */
    suspend fun <T> send(
        request: HttpRequestBuilder.() -> Unit,
        read: suspend (HttpResponse) -> Result<T, DriveError>,
    ): Result<T, DriveError> {
        val token = when (val first = tokens.accessToken()) {
            is Result.Error -> return first
            is Result.Success -> first.data
        }
        sendWith(token, request, read)?.let { return it }
        return when (val second = tokens.accessToken(refused = token)) {
            is Result.Error -> second
            is Result.Success -> sendWith(second.data, request, read) ?: Result.Error(DriveError.SIGN_IN_REQUIRED)
        }
    }

    /** Like [send], and repeats the request while Drive limits requests or has a server error. */
    suspend fun <T> sendRetrying(
        request: HttpRequestBuilder.() -> Unit,
        read: suspend (HttpResponse) -> Result<T, DriveError>,
    ): Result<T, DriveError> {
        repeat(Backoff.MAX_RETRIES) { retry ->
            val result = send(request, read)
            if (result !is Result.Error || !result.error.isTemporary) return result
            delay(Backoff.wait(retry))
        }
        return send(request, read)
    }

    /** The result of the request, or null when Drive refused [token]. */
    private suspend fun <T> sendWith(
        token: AccessToken,
        request: HttpRequestBuilder.() -> Unit,
        read: suspend (HttpResponse) -> Result<T, DriveError>,
    ): Result<T, DriveError>? = try {
        client.prepareRequest {
            request()
            bearerAuth(token.value)
        }.execute { response -> if (response.status == HttpStatusCode.Unauthorized) null else read(response) }
    } catch (exception: IOException) {
        Result.Error(DriveError.NO_CONNECTION)
    }
}

/** Waiting times between repeated requests. */
internal object Backoff {
    /** Number of repetitions after the first request. */
    const val MAX_RETRIES = 5

    /** Time before repetition number [retry], counted from zero: 1, 2, 4, 8 and 16 seconds, each with up to one second more. */
    fun wait(retry: Int, random: Random = Random): Duration = (1 shl retry).seconds + random.nextInt(1001).milliseconds
}

/** True for failures that usually disappear after a short time. */
internal val DriveError.isTemporary: Boolean get() = this == DriveError.RATE_LIMITED || this == DriveError.SERVER

/** JSON format of Drive; unknown fields are ignored. */
internal val DriveJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

/** Reads a successful answer as [T], and any other answer as an error. */
internal suspend inline fun <reified T> HttpResponse.json(): Result<T, DriveError> {
    if (!status.isSuccess()) return Result.Error(driveError())
    val text = bodyAsText()
    return try {
        Result.Success(DriveJson.decodeFromString<T>(text))
    } catch (exception: IllegalArgumentException) {
        Result.Error(DriveError.INVALID_RESPONSE)
    }
}

/** The error this failed answer stands for. */
internal suspend fun HttpResponse.driveError(): DriveError = when (status.value) {
    401 -> DriveError.SIGN_IN_REQUIRED
    403 -> forbiddenError(bodyAsText())
    404 -> DriveError.NOT_FOUND
    429 -> DriveError.RATE_LIMITED
    in 500..599 -> DriveError.SERVER
    else -> DriveError.REFUSED
}

/** The error for the reason named in [body]. */
private fun forbiddenError(body: String): DriveError {
    val reasons = try {
        DriveJson.decodeFromString<ErrorBodyDto>(body).error.errors.map { it.reason }
    } catch (exception: IllegalArgumentException) {
        emptyList()
    }
    return when {
        "storageQuotaExceeded" in reasons -> DriveError.STORAGE_FULL
        "rateLimitExceeded" in reasons || "userRateLimitExceeded" in reasons -> DriveError.RATE_LIMITED
        "insufficientPermissions" in reasons -> DriveError.SIGN_IN_REQUIRED
        else -> DriveError.REFUSED
    }
}
