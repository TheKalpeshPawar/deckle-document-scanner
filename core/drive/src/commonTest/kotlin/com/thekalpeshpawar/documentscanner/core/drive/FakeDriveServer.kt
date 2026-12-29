package com.thekalpeshpawar.documentscanner.core.drive

import com.thekalpeshpawar.documentscanner.core.common.DefaultDispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.Result
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf

/** Answer of the fake server to one request. */
typealias Answer = suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData

/** A Drive server that gives [answers] in order, and fails when more requests arrive. */
class FakeDriveServer(vararg answers: Answer) {
    private val remaining = ArrayDeque(answers.toList())
    val requests = mutableListOf<HttpRequestData>()
    val tokens = FakeTokens()

    internal val client = driveHttpClient(
        MockEngine { request ->
            requests += request
            val answer = remaining.removeFirstOrNull() ?: error("Unexpected request ${request.method.value} ${request.url}")
            answer(request)
        },
    )
    internal val drive = KtorDriveDataSource(client, tokens, DefaultDispatcherProvider())
}

/** Gives the tokens `token-1`, `token-2` and so on, a new one after each refusal. */
class FakeTokens : DriveTokenProvider {
    var error: DriveError? = null
    val refused = mutableListOf<AccessToken>()

    override suspend fun accessToken(refused: AccessToken?): Result<AccessToken, DriveError> {
        error?.let { return Result.Error(it) }
        refused?.let { this.refused += it }
        return Result.Success(AccessToken("token-${this.refused.size + 1}"))
    }
}

fun answer(body: String, status: Int = 200): Answer = { respond(body, HttpStatusCode.fromValue(status)) }

fun failure(status: Int, reason: String = "other"): Answer =
    answer("""{"error":{"code":$status,"message":"Failed","errors":[{"domain":"global","reason":"$reason"}]}}""", status)

fun session(address: String = SESSION): Answer = { respond("", HttpStatusCode.OK, headersOf("Location", address)) }

/** Drive has received the bytes up to and including [last], or none when null. */
fun received(last: Long?): Answer = {
    val headers = if (last == null) headersOf() else headersOf("Range", "bytes=0-$last")
    respond("", HttpStatusCode(308, "Resume Incomplete"), headers)
}

const val SESSION = "https://www.googleapis.com/upload/drive/v3/files?upload_id=one"

const val FILE_JSON =
    """{"id":"f1","name":"Invoice","mimeType":"application/pdf","md5Checksum":"abc","appProperties":{"pageCount":"3","revision":"17"},"extra":true}"""
