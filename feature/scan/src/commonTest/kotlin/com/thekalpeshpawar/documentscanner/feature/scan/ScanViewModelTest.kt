package com.thekalpeshpawar.documentscanner.feature.scan

import androidx.lifecycle.SavedStateHandle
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
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.imaging.QuadDetector
import com.thekalpeshpawar.documentscanner.core.imaging.render.PagePreviews
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.processing.LargeDocumentMonitor
import com.thekalpeshpawar.documentscanner.core.ui.UiText
import com.thekalpeshpawar.documentscanner.feature.scan.resources.Res
import com.thekalpeshpawar.documentscanner.feature.scan.resources.files_skipped
import com.thekalpeshpawar.documentscanner.feature.scan.resources.import_undone_disk_full
import com.thekalpeshpawar.documentscanner.feature.scan.resources.one_file_skipped
import com.thekalpeshpawar.documentscanner.feature.scan.resources.processing_takes_a_while
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.time.Clock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.TimeZone

class ScanViewModelTest {
    private val images = FakeImageStore()
    private val documents = FakeDocuments(images)
    private val settings = FakeSettings()
    private val scheduler = FakeScheduler()
    private val detector = object : QuadDetector {
        override suspend fun detect(image: ImageRef): Result<CropQuad, DataError.Local> = Result.Success(CropQuad.FULL)
    }
    private val importer = PageImporter(images, detector, scheduler, settings, documents, Clock.System) { TimeZone.UTC }

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(handle: SavedStateHandle = SavedStateHandle()) = ScanViewModel(
        handle,
        importer,
        documents,
        PageThumbnails(PagePreviews(UnreadablePages, { image, _ -> image }, scheduler, capacity = 0)),
        LargeDocumentMonitor(scheduler, UnknownSpeed(), settings.appPreferences),
    )

    private suspend fun existingDocument(vararg contents: String): DocumentId {
        importer.import(sources(*contents), null) {}
        return documents.documents.value.keys.single()
    }

    private fun ScanViewModel.pick(vararg contents: String?) = onAction(ScanAction.OnImagesPicked(sources(*contents)))

    private fun ScanViewModel.remove(index: Int) = onAction(ScanAction.OnRemovePageClick(state.value.pages[index]))

    private val ScanViewModel.numbers get() = state.value.pages.map { it.number }

    private val ScanViewModel.contents get() = state.value.pages.map { images.files[it.page.original] }

    private fun TestScope.eventsOf(viewModel: ScanViewModel): List<ScanEvent> =
        mutableListOf<ScanEvent>().also { events -> backgroundScope.launch(Dispatchers.Main) { viewModel.events.toList(events) } }

    @Test
    fun placeholdersTurnIntoPagesOneByOne() = runTest {
        val viewModel = viewModel()
        val second = waitingSource("b")
        viewModel.onAction(ScanAction.OnImagesPicked(sources("a") + second + sources("c")))
        assertThat(viewModel.numbers).containsExactly(1)
        assertThat(viewModel.state.value.pendingNumbers).containsExactly(2, 3)
        assertThat(viewModel.state.value.isImporting).isTrue()
        second.gate.complete(Unit)
        assertThat(viewModel.contents).containsExactly("a", "b", "c")
        assertThat(viewModel.state.value.pendingNumbers).isEmpty()
        assertThat(viewModel.state.value.isImporting).isFalse()
    }

    @Test
    fun placeholderStaysUntilTheSavedPageIsVisible() = runTest {
        val viewModel = viewModel()
        documents.observeGate = CompletableDeferred()
        viewModel.pick("a")
        assertThat(viewModel.state.value.pendingNumbers).containsExactly(1)
        assertThat(viewModel.state.value.isImporting).isTrue()
        documents.observeGate.complete(Unit)
        assertThat(viewModel.contents).containsExactly("a")
        assertThat(viewModel.state.value.isImporting).isFalse()
    }

    @Test
    fun existingDocumentShowsOnlyNewPagesWithTheirPosition() = runTest {
        val target = existingDocument("x", "y")
        val viewModel = viewModel(SavedStateHandle(mapOf("documentId" to target.value)))
        assertThat(viewModel.state.value.pages).isEmpty()
        assertThat(viewModel.state.value.documentName).isNotNull()
        viewModel.pick("a", "b")
        assertThat(viewModel.numbers).containsExactly(3, 4)
        assertThat(documents.contents(target)).containsExactly("x", "y", "a", "b")
    }

