package com.thekalpeshpawar.documentscanner.feature.editor

import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.SavedStateHandle
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.DocumentScannerTheme
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

private const val FRAME = 16L

/** Draws every page in its own colour. */
private object ColouredPreviews : EditorPreviews {
    override suspend fun load(page: Page, maxEdge: Int): ImageBitmap {
        val size = Size(maxEdge * 0.7f, maxEdge.toFloat())
        return ImageBitmap(size.width.toInt(), size.height.toInt()).also { image ->
            val color = Color.hsv((page.id.value.hashCode() * 67 % 360).toFloat(), 0.5f, 0.9f)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), size) {
                drawRect(color)
                repeat(10) { drawLine(Color.Black, Offset(size.width * 0.1f, size.height * (it + 1) / 11), Offset(size.width * 0.8f, size.height * (it + 1) / 11), maxEdge / 200f) }
            }
        }
    }

    override suspend fun isAnyReadable(pages: List<Page>) = true
}

/** The rendered editor with a clock that is moved by hand. */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class, ExperimentalCoroutinesApi::class)
private class RenderedEditor(documents: FakeDocuments, width: Int, height: Int, private val clock: TestCoroutineScheduler) {
    val viewModel = EditorViewModel(SavedStateHandle(mapOf("documentId" to "bill")), documents, ColouredPreviews, Clock.System, FakeDriveSync())
    private var time = 0L
    private val scene = ImageComposeScene(width, height, Density(1f), coroutineContext = Dispatchers.Main) {
        val state by viewModel.state.collectAsState()
        DocumentScannerTheme(darkTheme = false) {
            Surface(color = AppTheme.colors.background) { EditorScreen(state, viewModel::onAction, viewModel::preview) }
        }
    }

    init {
        run(1000)
    }

    fun run(millis: Long) = repeat((millis / FRAME).toInt()) {
        time += FRAME
        clock.advanceTimeBy(FRAME)
        scene.render(time * 1_000_000)
        Thread.sleep(1)
    }

    fun picture(name: String) {
        val folder = System.getenv("EDITOR_PICTURES") ?: return
        File(folder, "$name.png").writeBytes(scene.render(time * 1_000_000).encodeToData()!!.bytes)
    }

    private fun send(type: PointerEventType, at: Offset, kind: PointerType, button: PointerButton? = null) {
        scene.sendPointerEvent(type, at, timeMillis = time, type = kind, button = button)
        run(FRAME)
    }

    fun doubleTap(at: Offset) {
        repeat(2) {
            send(PointerEventType.Press, at, PointerType.Touch)
            send(PointerEventType.Release, at, PointerType.Touch)
            run(80)
        }
        run(400)
    }

    fun click(at: Offset) {
        send(PointerEventType.Press, at, PointerType.Mouse, PointerButton.Primary)
        send(PointerEventType.Release, at, PointerType.Mouse, PointerButton.Primary)
        run(400)
    }

    fun drag(from: Offset, to: Offset, kind: PointerType = PointerType.Mouse, holdMillis: Long = 0, inTheMiddle: () -> Unit = {}) {
        val button = PointerButton.Primary.takeIf { kind == PointerType.Mouse }
        send(PointerEventType.Press, from, kind, button)
        run(holdMillis)
        (1..10).forEach { send(PointerEventType.Move, from + (to - from) * (it / 10f), kind) }
        inTheMiddle()
        send(PointerEventType.Release, to, kind, button)
        run(600)
    }

    fun press(key: Key) {
        scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
        scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
        run(400)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class EditorScreenTest {
    private val documents = FakeDocuments("a", "b", "c", "d")
    private val dispatcher = UnconfinedTestDispatcher()
    private val current get() = editor.viewModel.state.value.current?.id?.value
    private lateinit var editor: RenderedEditor

    /** Centre of the thumbnail at [index] on a phone of 400 by 800. */
    private fun thumbnail(index: Int) = Offset(16f + 24f + index * 56f, 690f)

    @BeforeTest
    fun setMain() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    private fun openPhone() {
        editor = RenderedEditor(documents, 400, 800, dispatcher.scheduler)
    }

    @Test
    fun pageIsDraggedWithTheMouse() {
        openPhone()
        editor.picture("phone")
        editor.drag(thumbnail(0), thumbnail(2)) { editor.picture("dragging") }
        assertThat(documents.ids).containsExactly("b", "c", "a", "d")
        assertThat(current).isEqualTo("a")
    }

    @Test
    fun pageIsDraggedAfterALongPress() {
        openPhone()
        editor.drag(thumbnail(3), thumbnail(1), PointerType.Touch, holdMillis = 700)
        assertThat(documents.ids).containsExactly("a", "d", "b", "c")
    }

    @Test
    fun longPressWithoutMovingOpensTheMenu() {
        openPhone()
        editor.drag(thumbnail(2), thumbnail(2), PointerType.Touch, holdMillis = 700)
        editor.picture("menu")
        assertThat(current).isEqualTo("a")
        editor.click(Offset(184f, 525f))
        assertThat(documents.ids).containsExactly("a", "c", "b", "d")
    }

    @Test
    fun quickSwipeOverTheStripMovesNothing() {
        openPhone()
        editor.drag(thumbnail(3), thumbnail(1), PointerType.Touch)
        assertThat(documents.ids).containsExactly("a", "b", "c", "d")
        assertThat(current).isEqualTo("a")
    }

    @Test
    fun swipeThumbnailAndArrowKeysChangeThePage() {
        openPhone()
        editor.drag(Offset(350f, 300f), Offset(40f, 300f), PointerType.Touch)
        assertThat(current).isEqualTo("b")
        editor.click(thumbnail(3))
        assertThat(current).isEqualTo("d")
        editor.press(Key.DirectionLeft)
        assertThat(current).isEqualTo("c")
    }

    @Test
    fun enlargedPageIsMovedInsteadOfSwiped() {
        openPhone()
        editor.doubleTap(Offset(200f, 300f))
        editor.picture("enlarged")
        editor.drag(Offset(350f, 300f), Offset(40f, 300f), PointerType.Touch)
        assertThat(current).isEqualTo("a")
    }

    @Test
    fun deletedPageCanBeBroughtBackWhileAnotherIsShown() {
        openPhone()
        editor.click(thumbnail(1))
        editor.viewModel.onAction(EditorAction.OnDeletePageClick(editor.viewModel.state.value.current!!.id))
        editor.run(500)
        editor.picture("deleted")
        assertThat(current).isEqualTo("c")
        editor.viewModel.onAction(EditorAction.OnUndoClick(editor.viewModel.state.value.message!!))
        editor.run(500)
        assertThat(current).isEqualTo("b")
        assertThat(documents.ids).containsExactly("a", "b", "c", "d")
    }

    @Test
    fun wideWindowShowsPagesAndToolsBesideThePage() {
        editor = RenderedEditor(documents, 1200, 800, dispatcher.scheduler)
        editor.picture("wide")
        editor.drag(Offset(56f, 120f), Offset(56f, 330f))
        assertThat(documents.ids).containsExactly("b", "c", "a", "d")
    }

    @Test
    fun filtersOpenAboveTheTools() {
        openPhone()
        editor.viewModel.onAction(EditorAction.OnFilterToolClick)
        editor.run(300)
        editor.picture("filters")
        editor.viewModel.onAction(EditorAction.OnNameClick)
        editor.run(300)
        editor.picture("rename")
    }
}
