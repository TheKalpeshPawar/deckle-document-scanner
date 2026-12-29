package com.thekalpeshpawar.documentscanner.core.drive

import com.thekalpeshpawar.documentscanner.core.common.EmptyResult
import com.thekalpeshpawar.documentscanner.core.common.Error
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.model.sync.ConnectedAccount
import kotlin.jvm.JvmInline
import kotlinx.coroutines.flow.Flow

/** Short-lived token that gives access to the app's files on Drive. */
@JvmInline
value class AccessToken(val value: String) {
    override fun toString(): String = "AccessToken(hidden)"
}

/** Supplies access tokens of the connected account. */
interface DriveTokenProvider {
    /** A token that is valid now, and that differs from [refused] when Drive did not accept that one. */
    suspend fun accessToken(refused: AccessToken? = null): Result<AccessToken, DriveError>
}

/** Connects a Google account to the app. */
interface DriveAuthClient {
    /** The connected account, or null. */
    val account: Flow<ConnectedAccount?>

    /** Lets the user choose an account and allow access to the app's hidden Drive folder. */
    suspend fun signIn(): Result<ConnectedAccount, SignInError>

    /** Forgets the account and its tokens on this device; the files on Drive stay. */
    suspend fun signOut(): EmptyResult<SignInError>
}

/** Failures of connecting or disconnecting a Google account. */
enum class SignInError : Error {
    /** The user closed the sign-in. */
    CANCELLED,

    /** The user signed in without allowing access to the app's Drive folder. */
    ACCESS_NOT_GRANTED,

    /** Google cannot be reached. */
    NO_CONNECTION,

    /** This device or this build of the app cannot connect an account. */
    NOT_AVAILABLE,

    /** The account or its tokens cannot be stored or removed on this device. */
    TOKEN_STORAGE,

    /** Sign-in failed for another reason. */
    UNKNOWN,
}
