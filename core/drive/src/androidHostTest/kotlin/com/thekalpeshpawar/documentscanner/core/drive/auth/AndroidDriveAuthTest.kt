package com.thekalpeshpawar.documentscanner.core.drive.auth

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.thekalpeshpawar.documentscanner.core.common.DefaultDispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.datastore.AccountDataSource
import com.thekalpeshpawar.documentscanner.core.datastore.createPreferencesStore
import com.thekalpeshpawar.documentscanner.core.drive.AccessToken
import com.thekalpeshpawar.documentscanner.core.drive.DriveError
import com.thekalpeshpawar.documentscanner.core.drive.FakeDriveServer
import com.thekalpeshpawar.documentscanner.core.drive.SignInError
import com.thekalpeshpawar.documentscanner.core.drive.answer
import com.thekalpeshpawar.documentscanner.core.drive.failure
import com.thekalpeshpawar.documentscanner.core.model.sync.ConnectedAccount
import java.nio.file.Files
import kotlin.test.Test
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class AndroidDriveAuthTest {
    private val settings = Files.createTempDirectory("settings").resolve("test.preferences_pb")
    private val accounts = AccountDataSource(createPreferencesStore { settings.toString() })
    private val google = FakeAuthorization()
    private val account = ConnectedAccount("108", "name@example.com")
    private val server = FakeDriveServer(answer("""{"user":{"permissionId":"108","emailAddress":"name@example.com"}}"""))

    @Test
    fun signInSavesTheChosenAccount() = runTest {
        val auth = auth(server)
        assertThat(auth.signIn()).isEqualTo(Result.Success(account))
        assertThat(auth.account.first()).isEqualTo(account)
        assertThat(server.requests.single().headers["Authorization"]).isEqualTo("Bearer chosen")
    }

    @Test
    fun failedSignInKeepsTheEarlierAccount() = runTest {
        accounts.setAccount(account)
        google.choice = Result.Error(SignInError.CANCELLED)
        assertThat(auth(FakeDriveServer()).signIn()).isEqualTo(Result.Error(SignInError.CANCELLED))
        google.choice = Result.Success(AccessToken("chosen"))
        assertThat(auth(FakeDriveServer(failure(403))).signIn()).isEqualTo(Result.Error(SignInError.UNKNOWN))
        assertThat(accounts.account.first()).isEqualTo(account)
    }

    @Test
    fun tokenBelongsToTheConnectedAccount() = runTest {
        accounts.setAccount(account)
        val auth = auth(FakeDriveServer())
        assertThat(auth.accessToken()).isEqualTo(Result.Success(AccessToken("token of name@example.com")))
        assertThat(google.forgotten).isEmpty()
        auth.accessToken(refused = AccessToken("old"))
        assertThat(google.forgotten).containsExactly(AccessToken("old"))
    }

    @Test
    fun signedOutDeviceGetsNoToken() = runTest {
        accounts.setAccount(account)
        val auth = auth(FakeDriveServer())
        assertThat(auth.signOut()).isEqualTo(Result.Success(Unit))
        assertThat(auth.account.first()).isNull()
        assertThat(auth.accessToken()).isEqualTo(Result.Error(DriveError.SIGN_IN_REQUIRED))
    }

    @Test
    fun statusCodesOfGoogleAreTranslated() {
        assertThat(listOf(16, 7, 15, 1, 17, 10, 8).map(::signInErrorOf)).containsExactly(
            SignInError.CANCELLED,
            SignInError.NO_CONNECTION,
            SignInError.NO_CONNECTION,
            SignInError.NOT_AVAILABLE,
            SignInError.NOT_AVAILABLE,
            SignInError.UNKNOWN,
            SignInError.UNKNOWN,
        )
        assertThat(listOf(7, 4, 5, 10).map(::driveErrorOf)).containsExactly(
            DriveError.NO_CONNECTION,
            DriveError.SIGN_IN_REQUIRED,
            DriveError.SIGN_IN_REQUIRED,
            DriveError.REFUSED,
        )
    }

    private fun auth(server: FakeDriveServer) =
        AndroidDriveAuth(google, server.client, accounts, DefaultDispatcherProvider())
}

/** Google's part of the sign-in without a device. */
private class FakeAuthorization : GoogleAuthorization {
    var choice: Result<AccessToken, SignInError> = Result.Success(AccessToken("chosen"))
    val forgotten = mutableListOf<AccessToken>()

    override suspend fun chooseAccount(): Result<AccessToken, SignInError> = choice

    override suspend fun token(email: String): Result<AccessToken, DriveError> =
        Result.Success(AccessToken("token of $email"))

    override suspend fun forget(token: AccessToken) {
        forgotten += token
    }
}
