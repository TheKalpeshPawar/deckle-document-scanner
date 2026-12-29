package com.thekalpeshpawar.documentscanner.core.drive

import com.thekalpeshpawar.documentscanner.core.common.Result
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.content.ByteArrayContent
import io.ktor.http.isSuccess
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okio.IOException

/** Sends content to Drive in chunks, and continues after the last received byte when a chunk fails. */
internal class ResumableUpload(
    private val http: DriveHttp,
    private val io: CoroutineDispatcher,
    private val chunkSize: Int = CHUNK_SIZE,
) {
    /** Uploads [content] to the file described by the request [start]; an expired upload starts again once. */
    suspend fun run(content: UploadContent, start: HttpRequestBuilder.() -> Unit): Result<UploadOutcome, DriveError> {
        val size = when (val size = readLocal { content.size() }) {
            is Result.Error -> return size
            is Result.Success -> size.data
        }
        if (size <= 0) return Result.Error(DriveError.DEVICE_STORAGE)

        repeat(MAX_SESSIONS) {
            val session = when (val opened = open(content, size, start)) {
                is Result.Error -> return opened
                is Result.Success -> opened.data ?: return Result.Success(UploadOutcome.AlreadyExists)
            }
            when (val step = sendAll(session, content, size)) {
                is Result.Error -> return step
                is Result.Success -> when (val end = step.data) {
                    is Step.Complete -> return Result.Success(UploadOutcome.Uploaded(end.file))
                    Step.AlreadyExists -> return Result.Success(UploadOutcome.AlreadyExists)
                    else -> Unit
                }
            }
        }
        return Result.Error(DriveError.REFUSED)
    }

    /** The address for the chunks, or null when the file to create already exists. */
    private suspend fun open(
        content: UploadContent,
        size: Long,
        start: HttpRequestBuilder.() -> Unit,
    ): Result<String?, DriveError> = http.sendRetrying(
        request = {
            start()
            header("X-Upload-Content-Type", content.mimeType)
            header("X-Upload-Content-Length", size)
        },
        read = { response ->
            val location = response.headers[HttpHeaders.Location]
            when {
                response.status.value == 409 -> Result.Success(null)
                !response.status.isSuccess() -> Result.Error(response.driveError())
                location == null -> Result.Error(DriveError.INVALID_RESPONSE)
                else -> Result.Success(location)
            }
        },
    )

    /** Sends the chunks until the upload is complete or [session] has expired. */
    private suspend fun sendAll(session: String, content: UploadContent, size: Long): Result<Step, DriveError> {
        var offset = 0L
        var failures = 0
        var isOffsetKnown = true
        while (true) {
            val chunk = if (isOffsetKnown && offset < size) {
                val count = minOf(chunkSize.toLong(), size - offset).toInt()
                when (val bytes = readLocal { content.read(offset, count) }) {
                    is Result.Error -> return bytes
                    is Result.Success -> bytes.data
                }
            } else {
                null
            }
            val error = when (val result = put(session, content.mimeType, chunk, offset, size)) {
                is Result.Error -> result.error
                is Result.Success -> when (val step = result.data) {
                    is Step.Complete, Step.AlreadyExists, Step.Expired -> return result
                    is Step.Received -> {
                        val hasProgress = step.nextOffset > offset
                        val wasQuestion = chunk == null
                        offset = step.nextOffset
                        isOffsetKnown = true
                        if (hasProgress) failures = 0
                        if (hasProgress || wasQuestion && offset < size) continue
                        DriveError.SERVER
                    }
                }
            }
            if (!error.isTemporary && error != DriveError.NO_CONNECTION) return Result.Error(error)
            if (failures == Backoff.MAX_RETRIES) return Result.Error(error)
            delay(Backoff.wait(failures))
            failures++
            isOffsetKnown = false
        }
    }

    /** Sends [chunk] for position [offset], or asks for the received bytes when it is null. */
    private suspend fun put(
        session: String,
        mimeType: String,
        chunk: ByteArray?,
        offset: Long,
        size: Long,
    ): Result<Step, DriveError> = http.send(
        request = {
            method = HttpMethod.Put
            url(session)
            val range = if (chunk == null) "*" else "$offset-${offset + chunk.size - 1}"
            header(HttpHeaders.ContentRange, "bytes $range/$size")
            setBody(ByteArrayContent(chunk ?: ByteArray(0), ContentType.parse(mimeType)))
        },
        read = { response -> response.toStep() },
    )

    private suspend fun HttpResponse.toStep(): Result<Step, DriveError> = when {
        status.value == 308 -> Result.Success(Step.Received(nextOffset()))
        status.isSuccess() -> when (val file = json<FileDto>()) {
            is Result.Error -> file
            is Result.Success -> Result.Success(Step.Complete(file.data))
        }
        status.value == 409 -> Result.Success(Step.AlreadyExists)
        else -> when (val error = driveError()) {
            DriveError.NOT_FOUND, DriveError.REFUSED -> Result.Success(Step.Expired)
            else -> Result.Error(error)
        }
    }

    /** Position after the last received byte, for example 43 for the header `bytes=0-42`. */
    private fun HttpResponse.nextOffset(): Long =
        headers[HttpHeaders.Range]?.substringAfterLast('-')?.toLongOrNull()?.plus(1) ?: 0

    private suspend fun <T> readLocal(block: () -> T): Result<T, DriveError> = withContext(io) {
        try {
            Result.Success(block())
        } catch (exception: IOException) {
            Result.Error(DriveError.DEVICE_STORAGE)
        }
    }

    /** State of an upload after one request. */
    private sealed interface Step {
        /** Drive has every byte before [nextOffset]. */
        data class Received(val nextOffset: Long) : Step

        /** The upload is finished and created or changed [file]. */
        data class Complete(val file: FileDto) : Step

        /** The file to create exists already. */
        data object AlreadyExists : Step

        /** Drive no longer accepts bytes for this upload. */
        data object Expired : Step
    }

    private companion object {
        /** Bytes per request, a multiple of 256 KiB. */
        const val CHUNK_SIZE = 4 * 1024 * 1024

        /** How often an upload is started, the first time included. */
        const val MAX_SESSIONS = 2
    }
}

/** End of an upload that did not fail. */
internal sealed interface UploadOutcome {
    /** The content is on Drive as [file]. */
    data class Uploaded(val file: FileDto) : UploadOutcome

    /** A file with the requested id exists already and was not changed. */
    data object AlreadyExists : UploadOutcome
}
