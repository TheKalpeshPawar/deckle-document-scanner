package com.thekalpeshpawar.documentscanner.feature.library

import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.EmptyResult
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.data.DocumentRepository
import com.thekalpeshpawar.documentscanner.core.data.OcrRepository
import com.thekalpeshpawar.documentscanner.core.data.SettingsRepository
import com.thekalpeshpawar.documentscanner.core.model.document.Document
import com.thekalpeshpawar.documentscanner.core.model.document.DocumentSummary
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.settings.AppPreferences
import com.thekalpeshpawar.documentscanner.core.model.settings.DocumentSortOrder
import com.thekalpeshpawar.documentscanner.core.model.settings.TelemetryConsent
import com.thekalpeshpawar.documentscanner.core.model.sync.SyncState
import com.thekalpeshpawar.documentscanner.core.model.text.DocumentName
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Documents in memory, each named like its id; a later one in the list was changed later. */
class FakeDocuments(vararg names: String) : DocumentRepository {
    val summaries = MutableStateFlow(names.mapIndexed(::summaryOf))

    /** Error for the document with each of these ids. */
    val errors = mutableMapOf<String, DataError.Local>()

    private suspend fun edit(id: DocumentId, change: (List<DocumentSummary>) -> List<DocumentSummary>): EmptyResult<DataError.Local> {
        errors[id.value]?.let { return Result.Error(it) }
        summaries.update(change)
        return Result.Success(Unit)
    }

    override fun observeDocuments(order: DocumentSortOrder): Flow<List<DocumentSummary>> = summaries.map { all ->
        if (order == DocumentSortOrder.NAME_ASC) all.sortedBy { it.document.name.value } else all.sortedByDescending { it.document.updatedAt }
    }

    override suspend fun rename(id: DocumentId, name: DocumentName) = edit(id) { all ->
        all.map { if (it.document.id == id) it.copy(document = it.document.copy(name = name)) else it }
    }

    override suspend fun deleteDocument(id: DocumentId) = edit(id) { all -> all.filter { it.document.id != id } }

    override fun observeDocument(id: DocumentId) = error("not used")

    override fun observePages(id: DocumentId) = error("not used")

    override suspend fun page(id: PageId) = error("not used")

    override suspend fun createDocument(document: Document, pages: List<Page>) = error("not used")

    override suspend fun appendPages(id: DocumentId, pages: List<Page>) = error("not used")

    override suspend fun updatePage(id: PageId, change: (Page) -> Page) = error("not used")

    override suspend fun updatePages(id: DocumentId, change: (Page) -> Page) = error("not used")

    override suspend fun movePage(id: DocumentId, from: Int, to: Int) = error("not used")

    override suspend fun deletePage(id: PageId) = error("not used")

    override suspend fun finishDraft(id: DocumentId) = error("not used")

    override suspend fun discardDraft(id: DocumentId) = error("not used")

    override suspend fun updateSync(id: DocumentId, change: (SyncState) -> SyncState) = error("not used")
}

private fun summaryOf(index: Int, name: String): DocumentSummary {
    val id = DocumentId(name)
    val time = Instant.fromEpochSeconds(index * 60L)
    val page = Page.captured(PageId(name), id, 0, ImageRef("$name.jpg"), CropQuad.FULL, time)
    return DocumentSummary(Document(id, DocumentName.create(name).getOrNull()!!, time, time, SyncState.LocalOnly), pageCount = index + 1, page)
}

/** Settings in memory. */
class FakeSettings : SettingsRepository {
    override val appPreferences = MutableStateFlow(AppPreferences())
    override val telemetryConsent: Flow<TelemetryConsent> get() = error("not used")

    override suspend fun updateAppPreferences(change: (AppPreferences) -> AppPreferences) = appPreferences.update(change)

    override suspend fun setTelemetryConsent(consent: TelemetryConsent) = error("not used")
}

/** A number of pages that wait for their text. */
class FakeRecognition : OcrRepository {
    override val unfinishedPageCount = MutableStateFlow(0)
    override val waitingPages: Flow<List<PageId>> get() = error("not used")

    override suspend fun resetInterruptedPages() = error("not used")
}
