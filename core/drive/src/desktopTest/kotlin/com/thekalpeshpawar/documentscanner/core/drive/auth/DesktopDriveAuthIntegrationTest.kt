package com.thekalpeshpawar.documentscanner.core.drive.auth

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.hasLength
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.thekalpeshpawar.documentscanner.core.common.DefaultDispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.datastore.AccountDataSource
import com.thekalpeshpawar.documentscanner.core.datastore.createPreferencesStore
import com.thekalpeshpawar.documentscanner.core.drive.AccessToken
import com.thekalpeshpawar.documentscanner.core.drive.Answer
import com.thekalpeshpawar.documentscanner.core.drive.DriveError
import com.thekalpeshpawar.documentscanner.core.drive.FakeDriveServer
import com.thekalpeshpawar.documentscanner.core.drive.SignInError
import com.thekalpeshpawar.documentscanner.core.drive.answer
import com.thekalpeshpawar.documentscanner.core.model.sync.ConnectedAccount
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.Parameters
import io.ktor.http.Url
import io.ktor.http.parseQueryString
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.security.MessageDigest
import java.util.Base64
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class DesktopDriveAuthIntegrationTest {
    private val passwords = FakePasswordStore()
    private val settings = Files.createTempDirectory("settings").resolve("test.preferences_pb")
    private val accounts = AccountDataSource(createPreferencesStore { settings.toString() })
    private val clock = object : Clock {
        var time = Instant.fromEpochSeconds(1_000_000)

        override fun now(): Instant = time
    }
    private val account = answer("""{"user":{"permissionId":"108","emailAddress":"name@example.com"}}""")
    private var page: Parameters? = null

    @Test
    fun signInStoresTheTokenOfTheAccount() = runBlocking {
        val server = FakeDriveServer(tokens("access", refresh = "refresh"), account)
        val auth = auth(server, browser = replyWith { "code=4%2Fabc&state=$it" })
        assertThat(auth.signIn()).isEqualTo(Result.Success(ConnectedAccount("108", "name@example.com")))
        assertThat(passwords.token).isEqualTo("refresh")
        assertThat(auth.account.first()).isEqualTo(ConnectedAccount("108", "name@example.com"))
        assertThat(auth.accessToken()).isEqualTo(Result.Success(AccessToken("access")))

        val form = parseQueryString(server.requests.first().body.toByteArray().decodeToString())
        assertThat(form["code"]).isEqualTo("4/abc")
        assertThat(form["client_id"]).isEqualTo("id")
        assertThat(form["client_secret"]).isEqualTo("secret")
        assertThat(form["redirect_uri"]).isEqualTo(page?.get("redirect_uri"))
        val verifier = form["code_verifier"].orEmpty()
        assertThat(verifier).hasLength(43)
        val hash = MessageDigest.getInstance("SHA-256").digest(verifier.encodeToByteArray())
        assertThat(page?.get("code_challenge")).isEqualTo(Base64.getUrlEncoder().withoutPadding().encodeToString(hash))
        assertThat(page?.get("scope")).isEqualTo(SCOPE)
    }

    @Test
    fun foreignRequestsAreIgnored() = runBlocking {
        val server = FakeDriveServer(tokens("access", refresh = "refresh"), account)
        val statuses = mutableListOf<Int>()
        val auth = auth(server) { address ->
            thread {
                listOf("code=evil&state=wrong", "code=evil", "", "code=good&state=${address["state"]}")
                    .forEach { statuses += call("${address["redirect_uri"]}/?$it") }
            }
        }
        auth.signIn()
        val form = parseQueryString(server.requests.first().body.toByteArray().decodeToString())
        assertThat(form["code"]).isEqualTo("good")
        assertThat(statuses.take(3)).containsExactly(404, 404, 404)
    }

    @Test
    fun endedSignInsStoreNothing() = runBlocking {
        val granted = replyWith { "code=1&state=$it" }
        val cases = listOf(
            Triple(replyWith { "error=access_denied&state=$it" }, emptyList(), SignInError.CANCELLED),
            Triple(replyWith { "error=org_internal&state=$it" }, emptyList(), SignInError.UNKNOWN),
            Triple({ _: Parameters -> }, emptyList(), SignInError.CANCELLED),
            Triple(granted, listOf(tokens("access", "refresh", scope = "openid")), SignInError.ACCESS_NOT_GRANTED),
            Triple(granted, listOf(tokens("access", refresh = null)), SignInError.UNKNOWN),
            Triple(granted, listOf<Answer>({ throw IOException("No network") }), SignInError.NO_CONNECTION),
            Triple(granted, listOf(answer("""{"error":"invalid_client"}""", 401)), SignInError.UNKNOWN),
        )
        cases.forEach { (browser, answers, error) ->
            val auth = auth(FakeDriveServer(*answers.toTypedArray()), timeout = 300.milliseconds, browser)
            assertThat(auth.signIn()).isEqualTo(Result.Error(error))
            assertThat(passwords.token).isNull()
        }
    }

    @Test
    fun tokenIsRenewedOnlyWhenNeeded() = runBlocking {
        passwords.token = "refresh"
        val server = FakeDriveServer(tokens("one"), tokens("two"), tokens("three"))
        val auth = auth(server)
        assertThat(auth.accessToken()).isEqualTo(Result.Success(AccessToken("one")))
        assertThat(auth.accessToken()).isEqualTo(Result.Success(AccessToken("one")))
        clock.time += 1.hours
        assertThat(auth.accessToken()).isEqualTo(Result.Success(AccessToken("two")))
        assertThat(auth.accessToken(refused = AccessToken("one"))).isEqualTo(Result.Success(AccessToken("two")))
        assertThat(auth.accessToken(refused = AccessToken("two"))).isEqualTo(Result.Success(AccessToken("three")))
        val form = parseQueryString(server.requests.first().body.toByteArray().decodeToString())
        assertThat(form["grant_type"]).isEqualTo("refresh_token")
        assertThat(form["refresh_token"]).isEqualTo("refresh")
    }

    @Test
    fun failedRenewalsKeepTheStoredToken() = runBlocking {
        passwords.token = "refresh"
        val auth = auth(
            FakeDriveServer(
                answer("""{"error":"invalid_grant"}""", 400),
                answer("""{"error":"invalid_client"}""", 401),
                answer("", 503),
                { throw IOException("No network") },
            ),
        )
        listOf(DriveError.SIGN_IN_REQUIRED, DriveError.REFUSED, DriveError.SERVER, DriveError.NO_CONNECTION).forEach {
            assertThat(auth.accessToken()).isEqualTo(Result.Error(it))
        }
        assertThat(passwords.token).isEqualTo("refresh")
    }

    @Test
    fun signOutForgetsTheTokensWithoutARequest() = runBlocking {
        passwords.token = "refresh"
        val server = FakeDriveServer(tokens("one"))
        val auth = auth(server)
        accounts.setAccount(ConnectedAccount("108", "name@example.com"))
        auth.accessToken()
        assertThat(auth.signOut()).isEqualTo(Result.Success(Unit))
        assertThat(auth.account.first()).isNull()
        assertThat(auth.accessToken()).isEqualTo(Result.Error(DriveError.SIGN_IN_REQUIRED))
        assertThat(server.requests.drop(1)).isEmpty()
    }

    private fun auth(
        server: FakeDriveServer,
        timeout: Duration = 10.seconds,
        browser: (Parameters) -> Unit = {},
    ) = DesktopDriveAuth(
        client = GoogleClient("id", "secret"),
        http = server.client,
        storage = RefreshTokenStorage(Files.createTempDirectory("token").resolve("file")) { passwords },
        accounts = accounts,
        dispatchers = DefaultDispatcherProvider(),
        openBrowser = { address ->
            Url(address).parameters.let {
                page = it
                browser(it)
            }
            true
        },
        clock = clock,
        signInTimeout = timeout,
    )

    /** A browser that returns to the app with the query [reply] makes from the state. */
    private fun replyWith(reply: (String) -> String): (Parameters) -> Unit = { address ->
        thread { call("${address["redirect_uri"]}/?${reply(address["state"].orEmpty())}") }
    }

    private fun call(address: String): Int = (URI(address).toURL().openConnection() as HttpURLConnection).responseCode

    private fun tokens(access: String, refresh: String? = null, scope: String = SCOPE): Answer {
        val refreshField = refresh?.let { ""","refresh_token":"$it"""" }.orEmpty()
        return answer("""{"access_token":"$access","expires_in":3599,"scope":"$scope","token_type":"Bearer"$refreshField}""")
    }

    private companion object {
        const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    }
}