    @Test
    fun secondImportIsIgnoredWhileOneRuns() = runTest {
        val viewModel = viewModel()
        val slow = waitingSource("a")
        viewModel.onAction(ScanAction.OnImagesPicked(listOf(slow)))
        viewModel.pick("b")
        slow.gate.complete(Unit)
        assertThat(viewModel.contents).containsExactly("a")
    }

    @Test
    fun cancelledPickerChangesNothing() = runTest {
        val viewModel = viewModel()
        viewModel.onAction(ScanAction.OnImagesPicked(emptyList()))
        assertThat(viewModel.state.value).isEqualTo(ScanState())
    }

    @Test
    fun skippedFilesAreCountedInTheMessage() = runTest {
        val viewModel = viewModel()
        viewModel.pick("a", "unsupported")
        assertThat(viewModel.state.value.message).isEqualTo(ScanMessage.Info(UiText.Resource(Res.string.one_file_skipped)))
        viewModel.pick("unsupported", null)
        assertThat(viewModel.state.value.message).isEqualTo(ScanMessage.Info(UiText.Resource(Res.string.files_skipped, listOf(2))))
        assertThat(viewModel.numbers).containsExactly(1)
    }

    @Test
    fun undoneFirstImportLeavesAnEmptyScreenThatStillWorks() = runTest {
        val viewModel = viewModel()
        images.failingContent = "b"
        viewModel.pick("a", "b")
        assertThat(viewModel.state.value)
            .isEqualTo(ScanState(message = ScanMessage.Info(UiText.Resource(Res.string.import_undone_disk_full))))
        viewModel.pick("c")
        assertThat(viewModel.contents).containsExactly("c")
    }

    @Test
    fun removedPageComesBackWithUndo() = runTest {
        val viewModel = viewModel()
        viewModel.pick("a", "b", "c")
        viewModel.remove(1)
        assertThat(viewModel.contents).containsExactly("a", "c")
        assertThat(viewModel.numbers).containsExactly(1, 2)
        viewModel.onAction(ScanAction.OnUndoRemoveClick)
        assertThat(viewModel.contents).containsExactly("a", "b", "c")
        assertThat(viewModel.state.value.message).isNull()
    }

    @Test
    fun removedPageIsDeletedWhenTheMessageIsGone() = runTest {
        val viewModel = viewModel()
        viewModel.pick("a", "b")
        viewModel.remove(0)
        assertThat(images.files.size).isEqualTo(2)
        viewModel.onAction(ScanAction.OnMessageGone(viewModel.state.value.message!!))
        assertThat(images.files.values.toList()).containsExactly("b")
        assertThat(viewModel.contents).containsExactly("b")
    }

    @Test
    fun repeatedRemovalOfOnePageKeepsTheOthers() = runTest {
        val viewModel = viewModel()
        viewModel.pick("a", "b")
        val page = viewModel.state.value.pages[0]
        repeat(2) { viewModel.onAction(ScanAction.OnRemovePageClick(page)) }
        assertThat(viewModel.contents).containsExactly("b")
        assertThat(viewModel.state.value.message).isEqualTo(ScanMessage.PageRemoved(page.id, 1))
    }

    @Test
    fun secondRemovalSavesTheFirst() = runTest {
        val viewModel = viewModel()
        viewModel.pick("a", "b", "c")
        viewModel.remove(0)
        viewModel.remove(0)
        assertThat(images.files.values.toList()).containsExactly("b", "c")
        viewModel.onAction(ScanAction.OnUndoRemoveClick)
        assertThat(viewModel.contents).containsExactly("b", "c")
    }

    @Test
    fun onlyPageOfNewDocumentIsDiscardedAtOnce() = runTest {
        val viewModel = viewModel()
        viewModel.pick("a")
        viewModel.remove(0)
        assertThat(viewModel.state.value).isEqualTo(ScanState())
        assertThat(documents.documents.value.keys).isEmpty()
        viewModel.pick("b")
        assertThat(viewModel.contents).containsExactly("b")
    }

