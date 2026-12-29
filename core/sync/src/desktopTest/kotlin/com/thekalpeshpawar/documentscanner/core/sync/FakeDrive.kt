package com.thekalpeshpawar.documentscanner.core.sync

import com.thekalpeshpawar.documentscanner.core.common.EmptyResult
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.drive.DriveDataSource
import com.thekalpeshpawar.documentscanner.core.drive.DriveError
import com.thekalpeshpawar.documentscanner.core.drive.DriveFile
import com.thekalpeshpawar.documentscanner.core.drive.DriveFileDetails
import com.thekalpeshpawar.documentscanner.core.drive.UploadContent
import com.thekalpeshpawar.documentscanner.core.model.id.DriveFileId
import com.thekalpeshpawar.documentscanner.core.model.id.DriveVersion
import okio.FileSystem
import okio.Path

/** A Drive folder in memory that several devices use. */
class FakeDrive : DriveDataSource {
    /** Files in the order they were created. */
    val files = linkedMapOf<DriveFileId, DriveFile>()
    val contents = mutableMapOf<DriveFileId, ByteArray>()

    /** Every operation that changed or read content, for example "create application/pdf". */
    val operations = mutableListOf<String>()

    /** Called before each operation; it returns an error to let the operation fail. */
    var before: suspend (String) -> DriveError? = { null }

    /** Called after each successful operation, for example to stop the device at that moment. */
    var after: suspend (String) -> Unit = {}

    private var counter = 0L

    val infos get() = files.values.filter { it.mimeType == "application/json" }
    val pdfs get() = files.values.filter { it.mimeType == "application/pdf" }

    private suspend fun <T> run(operation: String, block: () -> Result<T, DriveError>): Result<T, DriveError> {
        before(operation)?.let { return Result.Error(it) }
        operations += operation
        return block().also { if (it is Result.Success) after(operation) }
    }

    override suspend fun account() = error("not used")

    override suspend fun list() = run("list") { Result.Success(files.values.toList()) }

    override suspend fun newFileId() = run("id") { Result.Success(DriveFileId("file-${++counter}")) }

    override suspend fun create(id: DriveFileId, details: DriveFileDetails, content: UploadContent) = run("create ${content.mimeType}") {
        put(id, details, content.mimeType, content.read(0, content.size().toInt()))
    }

    override suspend fun update(id: DriveFileId, details: DriveFileDetails, content: UploadContent?) = run("update") {
        val old = files[id]
        if (old == null) Result.Error(DriveError.NOT_FOUND)
        else put(id, details, old.mimeType, content?.let { it.read(0, it.size().toInt()) } ?: contents.getValue(id))
    }

    private fun put(id: DriveFileId, details: DriveFileDetails, mimeType: String, bytes: ByteArray): Result<DriveFile, DriveError> {
        val file = DriveFile(id, DriveVersion(1000 + ++counter), details, mimeType, md5 = null)
        files[id] = file
        contents[id] = bytes
        return Result.Success(file)
    }

    override suspend fun download(id: DriveFileId, destination: Path): EmptyResult<DriveError> = run("download") {
        contents[id]?.let { bytes ->
            FileSystem.SYSTEM.write(destination) { write(bytes) }
            Result.Success(Unit)
        } ?: Result.Error(DriveError.NOT_FOUND)
    }

    override suspend fun read(id: DriveFileId) = run("read") {
        contents[id]?.let { Result.Success(it) } ?: Result.Error(DriveError.NOT_FOUND)
    }

    override suspend fun delete(id: DriveFileId): EmptyResult<DriveError> = run("delete") {
        files -= id
        contents -= id
        Result.Success(Unit)
    }
}
