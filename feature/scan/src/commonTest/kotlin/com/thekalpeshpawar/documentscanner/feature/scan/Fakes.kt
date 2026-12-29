package com.thekalpeshpawar.documentscanner.feature.scan

import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.EmptyResult
import com.thekalpeshpawar.documentscanner.core.common.Error
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.data.DocumentRepository
import com.thekalpeshpawar.documentscanner.core.data.SettingsRepository
import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage
import com.thekalpeshpawar.documentscanner.core.image.storage.PageImageStore
import com.thekalpeshpawar.documentscanner.core.imaging.render.PageRenderer
import com.thekalpeshpawar.documentscanner.core.model.document.Document
import com.thekalpeshpawar.documentscanner.core.model.document.DocumentSummary
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.settings.AppPreferences
import com.thekalpeshpawar.documentscanner.core.model.settings.DocumentSortOrder
import com.thekalpeshpawar.documentscanner.core.model.settings.TelemetryConsent
import com.thekalpeshpawar.documentscanner.core.model.sync.SyncState
import com.thekalpeshpawar.documentscanner.core.model.text.DocumentName
import com.thekalpeshpawar.documentscanner.core.processing.ImageLoad
import com.thekalpeshpawar.documentscanner.core.processing.PageScheduler
import com.thekalpeshpawar.documentscanner.core.processing.SpeedStore
import com.thekalpeshpawar.documentscanner.core.processing.WorkKind
import kotlin.time.Duration
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import okio.Buffer
import okio.Source
import okio.buffer

/** Image store in memory; the content `"unsupported"` is refused. */
class FakeImageStore : PageImageStore {
    /** Content of every stored file. */
    val files = mutableMapOf<ImageRef, String>()

    /** Content whose saving fails with [saveError]. */
    var failingContent: String? = null
    var saveError = DataError.Local.DISK_FULL

    override suspend fun saveOriginal(page: PageId, content: Source): Result<ImageRef, DataError.Local> {
        val text = content.buffer().readUtf8()
        if (text == "unsupported") return Result.Error(DataError.Local.UNSUPPORTED_FORMAT)
        if (text == failingContent) return Result.Error(saveError)
        val image = ImageRef("pages/${page.value}/original.jpg")
        files[image] = text
        return Result.Success(image)
    }

    override suspend fun saveWarped(page: PageId, image: DecodedImage) = error("not used")

    override suspend fun size(image: ImageRef) = Result.Error(DataError.Local.NOT_FOUND)

    override suspend fun load(image: ImageRef, maxEdge: Int?) = Result.Error(DataError.Local.NOT_FOUND)

    override suspend fun plainJpeg(image: ImageRef) = error("not used")

    override suspend fun delete(images: List<ImageRef>): EmptyResult<DataError.Local> {
        images.forEach { files.remove(it) }
        return Result.Success(Unit)
    }
}

/** Documents in memory that delete the files of their pages from [images]. */
class FakeDocuments(private val images: FakeImageStore) : DocumentRepository {
    val documents = MutableStateFlow(emptyMap<DocumentId, Document>())
    val pages = MutableStateFlow(emptyList<Page>())

    /** Error of every following page that is added, or null. */
    var addError: DataError.Local? = null

    /** Error of every following deletion, or null. */
    var deleteError: DataError.Local? = null

    /** Deletions wait until this is completed. */
    var deleteGate = CompletableDeferred(Unit)

    /** Observers receive pages only after this is completed. */
    var observeGate = CompletableDeferred(Unit)

    /** The stored image contents of [id] in page order. */
    fun contents(id: DocumentId): List<String?> = pagesOf(id).map { images.files[it.original] }

    fun pagesOf(id: DocumentId): List<Page> = pages.value.filter { it.documentId == id }

    override fun observeDocuments(order: DocumentSortOrder): Flow<List<DocumentSummary>> = error("not used")

    override fun observeDocument(id: DocumentId): Flow<Document?> = documents.map { it[id] }