    @Test
    fun onlyNewPageOfExistingDocumentCanBeBroughtBack() = runTest {
        val target = existingDocument("x")
        val viewModel = viewModel(SavedStateHandle(mapOf("documentId" to target.value)))
        viewModel.pick("a")
        viewModel.remove(0)
        assertThat(viewModel.state.value.message).isNotNull().isInstanceOf(ScanMessage.PageRemoved::class)
        viewModel.onAction(ScanAction.OnUndoRemoveClick)
        assertThat(documents.contents(target)).containsExactly("x", "a")
    }

    @Test
    fun importWaitsForTheRemovalOfTheOnlyPage() = runTest {
        val viewModel = viewModel()
        viewModel.pick("a")
        documents.deleteGate = CompletableDeferred()
        viewModel.remove(0)
        viewModel.pick("b", "c")
        documents.deleteGate.complete(Unit)
        assertThat(viewModel.contents).containsExactly("b", "c")
        assertThat(viewModel.state.value.pendingNumbers).isEmpty()
    }

    @Test
    fun undoComesTooLateOnceThePageIsBeingDeleted() = runTest {
        val viewModel = viewModel()
        viewModel.pick("a", "b")
        viewModel.remove(0)
        documents.deleteGate = CompletableDeferred()
        viewModel.onAction(ScanAction.OnMessageGone(viewModel.state.value.message!!))
        viewModel.onAction(ScanAction.OnUndoRemoveClick)
        assertThat(viewModel.contents).containsExactly("b")
        documents.deleteGate.complete(Unit)
        assertThat(viewModel.contents).containsExactly("b")
    }

    @Test
    fun pageStaysWhenItsDeletionFails() = runTest {
        val viewModel = viewModel()
        viewModel.pick("a", "b")
        documents.deleteError = DataError.Local.UNKNOWN
        viewModel.remove(0)
        viewModel.onAction(ScanAction.OnMessageGone(viewModel.state.value.message!!))
        assertThat(viewModel.contents).containsExactly("a", "b")
        assertThat(viewModel.state.value.message).isNotNull().isInstanceOf(ScanMessage.Info::class)
    }

    @Test
    fun closingDuringAnImportAsksAndCanContinue() = runTest {
        val viewModel = viewModel()
        val events = eventsOf(viewModel)
        val slow = waitingSource("a")
        viewModel.onAction(ScanAction.OnImagesPicked(listOf(slow)))
        viewModel.onAction(ScanAction.OnCloseClick)
        assertThat(viewModel.state.value.isConfirmingClose).isTrue()
        viewModel.onAction(ScanAction.OnKeepImportingClick)
        slow.gate.complete(Unit)
        assertThat(viewModel.contents).containsExactly("a")
        assertThat(events).isEmpty()
    }

    @Test
    fun questionDisappearsWhenTheImportFinishes() = runTest {
        val viewModel = viewModel()
        val slow = waitingSource("a")
        viewModel.onAction(ScanAction.OnImagesPicked(listOf(slow)))
        viewModel.onAction(ScanAction.OnCloseClick)
        slow.gate.complete(Unit)
        assertThat(viewModel.state.value.isConfirmingClose).isFalse()
    }

    @Test
    fun stoppingAnImportKeepsEarlierPagesAndCloses() = runTest {
        val viewModel = viewModel()
        val events = eventsOf(viewModel)
        viewModel.pick("a")
        viewModel.onAction(ScanAction.OnImagesPicked(sources("b") + waitingSource("c")))
        viewModel.onAction(ScanAction.OnCloseClick)
        viewModel.onAction(ScanAction.OnStopImportClick)
        assertThat(images.files.values.toList()).containsExactly("a")
        assertThat(viewModel.contents).containsExactly("a")
        assertThat(events).containsExactly(ScanEvent.Closed)
    }

    private fun ScanViewModel.photograph(photo: ImageSource) = onAction(ScanAction.OnPhotoTaken(photo))

    @Test
    fun photosTakenQuicklyAreAddedInOrder() = runTest {
        val viewModel = viewModel()
        val (first, second) = listOf("1", "2").map(::waitingSource)
        listOf(first, second, sources("3").single()).forEach { viewModel.photograph(it) }
        assertThat(viewModel.state.value.pendingNumbers).containsExactly(1, 2, 3)
        assertThat(viewModel.state.value.canFinish).isTrue()
        second.gate.complete(Unit)
        assertThat(viewModel.numbers).isEmpty()
        first.gate.complete(Unit)
        assertThat(viewModel.contents).containsExactly("1", "2", "3")
        assertThat(viewModel.state.value.pendingNumbers).isEmpty()
        assertThat(documents.documents.value.keys).hasSize(1)
    }

