package com.thekalpeshpawar.documentscanner.core.drive

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.hasSize
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.model.id.DriveFileId
import com.thekalpeshpawar.documentscanner.core.model.id.DriveVersion
import com.thekalpeshpawar.documentscanner.core.model.sync.ConnectedAccount
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.writeFully
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.uuid.Uuid
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okio.FileSystem
import okio.IOException
import okio.SYSTEM

class KtorDriveDataSourceIntegrationTest {
    private val id = DriveFileId("f1")
    private val details = DriveFileDetails("Invoice", mapOf("pageCount" to "3"))
    private val file = DriveFile(id, DriveVersion(17), details, "application/pdf", "abc")
    private val folder = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "drive-${Uuid.random()}"

    @AfterTest
    fun deleteFiles() = FileSystem.SYSTEM.deleteRecursively(folder)

    @Test
    fun accountIsRead() = runTest {
        val server = FakeDriveServer(answer("""{"user":{"permissionId":"108","emailAddress":"name@example.com"}}"""))
        assertThat(server.drive.account()).isEqualTo(Result.Success(ConnectedAccount("108", "name@example.com")))
        assertThat(server.requests.single().headers["Authorization"]).isEqualTo("Bearer token-1")
    }

    @Test
    fun listJoinsAllPartsOfTheHiddenFolder() = runTest {
        val server = FakeDriveServer(
            answer("""{"nextPageToken":"n+/=","files":[$FILE_JSON]}"""),
            answer("""{"files":[{"id":"f2","name":"Ünï 📄","mimeType":"text/plain","appProperties":{"revision":"9007199254740993"}}]}"""),
        )
        assertThat(server.drive.list().getOrNull().orEmpty()).containsExactly(
            file,
            DriveFile(DriveFileId("f2"), DriveVersion(9007199254740993), DriveFileDetails("Ünï 📄"), "text/plain", null),
        )
        assertThat(server.requests.map { it.url.parameters["spaces"] }).containsExactly("appDataFolder", "appDataFolder")
        assertThat(server.requests.map { it.url.parameters["pageToken"] }).containsExactly(null, "n+/=")
    }

    @Test
    fun listFailsWhenOnePartFails() = runTest {
        val server = FakeDriveServer(answer("""{"nextPageToken":"next","files":[$FILE_JSON]}"""), failure(400))
        assertThat(server.drive.list()).isEqualTo(Result.Error(DriveError.REFUSED))
    }

    @Test
    fun emptyFolderIsAnEmptyList() = runTest {
        assertThat(FakeDriveServer(answer("""{"files":[]}""")).drive.list().getOrNull().orEmpty()).isEmpty()
    }

    @Test
    fun newIdIsReservedInTheHiddenFolder() = runTest {
        val server = FakeDriveServer(answer("""{"ids":["f9"],"space":"appDataFolder"}"""), answer("""{"ids":[]}"""))
        assertThat(server.drive.newFileId()).isEqualTo(Result.Success(DriveFileId("f9")))
        assertThat(server.requests.single().url.parameters["space"]).isEqualTo("appDataFolder")
        assertThat(server.drive.newFileId()).isEqualTo(Result.Error(DriveError.INVALID_RESPONSE))
    }

