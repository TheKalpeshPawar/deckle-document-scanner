package com.thekalpeshpawar.documentscanner.core.export

import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.settings.ExportFormat
import com.thekalpeshpawar.documentscanner.core.model.text.DocumentName
import kotlinx.coroutines.flow.Flow
import okio.Path

/** Creates files that hold finished pages in full resolution. */
interface DocumentExporter {
    /**
     * Exports [pages] of the document [name] in list order, into temporary files. The flow ends with
     * [ExportProgress.Finished] or [ExportProgress.Failed]; cancelling it, and a failure, leave no file.
     */
    fun export(name: DocumentName, pages: List<Page>, format: ExportFormat): Flow<ExportProgress>

    /** Expected size in bytes of an export of [pages], found from a few small copies, or null when a page cannot be read. */
    suspend fun estimateBytes(pages: List<Page>): Long?

    /** Deletes the exported [files]. Files that are never discarded are deleted by a later export. */
    suspend fun discard(files: List<ExportedFile>)
}

/** State of a running export. */
sealed interface ExportProgress {
    /** [finished] of [total] pages are drawn. */
    data class Running(val finished: Int, val total: Int) : ExportProgress

    /** One PDF file, or one image for each page in page order. */
    data class Finished(val files: List<ExportedFile>) : ExportProgress

    data class Failed(val error: DataError.Local) : ExportProgress
}

/** A finished file. */
data class ExportedFile(
    val path: Path,
    val mimeType: String,
    /** Size in bytes. */
    val byteCount: Long,
) {
    /** Name to save the file with, for example "Bill.pdf". */
    val name: String get() = path.name
}
