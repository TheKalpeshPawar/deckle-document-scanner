package com.thekalpeshpawar.documentscanner.core.drive.auth

import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.drive.AccessToken
import com.thekalpeshpawar.documentscanner.core.drive.DriveError
import com.thekalpeshpawar.documentscanner.core.drive.SignInError

/** Access to the app's Drive folder, granted through Google on this device. */
internal interface GoogleAuthorization {
    /** Lets the user choose an account and allow access. */
    suspend fun chooseAccount(): Result<AccessToken, SignInError>

    /** A token of the account [email] without asking the user. */
    suspend fun token(email: String): Result<AccessToken, DriveError>

    /** Removes [token] from Google's cache, so that the next one is new. */
    suspend fun forget(token: AccessToken)
}
