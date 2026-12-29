package com.thekalpeshpawar.documentscanner.core.sync

import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.drive.DriveFile
import com.thekalpeshpawar.documentscanner.core.drive.DriveFileDetails
import com.thekalpeshpawar.documentscanner.core.model.document.Document
import com.thekalpeshpawar.documentscanner.core.model.id.DriveFileId
import com.thekalpeshpawar.documentscanner.core.model.id.DriveVersion
import com.thekalpeshpawar.documentscanner.core.model.sync.CloudEntry
import com.thekalpeshpawar.documentscanner.core.model.text.DocumentName
import kotlin.time.Instant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val KIND = "kind"
private const val INFO = "info"
private const val PDF = "pdf"
private const val PAGES = "pages"
private const val WRITER = "by"
private const val BASE = "base"
private const val DAY = "day"
private const val MODIFIED = "modified"

/** Days after which a PDF without an info file is not an upload in progress any more. */
private const val LEFTOVER_DAYS = 7

/** Name of a document whose name on Drive cannot be used. */
private const val FALLBACK_NAME = "Document"

/** A document on Drive, as the file list describes it. */
internal class RemoteDocument(
    /** Id of the info file, which stands for the document. */
    val id: DriveFileId,
    val version: DriveVersion,
    val name: DocumentName,
    val pageCount: Int,
    val pdf: DriveFileId,
    /** Time of the last edit, or null when an earlier version of the app has uploaded it. */
    val modifiedAt: Instant?,
    /** Installation that wrote this version. */
    private val writer: String?,
    /** Version that the writer replaced. */
    private val base: String?,
) {
    fun toCloudEntry() = CloudEntry(id, version, name, pageCount)

    /** True when [installation] wrote this version over [synced], but was stopped before it could note that. */
    fun isUnnotedUploadOf(installation: String, synced: DriveVersion): Boolean = writer == installation && base == synced.value.toString()
}

/** The files of the app's Drive folder at one moment. */
internal class RemoteLibrary(files: List<DriveFile>, today: Long) {
    val documents: Map<DriveFileId, RemoteDocument> = files.mapNotNull(::documentOf).associateBy { it.id }

    /** PDFs that no document uses and that are too old to belong to an upload in progress. */
    val leftovers: List<DriveFileId>

    init {
        val used = documents.values.mapTo(mutableSetOf()) { it.pdf }
        leftovers = files.filter { file ->
            val day = file.details.properties[DAY]?.toLongOrNull() ?: today
            file.details.properties[KIND] == PDF && file.id !in used && today - day > LEFTOVER_DAYS
        }.map { it.id }
    }

    private fun documentOf(file: DriveFile): RemoteDocument? {
        val properties = file.details.properties
        val pdf = properties[PDF]
        if (properties[KIND] != INFO || pdf == null) return null
        return RemoteDocument(
            id = file.id,
            version = file.version,
            name = DocumentName.create(file.details.name).getOrNull() ?: checkNotNull(DocumentName.create(FALLBACK_NAME).getOrNull()),
            pageCount = properties[PAGES]?.toIntOrNull() ?: 1,
            pdf = DriveFileId(pdf),
            modifiedAt = properties[MODIFIED]?.toLongOrNull()?.let(Instant::fromEpochMilliseconds),
            writer = properties[WRITER],
            base = properties[BASE],
        )
    }

    companion object {
        /** Details of the info file of a document. */
        fun infoDetails(document: Document, pageCount: Int, pdf: DriveFileId, writer: String, base: DriveVersion?) = DriveFileDetails(
            document.name.value,
            mapOf(
                KIND to INFO,
                PAGES to "$pageCount",
                PDF to pdf.value,
                MODIFIED to "${document.updatedAt.toEpochMilliseconds()}",
                WRITER to writer,
                BASE to "${base?.value ?: ""}",
            ),
        )

        /** Details of a PDF that is uploaded on [today], in days since 1970. */
        fun pdfDetails(name: String, today: Long) = DriveFileDetails(name, mapOf(KIND to PDF, DAY to "$today"))
    }
}

/** Content of the info file of a document. */
@Serializable
internal data class InfoFile(
    @SerialName("formatVersion") val formatVersion: Int = 1,
    /** Milliseconds since the Unix epoch. */
    @SerialName("createdAt") val createdAt: Long,
    /** Milliseconds since the Unix epoch. */
    @SerialName("modifiedAt") val modifiedAt: Long,
    /** The pages in page order. */
    @SerialName("pages") val pages: List<InfoPage>,
) {
    fun toBytes(): ByteArray = json.encodeToString(this).encodeToByteArray()

    companion object {
        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        /** Reads an info file, or returns null when it is damaged. */
        fun of(bytes: ByteArray): InfoFile? = try {
            json.decodeFromString<InfoFile>(bytes.decodeToString())
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}

/** One page in an info file; [text] is its recognised text, or null while it is not recognised. */
@Serializable
internal data class InfoPage(@SerialName("text") val text: String? = null)
