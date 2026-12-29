package com.thekalpeshpawar.documentscanner.core.ocr

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isLessThan
import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.EmptyResult
import com.thekalpeshpawar.documentscanner.core.common.Error
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.data.DocumentRepository
import com.thekalpeshpawar.documentscanner.core.data.OcrRepository
import com.thekalpeshpawar.documentscanner.core.image.storage.DecodedImage
import com.thekalpeshpawar.documentscanner.core.imaging.render.PageRenderer
import com.thekalpeshpawar.documentscanner.core.model.document.Document
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.geometry.PixelSize
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.ocr.OcrState
import com.thekalpeshpawar.documentscanner.core.model.settings.DocumentSortOrder
import com.thekalpeshpawar.documentscanner.core.model.sync.SyncState
import com.thekalpeshpawar.documentscanner.core.model.text.DocumentName
import com.thekalpeshpawar.documentscanner.core.model.transform.PageFilter
import com.thekalpeshpawar.documentscanner.core.processing.ImageLoad
import com.thekalpeshpawar.documentscanner.core.processing.PageScheduler
import com.thekalpeshpawar.documentscanner.core.processing.WorkKind
import kotlin.test.Test
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private val start = Instant.fromEpochSeconds(0)

private fun pageOf(name: String, state: OcrState = OcrState.Pending) =
    Page.captured(PageId(name), DocumentId("bill"), 0, ImageRef(name), CropQuad.FULL, start).copy(ocr = state)

/** Pages in memory. */
private class FakePages(vararg pages: Page) : OcrRepository, DocumentRepository {
    val pages = MutableStateFlow(pages.toList())

    fun state(name: String) = pages.value.first { it.id.value == name }.ocr

    override val waitingPages = this.pages.map { all -> all.filter { it.ocr == OcrState.Pending }.map { it.id } }
    override val unfinishedPageCount: Flow<Int> get() = error("not used")

    override suspend fun resetInterruptedPages() =
        pages.update { all -> all.map { if (it.ocr == OcrState.Running) it.copy(ocr = OcrState.Pending) else it } }

    override suspend fun page(id: PageId): Result<Page, DataError.Local> =
        pages.value.firstOrNull { it.id == id }?.let { Result.Success(it) } ?: Result.Error(DataError.Local.NOT_FOUND)

    override suspend fun updatePage(id: PageId, change: (Page) -> Page): EmptyResult<DataError.Local> {
        if (pages.value.none { it.id == id }) return Result.Error(DataError.Local.NOT_FOUND)
        pages.value = pages.value.map { if (it.id == id) change(it) else it }
        return Result.Success(Unit)
    }

    override fun observeDocuments(order: DocumentSortOrder) = error("not used")

    override fun observeDocument(id: DocumentId) = error("not used")

    override fun observePages(id: DocumentId) = error("not used")

    override suspend fun createDocument(document: Document, pages: List<Page>) = error("not used")

    override suspend fun appendPages(id: DocumentId, pages: List<Page>) = error("not used")

    override suspend fun rename(id: DocumentId, name: DocumentName) = error("not used")

    override suspend fun updatePages(id: DocumentId, change: (Page) -> Page) = error("not used")

    override suspend fun movePage(id: DocumentId, from: Int, to: Int) = error("not used")

    override suspend fun deletePage(id: PageId) = error("not used")

    override suspend fun deleteDocument(id: DocumentId) = error("not used")

    override suspend fun finishDraft(id: DocumentId) = error("not used")

    override suspend fun discardDraft(id: DocumentId) = error("not used")

    override suspend fun updateSync(id: DocumentId, change: (SyncState) -> SyncState) = error("not used")
}

/** Recognises nothing itself; it asks [answer] with the name of the page's image and remembers the names. */
private class FakeRecognition(private val answer: suspend (String) -> Result<String, OcrError>) : PageRenderer, PageScheduler {
    val recognized = mutableListOf<String>()
    var unreadable = emptySet<String>()

    override val isWaitingForMemory = MutableStateFlow(false)

    override suspend fun size(page: Page) = Result.Success(PixelSize(1, 1))

    override suspend fun load(page: Page, maxEdge: Int?): Result<ImageLoad, DataError.Local> =
        if (page.id.value in unreadable) Result.Error(DataError.Local.NOT_FOUND) else Result.Success(ImageLoad(1, 1))

    override suspend fun render(page: Page, maxEdge: Int?): Result<DecodedImage, DataError.Local> {
        current = page.id.value + page.transform.filter.name.takeIf { it != "ORIGINAL" }.orEmpty()
        return Result.Success(emptyImage())
    }

    override suspend fun <T, E : Error> run(kind: WorkKind, load: ImageLoad, work: suspend () -> Result<T, E>) = work()

    private var current = ""

    val engine = object : OcrEngine {
        override suspend fun recognize(image: DecodedImage): Result<String, OcrError> {
            val name = current
            recognized += name
            return answer(name)
        }
    }
}

