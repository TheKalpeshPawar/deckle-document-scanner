package com.thekalpeshpawar.documentscanner.core.drive

import com.thekalpeshpawar.documentscanner.core.common.EmptyResult
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.model.id.DriveFileId
import com.thekalpeshpawar.documentscanner.core.model.id.DriveVersion
import com.thekalpeshpawar.documentscanner.core.model.sync.ConnectedAccount
import okio.Path

/** The app's hidden folder on the Google Drive of the connected account. */
interface DriveDataSource {
    /** The account whose Drive is used. */
    suspend fun account(): Result<ConnectedAccount, DriveError>

    /** Every file in the folder; a list that cannot be read completely is an error. */
    suspend fun list(): Result<List<DriveFile>, DriveError>

    /** Reserves an id for a file that will be created. */
    suspend fun newFileId(): Result<DriveFileId, DriveError>

    /** Creates the file [id], or replaces it when an earlier attempt already created it. */
    suspend fun create(id: DriveFileId, details: DriveFileDetails, content: UploadContent): Result<DriveFile, DriveError>

    /** Replaces the details of the file [id], and its content unless [content] is null. */
    suspend fun update(id: DriveFileId, details: DriveFileDetails, content: UploadContent? = null): Result<DriveFile, DriveError>

    /** Saves the content of the file [id] at [destination], completely or not at all. */
    suspend fun download(id: DriveFileId, destination: Path): EmptyResult<DriveError>

    /** Reads the content of the small file [id] into memory. */
    suspend fun read(id: DriveFileId): Result<ByteArray, DriveError>

    /** Deletes the file [id] permanently; a file that is already gone is a success. */
    suspend fun delete(id: DriveFileId): EmptyResult<DriveError>
}

/** Name and properties the app gives a file on Drive. */
data class DriveFileDetails(
    /** File name, for example `"Invoice March"`. */
    val name: String,
    /** Values only this app can read, for example `"pageCount" to "3"`; the name `"revision"` is reserved. */
    val properties: Map<String, String> = emptyMap(),
)

/** A file in the app's hidden folder on Drive. */
data class DriveFile(
    val id: DriveFileId,
    /** Changes whenever the app changes the file, on any device. */
    val version: DriveVersion,
    val details: DriveFileDetails,
    /** Type of the content, for example `"application/pdf"`. */
    val mimeType: String,
    /** MD5 checksum of the content in hexadecimal digits, or null when Drive reports none. */
    val md5: String?,
)
