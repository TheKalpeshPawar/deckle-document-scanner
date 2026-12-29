package com.thekalpeshpawar.documentscanner.core.drive

import com.thekalpeshpawar.documentscanner.core.common.DispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.EmptyResult
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.map
import com.thekalpeshpawar.documentscanner.core.model.id.DriveFileId
import com.thekalpeshpawar.documentscanner.core.model.sync.ConnectedAccount
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.parameter
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlin.uuid.Uuid
import kotlinx.coroutines.withContext
import okio.BufferedSink
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath
import okio.SYSTEM
import okio.buffer
import okio.use

/** [DriveDataSource] on the Drive REST API, version 3. */
internal class KtorDriveDataSource(
    client: HttpClient,
    tokens: DriveTokenProvider,
    private val dispatchers: DispatcherProvider,
    private val fileSystem: FileSystem = FileSystem.SYSTEM,
) : DriveDataSource {
    private val http = DriveHttp(client, tokens)
    private val uploads = ResumableUpload(http, dispatchers.io)

    override suspend fun account(): Result<ConnectedAccount, DriveError> =
        get<AboutDto>("$API/about") { parameter("fields", "user(permissionId,emailAddress)") }
            .map { it.user.toConnectedAccount() }

    override suspend fun list(): Result<List<DriveFile>, DriveError> {
        val files = mutableListOf<FileDto>()
        var pageToken: String? = null
        do {
            val page = get<FileListDto>("$API/files") {
                parameter("spaces", FOLDER)
                parameter("pageSize", 1000)
                parameter("fields", "nextPageToken,files($FILE_FIELDS)")
                parameter("pageToken", pageToken)
            }
            when (page) {
                is Result.Error -> return page
                is Result.Success -> {
                    files += page.data.files
                    pageToken = page.data.nextPageToken
                }
            }
        } while (pageToken != null)
        return Result.Success(files.map { it.toDriveFile() })
    }

    override suspend fun newFileId(): Result<DriveFileId, DriveError> {
        val generated = get<GeneratedIdsDto>("$API/files/generateIds") {
            parameter("count", 1)
            parameter("space", FOLDER)
        }
        return when (generated) {
            is Result.Error -> generated
            is Result.Success -> generated.data.ids.firstOrNull()?.let { Result.Success(DriveFileId(it)) }
                ?: Result.Error(DriveError.INVALID_RESPONSE)
        }
    }

    override suspend fun create(
        id: DriveFileId,
        details: DriveFileDetails,
        content: UploadContent,
    ): Result<DriveFile, DriveError> {
        val outcome = uploads.run(content) {
            method = HttpMethod.Post
            url("$UPLOAD_API/files")
            uploadParameters()
            json(FileDetailsDto(details.name, details.propertiesWithNewRevision(), id.value, listOf(FOLDER), content.mimeType))
        }
        return when (outcome) {
            is Result.Error -> outcome
            is Result.Success -> when (val upload = outcome.data) {
                is UploadOutcome.Uploaded -> Result.Success(upload.file.toDriveFile())
                UploadOutcome.AlreadyExists -> update(id, details, content)
            }
        }
    }

    override suspend fun update(
        id: DriveFileId,
        details: DriveFileDetails,
        content: UploadContent?,
    ): Result<DriveFile, DriveError> {
        if (content == null) {
            return http.sendRetrying(
                request = {
                    method = HttpMethod.Patch
                    url("$API/files/${id.value}")
                    parameter("fields", FILE_FIELDS)
                    json(FileDetailsDto(details.name, details.propertiesWithNewRevision()))
                },
                read = { it.json<FileDto>() },
            ).map { it.toDriveFile() }
        }
        val outcome = uploads.run(content) {
            method = HttpMethod.Patch
            url("$UPLOAD_API/files/${id.value}")
            uploadParameters()
            json(FileDetailsDto(details.name, details.propertiesWithNewRevision(), mimeType = content.mimeType))
        }
        return when (outcome) {
            is Result.Error -> outcome
            is Result.Success -> when (val upload = outcome.data) {
                is UploadOutcome.Uploaded -> Result.Success(upload.file.toDriveFile())
                UploadOutcome.AlreadyExists -> Result.Error(DriveError.REFUSED)
            }
        }
    }

    override suspend fun download(id: DriveFileId, destination: Path): EmptyResult<DriveError> =
        content(id) { response -> save(response, destination) }

    override suspend fun read(id: DriveFileId): Result<ByteArray, DriveError> =
        content(id) { response -> Result.Success(response.bodyAsBytes()) }

    override suspend fun delete(id: DriveFileId): EmptyResult<DriveError> = http.sendRetrying(
        request = {
            method = HttpMethod.Delete
            url("$API/files/${id.value}")
        },
        read = { response ->
            val isGone = response.status.isSuccess() || response.status == HttpStatusCode.NotFound
            if (isGone) Result.Success(Unit) else Result.Error(response.driveError())
        },
    )

    private suspend inline fun <reified T> get(
        address: String,
        crossinline parameters: HttpRequestBuilder.() -> Unit,
    ): Result<T, DriveError> = http.sendRetrying(
        request = {
            url(address)
            parameters()
        },
        read = { it.json<T>() },
    )

    private suspend fun <T> content(
        id: DriveFileId,
        read: suspend (HttpResponse) -> Result<T, DriveError>,
    ): Result<T, DriveError> = http.sendRetrying(
        request = {
            url("$API/files/${id.value}")
            parameter("alt", "media")
        },
        read = { response -> if (response.status.isSuccess()) read(response) else Result.Error(response.driveError()) },
    )

    /** Writes the body of [response] next to [destination] and moves it there when it is complete. */
    private suspend fun save(response: HttpResponse, destination: Path): EmptyResult<DriveError> =
        withContext(dispatchers.io) {
            val partial = "$destination.${Uuid.random()}.partial".toPath()
            try {
                val sink = local {
                    destination.parent?.let(fileSystem::createDirectories)
                    fileSystem.sink(partial).buffer()
                }
                sink.use { copyBody(response, it) }
                local { fileSystem.atomicMove(partial, destination) }
                Result.Success(Unit)
            } catch (exception: DeviceStorageException) {
                Result.Error(DriveError.DEVICE_STORAGE)
            } finally {
                deleteQuietly(partial)
            }
        }

    private suspend fun copyBody(response: HttpResponse, sink: BufferedSink) {
        val channel = response.bodyAsChannel()
        val bytes = ByteArray(BUFFER_SIZE)
        var total = 0L
        while (true) {
            val count = channel.readAvailable(bytes)
            if (count == -1) break
            local { sink.write(bytes, 0, count) }
            total += count
        }
        channel.closedCause?.let { throw IOException("The download was interrupted", it) }
        val expected = response.contentLength()
        if (expected != null && expected != total) throw IOException("The download is incomplete")
        local { sink.flush() }
    }

    private fun deleteQuietly(path: Path) {
        try {
            fileSystem.delete(path)
        } catch (exception: IOException) {
            return
        }
    }

    private inline fun <T> local(block: () -> T): T = try {
        block()
    } catch (exception: IOException) {
        throw DeviceStorageException(exception)
    }

    private fun HttpRequestBuilder.uploadParameters() {
        parameter("uploadType", "resumable")
        parameter("fields", FILE_FIELDS)
    }

    private fun HttpRequestBuilder.json(details: FileDetailsDto) {
        setBody(TextContent(DriveJson.encodeToString(FileDetailsDto.serializer(), details), ContentType.Application.Json))
    }

    /** Writing to this device failed. */
    private class DeviceStorageException(cause: IOException) : RuntimeException("The file cannot be written", cause)

    private companion object {
        const val API = "https://www.googleapis.com/drive/v3"
        const val UPLOAD_API = "https://www.googleapis.com/upload/drive/v3"

        /** Drive's name for the app's hidden folder. */
        const val FOLDER = "appDataFolder"

        /** The fields of [FileDto]. */
        const val FILE_FIELDS = "id,name,mimeType,md5Checksum,appProperties"

        const val BUFFER_SIZE = 64 * 1024
    }
}
