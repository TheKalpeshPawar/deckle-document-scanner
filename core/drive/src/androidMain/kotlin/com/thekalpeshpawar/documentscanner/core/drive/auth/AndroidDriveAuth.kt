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
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/** Google sign-in through Google Play services, which also keeps the tokens. */
internal class AndroidDriveAuth(
    private val authorization: GoogleAuthorization,
    private val http: HttpClient,
    private val accounts: AccountDataSource,
    private val dispatchers: DispatcherProvider,
) : DriveAuthClient, DriveTokenProvider {
    override val account: Flow<ConnectedAccount?> = accounts.account

    override suspend fun signIn(): Result<ConnectedAccount, SignInError> {
        val token = when (val chosen = authorization.chooseAccount()) {
            is Result.Error -> return chosen
            is Result.Success -> chosen.data
        }
        return when (val account = accountOf(token, http, dispatchers)) {
            is Result.Error -> Result.Error(account.error.toSignInError())
            is Result.Success -> when (val saved = save(account.data)) {
                is Result.Error -> saved
                is Result.Success -> account
            }
        }
    }

    override suspend fun signOut(): EmptyResult<SignInError> = save(null)

    override suspend fun accessToken(refused: AccessToken?): Result<AccessToken, DriveError> {
        val email = try {
            accounts.account.first()?.email
        } catch (exception: IOException) {
            return Result.Error(DriveError.DEVICE_STORAGE)
        }
        if (email.isNullOrEmpty()) return Result.Error(DriveError.SIGN_IN_REQUIRED)
        refused?.let { authorization.forget(it) }
        return authorization.token(email)
    }

    private suspend fun save(account: ConnectedAccount?): EmptyResult<SignInError> = try {
        accounts.setAccount(account)
        Result.Success(Unit)
    } catch (exception: IOException) {
        Result.Error(SignInError.TOKEN_STORAGE)
    }
}