    @Test
    fun createSendsDetailsThenContent() = runTest {
        val server = FakeDriveServer(session(), answer(FILE_JSON))
        assertThat(server.drive.create(id, details, pdf("hello"))).isEqualTo(Result.Success(file))
        val (start, upload) = server.requests
        assertThat(start.method.value).isEqualTo("POST")
        assertThat(start.url.parameters["uploadType"]).isEqualTo("resumable")
        assertThat(start.headers["X-Upload-Content-Length"]).isEqualTo("5")
        val body = start.body.toByteArray().decodeToString().replace(Regex(""""revision":"[1-9]\d*""""), """"revision":"new"""")
        assertThat(Json.parseToJsonElement(body)).isEqualTo(
            Json.parseToJsonElement(
                """{"name":"Invoice","appProperties":{"pageCount":"3","revision":"new"},"id":"f1","parents":["appDataFolder"],"mimeType":"application/pdf"}""",
            ),
        )
        assertThat(upload.url.toString()).isEqualTo(SESSION)
        assertThat(upload.headers["Content-Range"]).isEqualTo("bytes 0-4/5")
        assertThat(upload.body.toByteArray().decodeToString()).isEqualTo("hello")
    }

    @Test
    fun createReplacesAFileFromAnEarlierAttempt() = runTest {
        val server = FakeDriveServer(failure(409), session(), answer(FILE_JSON))
        assertThat(server.drive.create(id, details, pdf("hello"))).isEqualTo(Result.Success(file))
        assertThat(server.requests.map { it.method.value }).containsExactly("POST", "PATCH", "PUT")
    }

    @Test
    fun createReplacesAFileThatIsRefusedAtTheEnd() = runTest {
        val server = FakeDriveServer(session(), failure(409), session(), answer(FILE_JSON))
        assertThat(server.drive.create(id, details, pdf("hello"))).isEqualTo(Result.Success(file))
        assertThat(server.requests.map { it.method.value }).containsExactly("POST", "PUT", "PATCH", "PUT")
    }

    @Test
    fun everyChangeHasANewRevision() = runTest {
        val server = FakeDriveServer(answer(FILE_JSON), answer(FILE_JSON))
        repeat(2) { server.drive.update(id, details) }
        assertThat(server.requests.map { it.body.toByteArray().decodeToString() }.distinct()).hasSize(2)
    }

    @Test
    fun updateWithoutContentSendsOnlyDetails() = runTest {
        val server = FakeDriveServer(answer(FILE_JSON))
        assertThat(server.drive.update(id, details)).isEqualTo(Result.Success(file))
        val request = server.requests.single()
        assertThat(request.method.value).isEqualTo("PATCH")
        assertThat(request.url.encodedPath).isEqualTo("/drive/v3/files/f1")
        val body = Json.parseToJsonElement(request.body.toByteArray().decodeToString()).jsonObject
        assertThat(body.keys).isEqualTo(setOf("name", "appProperties"))
    }

    @Test
    fun updateOfAMissingFileIsNotFound() = runTest {
        assertThat(FakeDriveServer(failure(404)).drive.update(id, details)).isEqualTo(Result.Error(DriveError.NOT_FOUND))
        assertThat(FakeDriveServer(failure(404)).drive.update(id, details, pdf("x")))
            .isEqualTo(Result.Error(DriveError.NOT_FOUND))
    }

    @Test
    fun downloadSavesTheContent() = runTest {
        val target = folder / "new" / "file.pdf"
        val server = FakeDriveServer(answer("content"))
        assertThat(server.drive.download(id, target)).isEqualTo(Result.Success(Unit))
        assertThat(FileSystem.SYSTEM.read(target) { readUtf8() }).isEqualTo("content")
        assertThat(FileSystem.SYSTEM.list(target.parent!!)).hasSize(1)
        assertThat(server.requests.single().url.parameters["alt"]).isEqualTo("media")
    }

    @Test
    fun interruptedDownloadKeepsTheOldFile() = runTest {
        val target = folder / "file.pdf"
        FileSystem.SYSTEM.createDirectories(folder)
        FileSystem.SYSTEM.write(target) { writeUtf8("old") }
        val server = FakeDriveServer({
            val body = ByteChannel()
            body.writeFully("half".encodeToByteArray())
            body.flush()
            body.cancel(IOException("Connection lost"))
            respond(body)
        })
        assertThat(server.drive.download(id, target)).isEqualTo(Result.Error(DriveError.NO_CONNECTION))
        assertThat(FileSystem.SYSTEM.read(target) { readUtf8() }).isEqualTo("old")
        assertThat(FileSystem.SYSTEM.list(folder)).containsExactly(target)
    }

    @Test
    fun shortDownloadIsAnError() = runTest {
        val target = folder / "file.pdf"
        val server = FakeDriveServer({ respond("half", headers = headersOf("Content-Length", "8")) })
        assertThat(server.drive.download(id, target)).isEqualTo(Result.Error(DriveError.NO_CONNECTION))
        assertThat(FileSystem.SYSTEM.list(folder)).isEmpty()
    }

    @Test
    fun failedDownloadCreatesNoFile() = runTest {
        val target = folder / "file.pdf"
        assertThat(FakeDriveServer(failure(404)).drive.download(id, target)).isEqualTo(Result.Error(DriveError.NOT_FOUND))
        assertThat(FileSystem.SYSTEM.exists(target)).isFalse()
    }

    @Test
    fun downloadToAnUnusableFolderIsADeviceError() = runTest {
        FileSystem.SYSTEM.createDirectories(folder)
        FileSystem.SYSTEM.write(folder / "file") { writeUtf8("not a folder") }
        assertThat(FakeDriveServer(answer("content")).drive.download(id, folder / "file" / "file.pdf"))
            .isEqualTo(Result.Error(DriveError.DEVICE_STORAGE))
    }

    @Test
    fun readReturnsTheBytes() = runTest {
        assertThat(FakeDriveServer(answer("{}")).drive.read(id).getOrNull()?.decodeToString()).isEqualTo("{}")
        assertThat(FakeDriveServer(failure(404)).drive.read(id).getOrNull()).isNull()
    }

    @Test
    fun deletingAMissingFileSucceeds() = runTest {
        assertThat(FakeDriveServer(answer("", 204)).drive.delete(id)).isEqualTo(Result.Success(Unit))
        assertThat(FakeDriveServer(failure(404)).drive.delete(id)).isEqualTo(Result.Success(Unit))
        assertThat(FakeDriveServer(failure(403)).drive.delete(id)).isEqualTo(Result.Error(DriveError.REFUSED))
    }

    private fun pdf(text: String) = BytesUploadContent(text.encodeToByteArray(), "application/pdf")
}
