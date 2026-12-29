package com.thekalpeshpawar.documentscanner.core.drive.auth

import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.drive.DriveError
import com.thekalpeshpawar.documentscanner.core.drive.DriveJson
import com.thekalpeshpawar.documentscanner.core.drive.json
import io.ktor.client.HttpClient
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.parameters
import java.io.IOException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Gets tokens from Google for [client]. */
internal class GoogleTokens(private val http: HttpClient, private val client: GoogleClient) {
    /** Exchanges the [code] of a sign-in for tokens. */
    suspend fun exchange(code: String, verifier: String, redirectUri: String): Result<TokensDto, DriveError> = request(
        "grant_type" to "authorization_code",
        "code" to code,
        "code_verifier" to verifier,
        "redirect_uri" to redirectUri,
    )

    /** Gets a new access token; a [refreshToken] that is no longer valid means that sign-in is required. */
    suspend fun refresh(refreshToken: String): Result<TokensDto, DriveError> = request(
        "grant_type" to "refresh_token",
        "refresh_token" to refreshToken,
    )

    private suspend fun request(vararg values: Pair<String, String>): Result<TokensDto, DriveError> = try {
        val response = http.post(ADDRESS) {
            setBody(
                FormDataContent(
                    parameters {
                        append("client_id", client.id)
                        if (client.secret.isNotEmpty()) append("client_secret", client.secret)
                        values.forEach { (name, value) -> append(name, value) }
                    },
                ),
            )
        }
        if (response.status == HttpStatusCode.BadRequest && isInvalidGrant(response.bodyAsText())) {
            Result.Error(DriveError.SIGN_IN_REQUIRED)
        } else {
            when (val tokens = response.json<TokensDto>()) {
                is Result.Error -> if (tokens.error == DriveError.SIGN_IN_REQUIRED) Result.Error(DriveError.REFUSED) else tokens
                is Result.Success -> tokens
            }
        }
    } catch (exception: IOException) {
        Result.Error(DriveError.NO_CONNECTION)
    }

    private fun isInvalidGrant(body: String): Boolean = try {
        DriveJson.decodeFromString<TokenErrorDto>(body).error == "invalid_grant"
    } catch (exception: IllegalArgumentException) {
        false
    }

    private companion object {
        const val ADDRESS = "https://oauth2.googleapis.com/token"
    }
}

/** Tokens of an account. */
@Serializable
internal class TokensDto(
    @SerialName("access_token") val accessToken: String,
    /** Lifetime of the access token in seconds, for example 3599. */
    @SerialName("expires_in") val expiresIn: Long,
    /** Long-lived token, sent only after a sign-in. */
    @SerialName("refresh_token") val refreshToken: String? = null,
    /** Granted permissions, separated by spaces. */
    val scope: String = "",
)

/** Body of a failed token request. */
@Serializable
internal class TokenErrorDto(val error: String)