    @Test
    fun doneAndCloseWaitForPhotos() = runTest {
        listOf(ScanAction.OnDoneClick, ScanAction.OnCloseClick).forEach { action ->
            val viewModel = viewModel()
            val events = eventsOf(viewModel)
            val photo = waitingSource("photo $action")
            viewModel.photograph(photo)
            viewModel.photograph(sources("next $action").single())
            viewModel.onAction(action)
            assertThat(viewModel.state.value.isConfirmingClose).isFalse()
            assertThat(events).isEmpty()
            photo.gate.complete(Unit)
            assertThat(events).hasSize(1)
            assertThat(viewModel.contents).containsExactly("photo $action", "next $action")
        }
    }

    @Test
    fun photoDuringAnImportFollowsItAndSurvivesStoppingIt() = runTest {
        val viewModel = viewModel()
        val events = eventsOf(viewModel)
        val slow = waitingSource("a")
        viewModel.onAction(ScanAction.OnImagesPicked(listOf(slow)))
        viewModel.photograph(sources("photo").single())
        assertThat(viewModel.state.value.pendingNumbers).containsExactly(1, 2)
        viewModel.onAction(ScanAction.OnCloseClick)
        assertThat(viewModel.state.value.isConfirmingClose).isTrue()
        viewModel.onAction(ScanAction.OnStopImportClick)
        assertThat(viewModel.contents).containsExactly("photo")
        assertThat(events).containsExactly(ScanEvent.Closed)
    }

    @Test
    fun failedPhotoKeepsTheOthersAndTheScreenOpen() = runTest {
        val viewModel = viewModel()
        val events = eventsOf(viewModel)
        val damaged = waitingSource("unsupported")
        viewModel.photograph(damaged)
        viewModel.onAction(ScanAction.OnDoneClick)
        damaged.gate.complete(Unit)
        assertThat(events).isEmpty()
        assertThat(viewModel.state.value.message).isNotNull()
        images.failingContent = "full"
        viewModel.photograph(sources("a").single())
        viewModel.photograph(sources("full").single())
        assertThat(viewModel.contents).containsExactly("a")
        viewModel.onAction(ScanAction.OnDoneClick)
        assertThat(events).hasSize(1)
    }

    @Test
    fun doneSavesTheRemovalAndIsSentOnce() = runTest {
        val viewModel = viewModel()
        val events = eventsOf(viewModel)
        viewModel.pick("a", "b")
        viewModel.remove(0)
        repeat(2) { viewModel.onAction(ScanAction.OnDoneClick) }
        assertThat(images.files.values.toList()).containsExactly("b")
        assertThat(events).containsExactly(ScanEvent.Done(documents.documents.value.keys.single()))
    }

    @Test
    fun doneDoesNothingWithoutPagesOrDuringAnImport() = runTest {
        val viewModel = viewModel()
        val events = eventsOf(viewModel)
        viewModel.onAction(ScanAction.OnDoneClick)
        viewModel.onAction(ScanAction.OnImagesPicked(sources("a") + waitingSource("b")))
        viewModel.onAction(ScanAction.OnDoneClick)
        assertThat(events).isEmpty()
        assertThat(viewModel.state.value.isImporting).isTrue()
    }

    @Test
    fun sessionContinuesAfterTheProcessWasStopped() = runTest {
        val handle = SavedStateHandle()
        viewModel(handle).pick("a", "b")
        val restored = viewModel(SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) }))
        assertThat(restored.contents).containsExactly("a", "b")
        assertThat(restored.state.value.documentName).isNull()
        restored.pick("c")
        assertThat(restored.numbers).containsExactly(1, 2, 3)
        repeat(3) { restored.remove(0) }
        assertThat(documents.documents.value.keys).isEmpty()
    }

    @Test
    fun warningAppearsFromTwentyPagesOnUnmeasuredDevices() = runTest {
        val viewModel = viewModel()
        viewModel.pick(*Array(19) { "a" })
        assertThat(viewModel.state.value.largeDocumentWarning).isNull()
        viewModel.pick("b")
        assertThat(viewModel.state.value.largeDocumentWarning).isEqualTo(UiText.Resource(Res.string.processing_takes_a_while))
    }
}
