package com.thekalpeshpawar.documentscanner.core.drive

import com.thekalpeshpawar.documentscanner.core.model.id.DriveFileId
import com.thekalpeshpawar.documentscanner.core.model.id.DriveVersion
import com.thekalpeshpawar.documentscanner.core.model.sync.ConnectedAccount
import kotlin.random.Random
import kotlinx.serialization.Serializable

/** A file as Drive describes it. */
@Serializable
internal data class FileDto(
    val id: String,
    val name: String,
    val mimeType: String,
    val md5Checksum: String? = null,
    val appProperties: Map<String, String> = emptyMap(),
)

/** One part of the file list. */
@Serializable
internal data class FileListDto(
    val files: List<FileDto>,
    /** Token of the next part, or null in the last part. */
    val nextPageToken: String? = null,
)

/** Details sent when a file is created or updated; null values are left out. */
@Serializable
internal data class FileDetailsDto(
    val name: String,
    val appProperties: Map<String, String>,
    val id: String? = null,
    val parents: List<String>? = null,
    val mimeType: String? = null,
)

/** Newly reserved file ids. */
@Serializable
internal data class GeneratedIdsDto(val ids: List<String>)

/** Information about the connected account. */
@Serializable
internal data class AboutDto(val user: UserDto)

/** The user of the connected account. */
@Serializable
internal data class UserDto(val permissionId: String, val emailAddress: String? = null)

/** Body of a failed request. */
@Serializable
internal data class ErrorBodyDto(val error: ErrorDto)

/** Description of a failure. */
@Serializable
internal data class ErrorDto(val errors: List<ErrorReasonDto> = emptyList())

/** One cause of a failure, for example `"storageQuotaExceeded"`. */
@Serializable
internal data class ErrorReasonDto(val reason: String? = null)

/** Property with a random number that the app replaces on every change of a file. */
internal const val REVISION = "revision"

/** The properties to send with these details, with a new revision. */
internal fun DriveFileDetails.propertiesWithNewRevision(): Map<String, String> =
    properties + (REVISION to Random.nextLong(1, Long.MAX_VALUE).toString())

internal fun FileDto.toDriveFile(): DriveFile = DriveFile(
    id = DriveFileId(id),
    version = DriveVersion(appProperties[REVISION]?.toLongOrNull() ?: 0),
    details = DriveFileDetails(name, appProperties - REVISION),
    mimeType = mimeType,
    md5 = md5Checksum,
)

internal fun UserDto.toConnectedAccount(): ConnectedAccount = ConnectedAccount(permissionId, emailAddress.orEmpty())
