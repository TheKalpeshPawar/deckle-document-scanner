package com.thekalpeshpawar.documentscanner.core.drive.auth

import com.thekalpeshpawar.documentscanner.core.common.DispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.EmptyResult
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.datastore.AccountDataSource
import com.thekalpeshpawar.documentscanner.core.drive.AccessToken
import com.thekalpeshpawar.documentscanner.core.drive.DriveAuthClient
import com.thekalpeshpawar.documentscanner.core.drive.DriveError
import com.thekalpeshpawar.documentscanner.core.drive.DriveTokenProvider
import com.thekalpeshpawar.documentscanner.core.drive.SignInError
import com.thekalpeshpawar.documentscanner.core.model.sync.ConnectedAccount
import io.ktor.client.HttpClient
import io.ktor.http.URLBuilder
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Google sign-in in the system browser, and the access tokens of the connected account. */
internal class DesktopDriveAuth(
    private val client: GoogleClient?,
    private val http: HttpClient,
    private val storage: RefreshTokenStorage,
    private val accounts: AccountDataSource,
    private val dispatchers: DispatcherProvider,
    private val openBrowser: (String) -> Boolean = ::openInBrowser,
    private val clock: Clock = Clock.System,
    private val signInTimeout: Duration = 5.minutes,
) : DriveAuthClient, DriveTokenProvider {
    private val mutex = Mutex()
    private var current: CurrentToken? = null

    override val account: Flow<ConnectedAccount?> = accounts.account

    override suspend fun signIn(): Result<ConnectedAccount, SignInError> {
        val client = client ?: return Result.Error(SignInError.NOT_AVAILABLE)
        val tokens = when (val result = askInBrowser(client)) {
            is Result.Error -> return result
            is Result.Success -> result.data
        }
        if (DRIVE_SCOPE !in tokens.scope.split(' ')) return Result.Error(SignInError.ACCESS_NOT_GRANTED)
        val refreshToken = tokens.refreshToken ?: return Result.Error(SignInError.UNKNOWN)
        val account = when (val result = accountOf(AccessToken(tokens.accessToken), http, dispatchers)) {
            is Result.Error -> return Result.Error(result.error.toSignInError())
            is Result.Success -> result.data
        }
        return mutex.withLock {
            when (val saved = stored {
                storage.save(refreshToken)
                accounts.setAccount(account)
            }) {
                is Result.Error -> saved
                is Result.Success -> {
                    current = tokens.toCurrentToken()
                    Result.Success(account)
                }
            }
        }
    }

    override suspend fun signOut(): EmptyResult<SignInError> = mutex.withLock {
        current = null
        stored {
            storage.clear()
            accounts.setAccount(null)
        }
    }

    override suspend fun accessToken(refused: AccessToken?): Result<AccessToken, DriveError> = mutex.withLock {
        current?.takeIf { it.token != refused && clock.now() < it.usableUntil }?.let { return Result.Success(it.token) }
        val client = client ?: return Result.Error(DriveError.SIGN_IN_REQUIRED)
        val refreshToken = when (val loaded = stored { storage.load() }) {
            is Result.Error -> return Result.Error(DriveError.DEVICE_STORAGE)
            is Result.Success -> loaded.data ?: return Result.Error(DriveError.SIGN_IN_REQUIRED)
        }
        when (val result = GoogleTokens(http, client).refresh(refreshToken)) {
            is Result.Error -> {
                if (result.error == DriveError.SIGN_IN_REQUIRED) current = null
                result
            }
            is Result.Success -> {
                val token = result.data.toCurrentToken()
                current = token
                Result.Success(token.token)
            }
        }
    }

    /** Lets the user sign in and returns the tokens; closing the page is noticed only by the timeout. */
    private suspend fun askInBrowser(client: GoogleClient): Result<TokensDto, SignInError> {
        val verifier = randomText()
        val state = randomText()
        val receiver = try {
            withContext(dispatchers.io) { LoopbackReceiver(state) }
        } catch (exception: IOException) {
            return Result.Error(SignInError.UNKNOWN)
        }
        return receiver.use {
            val address = signInAddress(client, receiver.redirectUri, verifier, state)
            if (!withContext(dispatchers.io) { openBrowser(address) }) return Result.Error(SignInError.UNKNOWN)
            when (val reply = withTimeoutOrNull(signInTimeout) { receiver.await() }) {
                null -> Result.Error(SignInError.CANCELLED)
                is SignInReply.Refused ->
                    Result.Error(if (reply.reason == "access_denied") SignInError.CANCELLED else SignInError.UNKNOWN)
                is SignInReply.Code ->
                    when (val tokens = GoogleTokens(http, client).exchange(reply.value, verifier, receiver.redirectUri)) {
                        is Result.Error -> Result.Error(tokens.error.toSignInError())
                        is Result.Success -> tokens
                    }
            }
        }
    }

    private fun signInAddress(client: GoogleClient, redirectUri: String, verifier: String, state: String): String {
        val hash = MessageDigest.getInstance("SHA-256").digest(verifier.encodeToByteArray())
        return URLBuilder("https://accounts.google.com/o/oauth2/v2/auth").apply {
            parameters.append("client_id", client.id)
            parameters.append("redirect_uri", redirectUri)
            parameters.append("response_type", "code")
            parameters.append("scope", DRIVE_SCOPE)
            parameters.append("code_challenge", hash.toUrlText())
            parameters.append("code_challenge_method", "S256")
            parameters.append("state", state)
        }.buildString()
    }

    private suspend fun <T> stored(block: suspend () -> T): Result<T, SignInError> = withContext(dispatchers.io) {
        try {
            Result.Success(block())
        } catch (exception: IOException) {
            Result.Error(SignInError.TOKEN_STORAGE)
        }
    }

    private fun TokensDto.toCurrentToken() =
        CurrentToken(AccessToken(accessToken), clock.now() + expiresIn.seconds - SAFETY_MARGIN)

    /** 43 random characters that are safe in an address. */
    private fun randomText(): String = ByteArray(32).also(SecureRandom()::nextBytes).toUrlText()

    private fun ByteArray.toUrlText(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(this)

    /** An access token and the time until it is used. */
    private class CurrentToken(val token: AccessToken, val usableUntil: Instant)

    private companion object {
        /** How long before its end a token is replaced. */
        val SAFETY_MARGIN = 1.minutes
    }
}
