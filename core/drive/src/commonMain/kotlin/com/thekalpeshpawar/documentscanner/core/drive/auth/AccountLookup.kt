package com.thekalpeshpawar.documentscanner.core.drive.auth

import com.thekalpeshpawar.documentscanner.core.common.DispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.drive.AccessToken
import com.thekalpeshpawar.documentscanner.core.drive.DriveError
import com.thekalpeshpawar.documentscanner.core.drive.DriveTokenProvider
import com.thekalpeshpawar.documentscanner.core.drive.KtorDriveDataSource
import com.thekalpeshpawar.documentscanner.core.drive.SignInError
import com.thekalpeshpawar.documentscanner.core.model.sync.ConnectedAccount
import io.ktor.client.HttpClient

/** Permission for the app's hidden Drive folder. */
internal const val DRIVE_SCOPE = "https://www.googleapis.com/auth/drive.appdata"

/** Asks Drive which account [token] belongs to. */
internal suspend fun accountOf(
    token: AccessToken,
    http: HttpClient,
    dispatchers: DispatcherProvider,
): Result<ConnectedAccount, DriveError> {
    val tokens = object : DriveTokenProvider {
        override suspend fun accessToken(refused: AccessToken?): Result<AccessToken, DriveError> = Result.Success(token)
    }
    return KtorDriveDataSource(http, tokens, dispatchers).account()
}

/** The sign-in failure that this failure of a request causes. */
internal fun DriveError.toSignInError(): SignInError =
    if (this == DriveError.NO_CONNECTION) SignInError.NO_CONNECTION else SignInError.UNKNOWN
