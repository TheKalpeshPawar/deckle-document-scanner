package com.thekalpeshpawar.documentscanner.core.drive

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.hasSize
import assertk.assertions.isBetween
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import com.thekalpeshpawar.documentscanner.core.common.Result
import kotlin.test.Test
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import okio.IOException

class DriveHttpIntegrationTest {
    private val empty = answer("""{"files":[]}""")

    @Test
    fun permanentFailuresAreReportedAtOnce() = runTest {
        listOf(
            failure(400) to DriveError.REFUSED,
            failure(403) to DriveError.REFUSED,
            answer("<html>", 403) to DriveError.REFUSED,
            failure(403, "storageQuotaExceeded") to DriveError.STORAGE_FULL,
            failure(403, "insufficientPermissions") to DriveError.SIGN_IN_REQUIRED,
            failure(404) to DriveError.NOT_FOUND,
            answer("<html>") to DriveError.INVALID_RESPONSE,
            answer("""{"files":[{"id":"f1"}]}""") to DriveError.INVALID_RESPONSE,
        ).forEach { (answer, error) ->
            val server = FakeDriveServer(answer)
            assertThat(server.drive.list()).isEqualTo(Result.Error(error))
            assertThat(server.requests).hasSize(1)
        }
    }

    @Test
    fun temporaryFailuresAreRepeated() = runTest {
        listOf(
            failure(403, "rateLimitExceeded"),
            failure(403, "userRateLimitExceeded"),
            failure(429),
            failure(500),
            failure(503),
        ).forEach { failure ->
            val server = FakeDriveServer(failure, empty)
            assertThat(server.drive.list()).isEqualTo(Result.Success(emptyList()))
            assertThat(server.requests).hasSize(2)
        }
    }

    @Test
    fun repeatingEndsAfterFiveRetriesAndAboutThirtySeconds() = runTest {
        val limited = FakeDriveServer(*Array(6) { failure(429) })
        assertThat(limited.drive.list()).isEqualTo(Result.Error(DriveError.RATE_LIMITED))
        assertThat(limited.requests).hasSize(6)
        assertThat(currentTime).isBetween(31_000L, 36_000L)
        assertThat(FakeDriveServer(*Array(6) { failure(502) }).drive.list()).isEqualTo(Result.Error(DriveError.SERVER))
    }

    @Test
    fun waitingTimeDoubles() {
        (0..4).forEach { retry -> assertThat(Backoff.wait(retry)).isBetween((1 shl retry).seconds, ((1 shl retry) + 1).seconds) }
    }

    @Test
    fun lostConnectionIsReportedAtOnce() = runTest {
        val server = FakeDriveServer({ throw IOException("No network") })
        assertThat(server.drive.list()).isEqualTo(Result.Error(DriveError.NO_CONNECTION))
        assertThat(server.requests).hasSize(1)
    }

    @Test
    fun refusedTokenIsReplacedOnce() = runTest {
        val server = FakeDriveServer(failure(401), empty)
        assertThat(server.drive.list()).isEqualTo(Result.Success(emptyList()))
        assertThat(server.tokens.refused).containsExactly(AccessToken("token-1"))
        assertThat(server.requests.map { it.headers["Authorization"] }).containsExactly("Bearer token-1", "Bearer token-2")
        assertThat(FakeDriveServer(failure(401), failure(401)).drive.list()).isEqualTo(Result.Error(DriveError.SIGN_IN_REQUIRED))
    }

    @Test
    fun withoutATokenNothingIsSent() = runTest {
        val server = FakeDriveServer()
        server.tokens.error = DriveError.SIGN_IN_REQUIRED
        assertThat(server.drive.list()).isEqualTo(Result.Error(DriveError.SIGN_IN_REQUIRED))
        assertThat(server.requests).isEmpty()
    }

    @Test
    fun tokenIsNotPrinted() {
        assertThat(AccessToken("secret").toString()).isEqualTo("AccessToken(hidden)")
    }
}
