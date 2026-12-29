package com.thekalpeshpawar.documentscanner.feature.export

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.hasSize
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.settings.ExportFormat
import com.thekalpeshpawar.documentscanner.core.ui.UiText
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class ExportViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val exporter = FakeExporter()
    private val runner = ExportRunner(exporter, CoroutineScope(SupervisorJob() + dispatcher))
    private val documents = FakeDocuments("a", "b", "c")
    private val handle = SavedStateHandle(mapOf("documentId" to "bill"))
    private var preferred = ExportFormat.PDF

    @BeforeTest
    fun setMain() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    private fun viewModel() = ExportViewModel(handle, documents, FakeSettings(preferred), exporter, runner) { null }

    private fun ExportViewModel.act(vararg actions: ExportAction) = actions.forEach { onAction(it) }

    private fun select(vararg ids: String) =
        arrayOf<ExportAction>(ExportAction.OnPagesClick(isAllPages = false)) + ids.map { ExportAction.OnPageClick(PageId(it)) }

    private fun TestScope.eventsOf(viewModel: ExportViewModel): List<ExportEvent> {
        val events = mutableListOf<ExportEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.events.collect { events += it } }
        return events
    }

    @Test
    fun `starts with the preferred format and all pages`() {
        preferred = ExportFormat.IMAGES
        val state = viewModel().state.value
        assertThat(state.format).isEqualTo(ExportFormat.IMAGES)
        assertThat(state.title).isEqualTo("Bill")
        assertThat(state.saveRequest).isEqualTo(SaveRequest.Folder)
    }

    @Test
    fun `choices are restored and pages stay in document order`() {
        viewModel().act(ExportAction.OnFormatClick(ExportFormat.IMAGES), *select("c", "a", "b", "b"))
        val viewModel = viewModel()
        assertThat(viewModel.state.value.pages.map { it.isSelected }).containsExactly(true, false, true)
        viewModel.act(ExportAction.OnDestinationPicked(FakeDestination()))
        assertThat(exporter.exports).containsExactly(listOf("a", "c") to ExportFormat.IMAGES)
    }

    @Test
    fun `one image is saved as a file`() {
        val viewModel = viewModel()
        viewModel.act(ExportAction.OnFormatClick(ExportFormat.IMAGES), *select("b"))
        assertThat(viewModel.state.value.saveRequest).isEqualTo(SaveRequest.File("Bill 1.jpg", "image/jpeg"))
    }

    @Test
    fun `nothing is exported without a page and the chosen place is cleaned`() {
        val viewModel = viewModel()
        val destination = FakeDestination()
        viewModel.act(*select(), ExportAction.OnDestinationPicked(destination))
        assertThat(viewModel.state.value.saveRequest).isNull()
        assertThat(exporter.exports).isEmpty()
        assertThat(destination.isDiscarded).isTrue()
    }

    @Test
    fun `size follows every choice after a short wait`() = runTest(dispatcher) {
        val viewModel = viewModel()
        assertThat(viewModel.state.value.estimatedBytes).isNull()
        advanceTimeBy(300)
        assertThat(viewModel.state.value.estimatedBytes).isEqualTo(3_000_000)
        viewModel.act(*select("a"))
        assertThat(viewModel.state.value.estimatedBytes).isNull()
        advanceTimeBy(300)
        assertThat(viewModel.state.value.estimatedBytes).isEqualTo(1_000_000)
    }

    @Test
    fun `saved export is reported once and its temporary files are gone`() {
        val viewModel = viewModel()
        val destination = FakeDestination()
        viewModel.act(ExportAction.OnDestinationPicked(destination))
        assertThat(viewModel.state.value.message).isNotNull().isInstanceOf<ExportMessage.Saved>()
        assertThat(destination.saved).hasSize(1)
        assertThat(destination.isDiscarded).isFalse()
        assertThat(exporter.discarded).hasSize(1)
        viewModel.act(ExportAction.OnMessageGone)
        assertThat(viewModel.state.value.message).isNull()
    }

    @Test
    fun `failures leave nothing and keep the choices`() {
        val viewModel = viewModel()
        viewModel.act(*select("b"))
        val full = FakeDestination(DataError.Local.DISK_FULL)
        viewModel.act(ExportAction.OnDestinationPicked(full))
        assertThat(viewModel.state.value.message).isEqualTo(ExportMessage.Failed(DataError.Local.DISK_FULL))
        exporter.error = DataError.Local.NOT_FOUND
        val unused = FakeDestination()
        viewModel.act(ExportAction.OnDestinationPicked(unused))
        assertThat(viewModel.state.value.message).isEqualTo(ExportMessage.Failed(DataError.Local.NOT_FOUND))
        assertThat(listOf(full, unused).map { it.isDiscarded }).containsExactly(true, true)
        assertThat(viewModel.state.value.pages.map { it.isSelected }).containsExactly(false, true, false)
    }

    @Test
    fun `cancelling while pages are drawn or files are copied leaves nothing`() {
        val viewModel = viewModel()
        val copying = FakeDestination(gate = CompletableDeferred())
        viewModel.act(ExportAction.OnDestinationPicked(copying))
        assertThat(copying.saved).hasSize(1)
        viewModel.act(ExportAction.OnCancelClick)
        exporter.gate = CompletableDeferred()
        val drawing = FakeDestination()
        viewModel.act(ExportAction.OnDestinationPicked(drawing))
        assertThat(viewModel.state.value.running?.finished).isEqualTo(1)
        viewModel.act(ExportAction.OnCancelClick)
        exporter.gate.complete(Unit)
        assertThat(viewModel.state.value.running).isNull()
        assertThat(viewModel.state.value.message).isNull()
        assertThat(listOf(copying, drawing).map { it.isDiscarded }).containsExactly(true, true)
        assertThat(drawing.saved).isEmpty()
        assertThat(exporter.discarded).hasSize(1)
    }

    @Test
    fun `cancelling after the copy but before the result leaves nothing`() {
        exporter.discardGate = CompletableDeferred()
        val viewModel = viewModel()
        val first = FakeDestination()
        viewModel.act(ExportAction.OnDestinationPicked(first))
        assertThat(viewModel.state.value.running).isNotNull()
        viewModel.act(ExportAction.OnCancelClick)
        val second = FakeDestination()
        viewModel.act(ExportAction.OnDestinationPicked(second))
        exporter.discardGate.complete(Unit)
        assertThat(listOf(first, second).map { it.isDiscarded }).containsExactly(true, false)
        assertThat(viewModel.state.value.message).isNotNull().isInstanceOf<ExportMessage.Saved>()
    }

    @Test
    fun `choices are locked while an export runs and a second one is refused`() {
        exporter.gate = CompletableDeferred()
        val viewModel = viewModel()
        viewModel.act(ExportAction.OnShareClick, ExportAction.OnShareClick, ExportAction.OnFormatClick(ExportFormat.IMAGES))
        assertThat(exporter.exports).hasSize(1)
        assertThat(viewModel.state.value.format).isEqualTo(ExportFormat.PDF)
    }

    @Test
    fun `shared files are handed over once and kept`() = runTest {
        val viewModel = viewModel()
        val events = eventsOf(viewModel)
        viewModel.act(ExportAction.OnShareClick)
        assertThat(events).hasSize(1)
        assertThat(exporter.discarded).isEmpty()
        assertThat(eventsOf(viewModel())).isEmpty()
    }

    @Test
    fun `saving continues without its screen but sharing stops`() {
        listOf(true, false).forEach { isSharing ->
            exporter.gate = CompletableDeferred()
            val store = ViewModelStore()
            val viewModel = viewModel().also { store.put("export", it) }
            viewModel.act(if (isSharing) ExportAction.OnShareClick else ExportAction.OnDestinationPicked(FakeDestination()))
            store.clear()
            exporter.gate.complete(Unit)
            val message = viewModel().state.value.message
            if (isSharing) assertThat(message).isNull() else assertThat(message).isNotNull()
        }
    }

    @Test
    fun `export counts as long after five seconds`() = runTest(dispatcher) {
        exporter.gate = CompletableDeferred()
        val viewModel = viewModel()
        viewModel.act(ExportAction.OnDestinationPicked(FakeDestination()))
        advanceTimeBy(4_900)
        assertThat(viewModel.state.value.running?.isLong).isEqualTo(false)
        advanceTimeBy(200)
        assertThat(viewModel.state.value.running?.isLong).isEqualTo(true)
    }

    @Test
    fun `deleted document closes the screen`() = runTest {
        val viewModel = viewModel()
        val events = eventsOf(viewModel)
        documents.document.value = null
        assertThat(events).containsExactly(ExportEvent.Closed)
    }

    @Test
    fun `sizes are rounded for people`() {
        fun shown(bytes: Long) = (sizeText(bytes) as UiText.Resource).args.single()
        assertThat(listOf(0L, 999, 640_000, 949_999, 950_000, 2_449_000, 9_949_999, 9_960_000, 1_250_400_000).map(::shown))
            .containsExactly("1", "1", "640", "949", "1.0", "2.4", "9.9", "10", "1,250")
    }
}