/** An image with one pixel. */
expect fun emptyImage(): DecodedImage

@OptIn(ExperimentalCoroutinesApi::class)
class OcrQueueIntegrationTest {
    private val clock = object : Clock {
        override fun now() = start
    }

    private fun queue(pages: FakePages, recognition: FakeRecognition) =
        OcrQueue(pages, pages, recognition, recognition, recognition.engine, clock)

    @Test
    fun onlyWaitingAndInterruptedPagesAreRecognised() = runTest {
        val pages = FakePages(
            pageOf("new"), pageOf("cut", OcrState.Running), pageOf("old", OcrState.Done("kept")), pageOf("bad", OcrState.Failed),
        )
        val recognition = FakeRecognition { Result.Success("text of $it") }
        backgroundScope.launch { queue(pages, recognition).run() }
        runCurrent()
        assertThat(pages.pages.value.map { it.ocr })
            .containsExactly(OcrState.Done("text of new"), OcrState.Done("text of cut"), OcrState.Done("kept"), OcrState.Failed)
        assertThat(recognition.recognized).containsExactly("new", "cut")
    }

    @Test
    fun pagesAddedLaterAndPagesWithoutTextAreFinished() = runTest {
        val pages = FakePages()
        backgroundScope.launch { queue(pages, FakeRecognition { Result.Success("") }).run() }
        runCurrent()
        pages.pages.update { listOf(pageOf("a"), pageOf("b")) }
        runCurrent()
        assertThat(listOf("a", "b").map(pages::state)).containsExactly(OcrState.Done(""), OcrState.Done(""))
    }

    @Test
    fun pageEditedDuringRecognitionIsRecognisedAgain() = runTest {
        val pages = FakePages(pageOf("a"))
        val gate = CompletableDeferred<Unit>()
        val recognition = FakeRecognition {
            if (it == "a") gate.await()
            Result.Success("text of $it")
        }
        backgroundScope.launch { queue(pages, recognition).run() }
        runCurrent()
        assertThat(pages.state("a")).isEqualTo(OcrState.Running)
        pages.updatePage(PageId("a")) { it.withFilter(PageFilter.SHARPEN, start) }
        runCurrent()
        assertThat(pages.state("a")).isEqualTo(OcrState.Pending)
        gate.complete(Unit)
        runCurrent()
        assertThat(pages.state("a")).isEqualTo(OcrState.Done("text of aSHARPEN"))
        assertThat(recognition.recognized).containsExactly("a", "aSHARPEN")
    }

    @Test
    fun failedRecognitionIsTriedThreeTimes() = runTest {
        val pages = FakePages(pageOf("a"), pageOf("b"))
        var failures = 0
        val recognition = FakeRecognition {
            if (it == "b" && ++failures > 1) Result.Success("late") else Result.Error(OcrError.RECOGNITION_FAILED)
        }
        backgroundScope.launch { queue(pages, recognition).run() }
        runCurrent()
        assertThat(pages.state("a")).isEqualTo(OcrState.Pending)
        advanceTimeBy(60_000)
        assertThat(pages.state("a")).isEqualTo(OcrState.Failed)
        assertThat(pages.state("b")).isEqualTo(OcrState.Done("late"))
        assertThat(recognition.recognized.count { it == "a" }).isEqualTo(3)
        pages.updatePage(PageId("a")) { it.copy(ocr = OcrState.Pending) }
        runCurrent()
        assertThat(recognition.recognized.count { it == "a" }).isEqualTo(4)
    }

    @Test
    fun unreadablePageFailsAtOnceAndDoesNotStopOthers() = runTest {
        val pages = FakePages(pageOf("gone"), pageOf("a"))
        val recognition = FakeRecognition { Result.Success(it) }.apply { unreadable = setOf("gone") }
        backgroundScope.launch { queue(pages, recognition).run() }
        runCurrent()
        assertThat(listOf("gone", "a").map(pages::state)).containsExactly(OcrState.Failed, OcrState.Done("a"))
    }

    @Test
    fun deletedPageIsForgotten() = runTest {
        val pages = FakePages(pageOf("a"))
        val gate = CompletableDeferred<Unit>()
        backgroundScope.launch {
            queue(pages, FakeRecognition {
                gate.await()
                Result.Success("late")
            }).run()
        }
        runCurrent()
        pages.pages.update { emptyList() }
        gate.complete(Unit)
        runCurrent()
        assertThat(pages.pages.value).isEmpty()
    }

    @Test
    fun stoppedQueueLeavesPagesWaiting() = runTest {
        val pages = FakePages(pageOf("a"))
        val job = launch { queue(pages, FakeRecognition { CompletableDeferred<Nothing>().await() }).run() }
        runCurrent()
        assertThat(pages.state("a")).isEqualTo(OcrState.Running)
        job.cancelAndJoin()
        assertThat(pages.state("a")).isEqualTo(OcrState.Pending)
        assertThat(testScheduler.currentTime).isLessThan(1)
    }
}
