package com.thekalpeshpawar.documentscanner.feature.export

import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.data.DocumentRepository
import com.thekalpeshpawar.documentscanner.core.data.SettingsRepository
import com.thekalpeshpawar.documentscanner.core.export.DocumentExporter
import com.thekalpeshpawar.documentscanner.core.export.ExportProgress
import com.thekalpeshpawar.documentscanner.core.export.ExportedFile
import com.thekalpeshpawar.documentscanner.core.model.document.Document
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.settings.AppPreferences
import com.thekalpeshpawar.documentscanner.core.model.settings.DocumentSortOrder
import com.thekalpeshpawar.documentscanner.core.model.settings.ExportFormat
import com.thekalpeshpawar.documentscanner.core.model.settings.TelemetryConsent
import com.thekalpeshpawar.documentscanner.core.model.sync.SyncState
import com.thekalpeshpawar.documentscanner.core.model.text.DocumentName
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import okio.Path.Companion.toPath

private val start = Instant.fromEpochSeconds(0)

val bill = Document(DocumentId("bill"), DocumentName.create("Bill").getOrNull()!!, start, start, SyncState.LocalOnly)

fun pagesOf(vararg names: String): List<Page> = names.mapIndexed { index, name ->
    Page.captured(PageId(name), bill.id, index, ImageRef("$name.jpg"), CropQuad.FULL, start)
}

/** Exports without files; every export waits for [gate] after its first page. */
class FakeExporter : DocumentExporter {
    var gate = CompletableDeferred(Unit)
    var error: DataError.Local? = null

    /** Discarding waits until this is completed. */
    var discardGate = CompletableDeferred(Unit)

    /** Page ids and format of each export. */
    val exports = mutableListOf<Pair<List<String>, ExportFormat>>()
    val discarded = mutableListOf<ExportedFile>()

    override fun export(name: DocumentName, pages: List<Page>, format: ExportFormat): Flow<ExportProgress> = flow {
        exports += pages.map { it.id.value } to format
        emit(ExportProgress.Running(1, pages.size))
        gate.await()
        val files = List(if (format == ExportFormat.PDF) 1 else pages.size) { ExportedFile("${name.value} $it".toPath(), "type", 10) }
        emit(error?.let { ExportProgress.Failed(it) } ?: ExportProgress.Finished(files))
    }

    override suspend fun estimateBytes(pages: List<Page>): Long = pages.size * 1_000_000L

    override suspend fun discard(files: List<ExportedFile>) {
        discardGate.await()
        discarded += files
    }
}

/** A place in memory. */
class FakeDestination(private val error: DataError.Local? = null, val gate: CompletableDeferred<Unit> = CompletableDeferred(Unit)) : ExportDestination {
    val saved = mutableListOf<String>()
    var isDiscarded = false

    override suspend fun save(files: List<ExportedFile>): Result<SavedExport, DataError.Local> {
        saved += files.map { it.name }
        gate.await()
        return error?.let { Result.Error(it) } ?: Result.Success(SavedExport("Bill.pdf", files.size, open = null))
    }

    override suspend fun discard() {
        isDiscarded = true
    }
}

class FakeDocuments(vararg names: String) : DocumentRepository {
    val document = MutableStateFlow<Document?>(bill)
    val pages = MutableStateFlow(pagesOf(*names))

    override fun observeDocument(id: DocumentId): Flow<Document?> = document

    override fun observePages(id: DocumentId): Flow<List<Page>> = pages

    override fun observeDocuments(order: DocumentSortOrder) = error("not used")

    override suspend fun page(id: PageId) = error("not used")

    override suspend fun createDocument(document: Document, pages: List<Page>) = error("not used")

    override suspend fun appendPages(id: DocumentId, pages: List<Page>) = error("not used")

    override suspend fun rename(id: DocumentId, name: DocumentName) = error("not used")

    override suspend fun updatePage(id: PageId, change: (Page) -> Page) = error("not used")

    override suspend fun updatePages(id: DocumentId, change: (Page) -> Page) = error("not used")

    override suspend fun movePage(id: DocumentId, from: Int, to: Int) = error("not used")

    override suspend fun deletePage(id: PageId) = error("not used")

    override suspend fun deleteDocument(id: DocumentId) = error("not used")

    override suspend fun finishDraft(id: DocumentId) = error("not used")

    override suspend fun discardDraft(id: DocumentId) = error("not used")

    override suspend fun updateSync(id: DocumentId, change: (SyncState) -> SyncState) = error("not used")
}

class FakeSettings(format: ExportFormat) : SettingsRepository {
    override val appPreferences = MutableStateFlow(AppPreferences(defaultExportFormat = format))
    override val telemetryConsent: Flow<TelemetryConsent> get() = error("not used")

    override suspend fun updateAppPreferences(change: (AppPreferences) -> AppPreferences) = error("not used")

    override suspend fun setTelemetryConsent(consent: TelemetryConsent) = error("not used")
}
