package com.thekalpeshpawar.documentscanner.feature.crop

import androidx.lifecycle.SavedStateHandle
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.geometry.PixelSize
import com.thekalpeshpawar.documentscanner.core.model.transform.PageFilter
import com.thekalpeshpawar.documentscanner.core.model.transform.PageTransform
import com.thekalpeshpawar.documentscanner.core.ui.UiText
import com.thekalpeshpawar.documentscanner.core.ui.toUiText
import com.thekalpeshpawar.documentscanner.feature.crop.resources.Res
import com.thekalpeshpawar.documentscanner.feature.crop.resources.apply_failed
import com.thekalpeshpawar.documentscanner.feature.crop.resources.no_page_found
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

class CropViewModelTest {
    private val pages = FakeCropPages(croppedPage())
    private val handle = SavedStateHandle(mapOf("pageId" to "page", "pageNumber" to 2))
    private val found = quadOf(0.1f, 0.1f, 0.9f, 0.1f, 0.9f, 0.9f, 0.1f, 0.9f)

    @BeforeTest
    fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    private fun viewModel() = CropViewModel(handle, pages)

    private fun CropViewModel.act(vararg actions: CropAction) = actions.forEach { onAction(it) }

    private fun CropViewModel.drag(dx: Float, dy: Float) =
        act(CropAction.OnDragStart(CropHandleId.TOP_LEFT), CropAction.OnDrag(dx, dy), CropAction.OnDragEnd)

    private val CropViewModel.quad get() = state.value.edits.quad

