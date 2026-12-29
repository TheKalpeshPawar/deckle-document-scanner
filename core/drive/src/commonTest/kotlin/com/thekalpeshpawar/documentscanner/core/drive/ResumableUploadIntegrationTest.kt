package com.thekalpeshpawar.documentscanner.core.drive

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.hasSize
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import com.thekalpeshpawar.documentscanner.core.common.Result
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.url
import io.ktor.http.HttpMethod
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.uuid.Uuid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import okio.IOException
import okio.SYSTEM

class ResumableUploadIntegrationTest {
    private val path = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "upload-${Uuid.random()}.pdf"
    private val lost: Answer = { throw IOException("Connection lost") }
    private val done = answer(FILE_JSON)

    @AfterTest
    fun deleteFile() = FileSystem.SYSTEM.delete(path)

    @Test
    fun contentIsSentInChunks() = check(
        listOf(received(3), received(7), done),
        listOf("bytes 0-3/10" to "0123", "bytes 4-7/10" to "4567", "bytes 8-9/10" to "89"),
    )

    @Test
    fun uploadContinuesAfterTheLastReceivedByte() = check(
        listOf(received(3), lost, received(5), done),
        listOf("bytes 0-3/10" to "0123", "bytes 4-7/10" to "4567", "bytes */10" to "", "bytes 6-9/10" to "6789"),
    )

    @Test
    fun uploadStartsAtZeroWhenNothingArrived() = check(
        listOf(failure(503), received(null), received(3), received(7), done),
        listOf(
            "bytes 0-3/10" to "0123",
            "bytes */10" to "",
            "bytes 0-3/10" to "0123",
            "bytes 4-7/10" to "4567",
            "bytes 8-9/10" to "89",
        ),
    )

    @Test
    fun lostAnswerToTheLastChunkIsRecovered() = check(
        listOf(received(3), received(7), lost, done),
        listOf("bytes 0-3/10" to "0123", "bytes 4-7/10" to "4567", "bytes 8-9/10" to "89", "bytes */10" to ""),
    )

    @Test
    fun expiredUploadStartsAgainOnce() = runTest {
        val again = FakeDriveServer(session(), received(3), failure(404), session("$SESSION-2"), received(3), received(7), done)
        assertThat(upload(again)).isEqualTo(Result.Success(uploaded))
        assertThat(again.requests.map { it.method.value }).containsExactly("POST", "PUT", "PUT", "POST", "PUT", "PUT", "PUT")
        val never = FakeDriveServer(session(), failure(404), session(), failure(410))
        assertThat(upload(never)).isEqualTo(Result.Error(DriveError.REFUSED))
    }

    @Test
    fun uploadGivesUpAfterFiveRetriesWithoutProgress() = runTest {
        val server = FakeDriveServer(session(), *Array(6) { lost })
        assertThat(upload(server)).isEqualTo(Result.Error(DriveError.NO_CONNECTION))
        assertThat(server.requests).hasSize(7)
    }

    @Test
    fun uploadGivesUpWhenChunksNeverArrive() = runTest {
        val answers = Array(12) { received(null) }
        assertThat(upload(FakeDriveServer(session(), *answers))).isEqualTo(Result.Error(DriveError.SERVER))
    }

    @Test
    fun progressResetsTheRetries() = runTest {
        val interruptions = Array(4) { lost }
        val server = FakeDriveServer(session(), *interruptions, received(3), *interruptions, received(7), *interruptions, done)
        assertThat(upload(server)).isEqualTo(Result.Success(uploaded))
    }

    @Test
    fun fullStorageEndsTheUpload() = runTest {
        val full = failure(403, "storageQuotaExceeded")
        assertThat(upload(FakeDriveServer(full))).isEqualTo(Result.Error(DriveError.STORAGE_FULL))
        assertThat(upload(FakeDriveServer(session(), received(3), full))).isEqualTo(Result.Error(DriveError.STORAGE_FULL))
    }

    @Test
    fun refusedTokenDuringTheUploadIsReplaced() = runTest {
        val server = FakeDriveServer(session(), received(3), failure(401), received(7), done)
        assertThat(upload(server)).isEqualTo(Result.Success(uploaded))
        assertThat(server.requests[3].body.toByteArray().decodeToString()).isEqualTo("4567")
    }

    @Test
    fun missingSessionAddressIsAnInvalidResponse() = runTest {
        assertThat(upload(FakeDriveServer(answer("")))).isEqualTo(Result.Error(DriveError.INVALID_RESPONSE))
    }

    @Test
    fun missingOrEmptyFileSendsNothing() = runTest {
        val server = FakeDriveServer()
        assertThat(upload(server, text = null)).isEqualTo(Result.Error(DriveError.DEVICE_STORAGE))
        assertThat(upload(server, text = "")).isEqualTo(Result.Error(DriveError.DEVICE_STORAGE))
        assertThat(server.requests).isEmpty()
    }

    private val uploaded = UploadOutcome.Uploaded(
        FileDto("f1", "Invoice", "application/pdf", "abc", mapOf("pageCount" to "3", "revision" to "17")),
    )

    /** Uploads ten bytes against [answers] and compares the range and body of every request. */
    private fun check(answers: List<Answer>, requests: List<Pair<String, String>>) = runTest {
        val server = FakeDriveServer(session(), *answers.toTypedArray())
        assertThat(upload(server)).isEqualTo(Result.Success(uploaded))
        assertThat(server.requests.drop(1).map { it.headers["Content-Range"] to it.body.toByteArray().decodeToString() })
            .isEqualTo(requests)
    }

    private suspend fun upload(server: FakeDriveServer, text: String? = "0123456789"): Result<UploadOutcome, DriveError> {
        if (text != null) FileSystem.SYSTEM.write(path) { writeUtf8(text) }
        val uploads = ResumableUpload(DriveHttp(server.client, server.tokens), Dispatchers.IO, chunkSize = 4)
        return uploads.run(FileUploadContent(path, "application/pdf")) {
            method = HttpMethod.Post
            url("https://www.googleapis.com/upload/drive/v3/files")
        }
    }
}