    override fun observePages(id: DocumentId): Flow<List<Page>> = pages.map { all ->
        observeGate.await()
        all.filter { it.documentId == id }
    }

    override suspend fun page(id: PageId) = error("not used")

    override suspend fun createDocument(document: Document, pages: List<Page>): EmptyResult<DataError.Local> {
        addError?.let { return Result.Error(it) }
        documents.update { it + (document.id to document) }
        this.pages.update { it + pages }
        return Result.Success(Unit)
    }

    override suspend fun appendPages(id: DocumentId, pages: List<Page>): EmptyResult<DataError.Local> {
        addError?.let { return Result.Error(it) }
        if (id !in documents.value) return Result.Error(DataError.Local.NOT_FOUND)
        this.pages.update { it + pages }
        return Result.Success(Unit)
    }

    override suspend fun deletePage(id: PageId): EmptyResult<DataError.Local> {
        deleteGate.await()
        deleteError?.let { return Result.Error(it) }
        val page = pages.value.firstOrNull { it.id == id } ?: return Result.Error(DataError.Local.NOT_FOUND)
        images.delete(listOf(page.original))
        pages.update { it - page }
        if (pagesOf(page.documentId).isEmpty()) documents.update { it - page.documentId }
        return Result.Success(Unit)
    }

    override suspend fun rename(id: DocumentId, name: DocumentName) = error("not used")

    override suspend fun updatePage(id: PageId, change: (Page) -> Page) = error("not used")

    override suspend fun updatePages(id: DocumentId, change: (Page) -> Page) = error("not used")

    override suspend fun movePage(id: DocumentId, from: Int, to: Int) = error("not used")

    override suspend fun deleteDocument(id: DocumentId) = error("not used")

    override suspend fun finishDraft(id: DocumentId) = error("not used")

    override suspend fun discardDraft(id: DocumentId) = error("not used")

    override suspend fun updateSync(id: DocumentId, change: (SyncState) -> SyncState) = error("not used")
}

/** Settings in memory. */
class FakeSettings(detectsEdges: Boolean = true) : SettingsRepository {
    override val appPreferences = MutableStateFlow(AppPreferences(detectsEdges = detectsEdges))
    override val telemetryConsent: Flow<TelemetryConsent> get() = error("not used")

    override suspend fun updateAppPreferences(change: (AppPreferences) -> AppPreferences) = appPreferences.update(change)

    override suspend fun setTelemetryConsent(consent: TelemetryConsent) = error("not used")
}

/** Fails to draw every page. */
object UnreadablePages : PageRenderer {
    override suspend fun size(page: Page) = Result.Error(DataError.Local.NOT_FOUND)

    override suspend fun load(page: Page, maxEdge: Int?) = Result.Error(DataError.Local.NOT_FOUND)

    override suspend fun render(page: Page, maxEdge: Int?) = Result.Error(DataError.Local.NOT_FOUND)
}

/** Runs everything at once. */
class FakeScheduler : PageScheduler {
    override val isWaitingForMemory = MutableStateFlow(false)

    override suspend fun <T, E : Error> run(kind: WorkKind, load: ImageLoad, work: suspend () -> Result<T, E>): Result<T, E> = work()
}

/** A device whose speed was never measured. */
class UnknownSpeed : SpeedStore {
    override val averages = MutableStateFlow(emptyMap<WorkKind, Duration>())

    override suspend fun add(kind: WorkKind, time: Duration) = Unit
}

/** An image with [content]; opening it waits until [gate] is completed. */
class FakeSource(private val content: String?, val gate: CompletableDeferred<Unit> = CompletableDeferred(Unit)) : ImageSource {
    override suspend fun open(): Source? {
        gate.await()
        return content?.let { Buffer().writeUtf8(it) }
    }
}

/** Images that are read at once. */
fun sources(vararg contents: String?): List<FakeSource> = contents.map { FakeSource(it) }

/** An image that is not read before its gate is completed. */
fun waitingSource(content: String): FakeSource = FakeSource(content, CompletableDeferred())
