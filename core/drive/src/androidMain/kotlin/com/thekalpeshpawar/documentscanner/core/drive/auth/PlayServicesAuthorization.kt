package com.thekalpeshpawar.documentscanner.core.drive.auth

import android.accounts.Account
import android.content.Context
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.thekalpeshpawar.documentscanner.core.common.DispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.drive.AccessToken
import com.thekalpeshpawar.documentscanner.core.drive.DriveError
import com.thekalpeshpawar.documentscanner.core.drive.SignInError
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/** [GoogleAuthorization] of Google Play services. */
internal class PlayServicesAuthorization(
    context: Context,
    private val activity: CurrentActivity,
    private val dispatchers: DispatcherProvider,
) : GoogleAuthorization {
    private val client = Identity.getAuthorizationClient(context)

    override suspend fun chooseAccount(): Result<AccessToken, SignInError> = try {
        val request = request().setPrompt(AuthorizationRequest.Prompt.SELECT_ACCOUNT).build()
        val answer = client.authorize(request).await()
        val window = answer.pendingIntent
        val result = if (answer.hasResolution() && window != null) {
            val closed = withContext(dispatchers.main) { activity.open(window.intentSender) }
            client.getAuthorizationResultFromIntent(closed.data)
        } else {
            answer
        }
        val token = result.driveToken()
        if (token == null) Result.Error(SignInError.ACCESS_NOT_GRANTED) else Result.Success(token)
    } catch (exception: ApiException) {
        Result.Error(signInErrorOf(exception.statusCode))
    }

    override suspend fun token(email: String): Result<AccessToken, DriveError> = try {
        val request = request().setAccount(Account(email, "com.google")).build()
        val token = client.authorize(request).await().driveToken()
        if (token == null) Result.Error(DriveError.SIGN_IN_REQUIRED) else Result.Success(token)
    } catch (exception: ApiException) {
        Result.Error(driveErrorOf(exception.statusCode))
    }

    override suspend fun forget(token: AccessToken) {
        try {
            client.clearToken(ClearTokenRequest.builder().setToken(token.value).build()).await()
        } catch (exception: ApiException) {
            return
        }
    }

    private fun request() = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(DRIVE_SCOPE)))

    /** The token when it gives access to the Drive folder, otherwise null. */
    private fun AuthorizationResult.driveToken(): AccessToken? =
        accessToken?.takeIf { !hasResolution() && DRIVE_SCOPE in grantedScopes }?.let(::AccessToken)
}

/** The failure for the status [code] of a sign-in. */
internal fun signInErrorOf(code: Int): SignInError = when (code) {
    CommonStatusCodes.CANCELED -> SignInError.CANCELLED
    CommonStatusCodes.NETWORK_ERROR, CommonStatusCodes.TIMEOUT -> SignInError.NO_CONNECTION
    CommonStatusCodes.API_NOT_CONNECTED,
    ConnectionResult.SERVICE_MISSING,
    ConnectionResult.SERVICE_DISABLED,
    ConnectionResult.SERVICE_VERSION_UPDATE_REQUIRED,
    ConnectionResult.SERVICE_INVALID,
    -> SignInError.NOT_AVAILABLE
    else -> SignInError.UNKNOWN
}

/** The failure for the status [code] of a token request. */
internal fun driveErrorOf(code: Int): DriveError = when (code) {
    CommonStatusCodes.NETWORK_ERROR, CommonStatusCodes.TIMEOUT -> DriveError.NO_CONNECTION
    CommonStatusCodes.SIGN_IN_REQUIRED, CommonStatusCodes.INVALID_ACCOUNT -> DriveError.SIGN_IN_REQUIRED
    else -> DriveError.REFUSED
}