    private fun TestScope.eventsOf(viewModel: CropViewModel): List<CropEvent> {
        val events = mutableListOf<CropEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.events.collect { events += it } }
        return events
    }

    @Test
    fun `opens at the stored corners and straightening`() {
        val straightening = Straightening(2f, 5, -6)
        pages.page = croppedPage(straightening.applyTo(PageTransform(flipHorizontal = true)))
        val state = viewModel().state.value
        assertThat(state.edits).isEqualTo(CropEdits(storedQuad, straightening))
        assertThat(state.pageNumber).isEqualTo(2)
        assertThat(state.photoSize).isEqualTo(pages.size)
    }

    @Test
    fun `missing page and unreadable photo show an error and can be left`() = runTest {
        pages.photoError = DataError.Local.UNSUPPORTED_FORMAT
        assertThat(viewModel().state.value.photoError).isEqualTo(DataError.Local.UNSUPPORTED_FORMAT.toUiText())
        pages.page = null
        val viewModel = viewModel()
        val events = eventsOf(viewModel)
        assertThat(viewModel.state.value.photoError).isEqualTo(DataError.Local.NOT_FOUND.toUiText())
        viewModel.act(CropAction.OnApplyClick, CropAction.OnCloseClick)
        assertThat(events).containsExactly(CropEvent.Closed)
        assertThat(pages.saved).isEmpty()
    }

    @Test
    fun `drag is measured from its start`() {
        val viewModel = viewModel()
        viewModel.act(CropAction.OnDragStart(CropHandleId.TOP_LEFT), CropAction.OnDrag(0.1f, 0f), CropAction.OnDrag(0.05f, 0.05f))
        assertThat(viewModel.quad).isEqualTo(storedQuad.moved(CropHandleId.TOP_LEFT, 0.05f, 0.05f))
        assertThat(viewModel.state.value.draggedHandle).isEqualTo(CropHandleId.TOP_LEFT)
        viewModel.act(CropAction.OnDragEnd, CropAction.OnDrag(0.1f, 0.1f))
        assertThat(viewModel.quad).isEqualTo(storedQuad.moved(CropHandleId.TOP_LEFT, 0.05f, 0.05f))
    }

    @Test
    fun `refused move keeps the last corners and the hint until a move works`() {
        val viewModel = viewModel()
        viewModel.act(CropAction.OnDragStart(CropHandleId.TOP_LEFT), CropAction.OnDrag(0.1f, 0.1f), CropAction.OnDrag(0.55f, 0.55f))
        assertThat(viewModel.quad).isEqualTo(storedQuad.moved(CropHandleId.TOP_LEFT, 0.1f, 0.1f))
        assertThat(viewModel.state.value.isMoveRefused).isTrue()
        viewModel.act(CropAction.OnDrag(0.2f, 0.1f))
        assertThat(viewModel.state.value.isMoveRefused).isFalse()
    }

    @Test
    fun `nudges add up`() {
        val viewModel = viewModel()
        repeat(2) { viewModel.act(CropAction.OnNudge(CropHandleId.TOP_LEFT, 0.01f, 0f)) }
        assertThat(viewModel.quad.topLeft.x).isEqualTo(0.2f + 0.01f + 0.01f)
    }

    @Test
    fun `detected corners replace the current ones and show the photo again`() {
        pages.detected = Result.Success(found)
        val viewModel = viewModel()
        viewModel.act(CropAction.OnStraighteningChange(Straightening(3f)), CropAction.OnAutoDetectClick)
        assertThat(viewModel.state.value.edits).isEqualTo(CropEdits(found, Straightening(3f)))
        assertThat(viewModel.state.value.isStraightening).isFalse()
    }

    @Test
    fun `detection without a page keeps the corners and says so`() {
        val viewModel = viewModel()
        listOf(Result.Success(CropQuad.FULL), Result.Error(DataError.Local.UNKNOWN)).forEach {
            pages.detected = it
            viewModel.act(CropAction.OnAutoDetectClick)
            assertThat(viewModel.quad).isEqualTo(storedQuad)
            assertThat(viewModel.state.value.message).isEqualTo(UiText.Resource(Res.string.no_page_found))
            viewModel.act(CropAction.OnMessageGone)
            assertThat(viewModel.state.value.message).isNull()
        }
    }

    @Test
    fun `late detection does not overwrite corners placed by hand`() {
        pages.detected = Result.Success(found)
        pages.detectGate = CompletableDeferred()
        val viewModel = viewModel()
        viewModel.act(CropAction.OnAutoDetectClick)
        assertThat(viewModel.state.value.isDetecting).isTrue()
        viewModel.drag(0.1f, 0.1f)
        pages.detectGate.complete(Unit)
        assertThat(viewModel.quad).isEqualTo(storedQuad.moved(CropHandleId.TOP_LEFT, 0.1f, 0.1f))
        assertThat(viewModel.state.value.isDetecting).isFalse()
    }

    @Test
    fun `apply saves once and closes`() = runTest {
        pages.page = croppedPage(PageTransform(filter = PageFilter.SHARPEN))
        pages.saveGate = CompletableDeferred()
        val viewModel = viewModel()
        val events = eventsOf(viewModel)
        viewModel.act(CropAction.OnWholeImageClick, CropAction.OnStraighteningChange(Straightening(4f)))
        viewModel.act(CropAction.OnApplyClick, CropAction.OnApplyClick, CropAction.OnCloseClick)
        viewModel.drag(0.1f, 0.1f)
        assertThat(events).isEmpty()
        pages.saveGate.complete(Unit)
        assertThat(events).containsExactly(CropEvent.Closed)
        assertThat(pages.saved)
            .containsExactly(CropQuad.FULL to Straightening(4f).applyTo(PageTransform(filter = PageFilter.SHARPEN)))
    }

    @Test
    fun `apply without changes saves only a page that was never confirmed`() = runTest {
        val unchanged = viewModel()
        val events = eventsOf(unchanged)
        unchanged.act(CropAction.OnApplyClick)
        assertThat(pages.saved).isEmpty()
        assertThat(events).containsExactly(CropEvent.Closed)
        pages.page = newPage()
        viewModel().act(CropAction.OnApplyClick)
        assertThat(pages.saved).containsExactly(storedQuad to PageTransform())
    }

    @Test
    fun `failed apply keeps the editor open with the changes`() = runTest {
        val viewModel = viewModel()
        val events = eventsOf(viewModel)
        viewModel.act(CropAction.OnWholeImageClick)
        listOf(
            DataError.Local.UNKNOWN to UiText.Resource(Res.string.apply_failed),
            DataError.Local.DISK_FULL to DataError.Local.DISK_FULL.toUiText(),
        ).forEach { (error, message) ->
            pages.saveError = error
            viewModel.act(CropAction.OnApplyClick)
            assertThat(viewModel.state.value.message).isEqualTo(message)
            assertThat(viewModel.state.value.isEditable).isTrue()
            assertThat(viewModel.quad).isEqualTo(CropQuad.FULL)
        }
        assertThat(events).isEmpty()
    }

    @Test
    fun `closing asks only when something changed`() = runTest {
        val viewModel = viewModel()
        val events = eventsOf(viewModel)
        viewModel.act(CropAction.OnStraighteningChange(Straightening(1f)), CropAction.OnCloseClick)
        assertThat(viewModel.state.value.isConfirmingDiscard).isTrue()
        viewModel.act(CropAction.OnKeepEditingClick, CropAction.OnResetStraighteningClick, CropAction.OnCloseClick)
        assertThat(viewModel.state.value.isConfirmingDiscard).isFalse()
        assertThat(events).containsExactly(CropEvent.Closed)
        assertThat(pages.saved).isEmpty()
    }

    @Test
    fun `changes survive the end of the process`() {
        viewModel().act(CropAction.OnWholeImageClick, CropAction.OnStraighteningChange(Straightening(-2.5f, 7, -8)))
        val restored = viewModel()
        assertThat(restored.state.value.edits).isEqualTo(CropEdits(CropQuad.FULL, Straightening(-2.5f, 7, -8)))
        restored.act(CropAction.OnCloseClick)
        assertThat(restored.state.value.isConfirmingDiscard).isTrue()
    }

    @Test
    fun `sharper photo is loaded once and only when there is one`() {
        val viewModel = viewModel()
        repeat(2) { viewModel.act(CropAction.OnPhotoEnlarged) }
        assertThat(pages.loadedEdges).containsExactly(PHOTO_EDGE, DETAIL_EDGE)
        pages.size = PixelSize(1200, PHOTO_EDGE)
        val small = viewModel()
        small.act(CropAction.OnPhotoEnlarged)
        assertThat(pages.loadedEdges).containsExactly(PHOTO_EDGE, DETAIL_EDGE, PHOTO_EDGE)
        assertThat(small.state.value.photo).isNotNull()
    }
}
