package com.thekalpeshpawar.documentscanner.feature.search

import androidx.lifecycle.SavedStateHandle
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.data.DocumentRepository
import com.thekalpeshpawar.documentscanner.core.data.OcrRepository
import com.thekalpeshpawar.documentscanner.core.data.SearchRepository
import com.thekalpeshpawar.documentscanner.core.model.document.Document
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.search.HighlightedText
import com.thekalpeshpawar.documentscanner.core.model.search.PageMatch
import com.thekalpeshpawar.documentscanner.core.model.search.SearchResult
import com.thekalpeshpawar.documentscanner.core.model.settings.DocumentSortOrder
import com.thekalpeshpawar.documentscanner.core.model.sync.SyncState
import com.thekalpeshpawar.documentscanner.core.model.text.DocumentName
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

private val time = Instant.fromEpochSeconds(0)

private fun resultOf(name: String, vararg pages: Int) = SearchResult(
    Document(DocumentId(name), DocumentName.create(name).getOrNull()!!, time, time, SyncState.LocalOnly),
    matchesName = pages.isEmpty(),
    pages = pages.map { PageMatch(PageId("$name-$it"), it, HighlightedText("", emptyList())) },
)

/** Finds every document whose name starts with the query. */
private class FakeSearch(vararg names: String) : SearchRepository {
    val names = MutableStateFlow(names.toList())
    val queries = mutableListOf<String>()
    override val unrecognisedPageCount = MutableStateFlow(0)

    override fun search(query: String): Flow<List<SearchResult>> {
        queries += query
        return names.map { all -> all.filter { it.startsWith(query) }.map { resultOf(it) } }
    }
}

private class FakeRecognition : OcrRepository {
    override val unfinishedPageCount = MutableStateFlow(0)
    override val waitingPages: Flow<List<PageId>> get() = error("not used")

    override suspend fun resetInterruptedPages() = error("not used")
}

/** Every document has the pages 0 to 2. */
private object ThreePages : DocumentRepository {
    private fun pageOf(id: PageId) = Page.captured(id, DocumentId("d"), 0, ImageRef(id.value), CropQuad.FULL, time)

    override suspend fun page(id: PageId): Result<Page, DataError.Local> = Result.Success(pageOf(id))

    override fun observePages(id: DocumentId) = flowOf(List(3) { pageOf(PageId("${id.value}-$it")) })

    override fun observeDocuments(order: DocumentSortOrder) = error("not used")

    override fun observeDocument(id: DocumentId) = error("not used")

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

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val search = FakeSearch("bill", "bike", "rent")
    private val recognition = FakeRecognition()
    private val handle = SavedStateHandle()

    @BeforeTest
    fun setMain() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    private fun viewModel() = SearchViewModel(handle, search, ThreePages, recognition) { null }

    private val SearchViewModel.names get() = state.value.results?.map { it.document.name.value }

    @Test
    fun `search waits for a pause and keeps the last results until then`() = runTest(dispatcher) {
        val viewModel = viewModel()
        listOf("b", "bi", " bi ").forEach(viewModel::onQueryChange)
        assertThat(viewModel.names).isNull()
        advanceTimeBy(300)
        assertThat(viewModel.names).isNotNull().containsExactly("bill", "bike")
        viewModel.onQueryChange("rent")
        assertThat(viewModel.state.value.searched).isEqualTo("bi")
        advanceTimeBy(300)
        assertThat(viewModel.names).isNotNull().containsExactly("rent")
        assertThat(search.queries).containsExactly("bi", "rent")
    }

    @Test
    fun `cleared text returns to the hint at once and nothing found is not the hint`() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.onQueryChange("x")
        advanceTimeBy(300)
        assertThat(viewModel.names).isNotNull().isEmpty()
        assertThat(viewModel.state.value.searched).isEqualTo("x")
        viewModel.onQueryChange("  ")
        assertThat(viewModel.names).isNull()
    }

    @Test
    fun `new matches appear while the screen is open`() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.onQueryChange("bi")
        advanceTimeBy(300)
        search.names.value += "bird"
        assertThat(viewModel.names).isNotNull().containsExactly("bill", "bike", "bird")
    }

    @Test
    fun `text is kept for the next start and long text is cut`() = runTest(dispatcher) {
        viewModel().onQueryChange("r".repeat(500))
        assertThat(viewModel().initialQuery.length).isEqualTo(200)
        viewModel().onQueryChange("rent")
        val restored = viewModel()
        advanceTimeBy(300)
        assertThat(restored.names).isNotNull().containsExactly("rent")
    }

    @Test
    fun `failed pages are told apart from waiting ones`() {
        val viewModel = viewModel()
        search.unrecognisedPageCount.value = 5
        recognition.unfinishedPageCount.value = 3
        assertThat(viewModel.state.value).isEqualTo(SearchState(unsearchablePages = 3, isRecognizing = true))
        recognition.unfinishedPageCount.value = 0
        assertThat(viewModel.state.value).isEqualTo(SearchState(unsearchablePages = 5, isRecognizing = false))
    }

    @Test
    fun `result is drawn with its first match or its first page`() = runTest(dispatcher) {
        val viewModel = viewModel()
        assertThat(viewModel.pageOf(resultOf("bill", 1, 2))?.id).isEqualTo(PageId("bill-1"))
        assertThat(viewModel.pageOf(resultOf("bill"))?.id).isEqualTo(PageId("bill-0"))
    }
}
