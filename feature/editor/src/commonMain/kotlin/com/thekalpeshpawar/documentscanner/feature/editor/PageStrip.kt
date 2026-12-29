package com.thekalpeshpawar.documentscanner.feature.editor

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AddPagesTile
import com.thekalpeshpawar.documentscanner.core.designsystem.component.PageThumbnail
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSpacing
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.ui.PagePreviewImage
import com.thekalpeshpawar.documentscanner.feature.editor.resources.Res
import com.thekalpeshpawar.documentscanner.feature.editor.resources.delete_page
import com.thekalpeshpawar.documentscanner.feature.editor.resources.move_earlier
import com.thekalpeshpawar.documentscanner.feature.editor.resources.move_later
import org.jetbrains.compose.resources.stringResource

/** Distance from the ends of the strip at which a dragged page scrolls it. */
private val SCROLL_ZONE = 56.dp

/** Fastest scrolling while a page is dragged, per frame. */
private val SCROLL_STEP = 10.dp

/** The page thumbnails in order, as a row or a column. A page is dragged with the mouse or after a long press. */
@Composable
internal fun PageStrip(
    state: EditorState,
    orientation: Orientation,
    size: DpSize,
    thumbnail: suspend (Page) -> ImageBitmap?,
    onAction: (EditorAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ids = state.pages.map { it.id }
    var order by remember(ids, state.message) { mutableStateOf(ids) }
    val byId = state.pages.associateBy { it.id }
    val shown = order.mapNotNull(byId::get)
    var menuPage by remember { mutableStateOf<PageId?>(null) }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = state.currentIndex)
    val drag = remember(list) { StripDrag(list) }
    val currentOnAction by rememberUpdatedState(onAction)
    val currentPages by rememberUpdatedState(state.pages)

    fun moveDragged() {
        val from = order.indexOfFirst { it.value == drag.key }
        val to = drag.target()?.let { key -> order.indexOfFirst { it.value == key } } ?: return
        if (from < 0 || to < 0 || from == to) return
        if (list.firstVisibleItemIndex == from || list.firstVisibleItemIndex == to) {
            list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
        }
        order = order.moved(from, to)
    }

    val zone = with(LocalDensity.current) { SCROLL_ZONE.toPx() }
    val step = with(LocalDensity.current) { SCROLL_STEP.toPx() }
    LaunchedEffect(drag.key) {
        while (drag.key != null) {
            withFrameNanos {}
            val speed = drag.scrollSpeed(zone) * step
            if (speed != 0f) {
                list.scrollBy(speed)
                moveDragged()
            }
        }
    }
    LaunchedEffect(state.currentIndex) { list.showItem(state.currentIndex) }

    val gestures = modifier.pointerInput(orientation) {
        stripDragGestures(
            itemAt = { drag.itemAt(it.along(orientation)) },
            onStart = { item, position ->
                drag.start(item, position.along(orientation))
            },
            onMove = {
                drag.position = it.along(orientation)
                moveDragged()
            },
            onEnd = { end ->
                val key = drag.key
                drag.key = null
                val to = order.indexOfFirst { it.value == key }
                if (end == DragEnd.NOT_MOVED) menuPage = order.getOrNull(to)
                if (end == DragEnd.DROPPED && to >= 0 && currentPages.getOrNull(to)?.id != order[to]) {
                    currentOnAction(EditorAction.OnMovePage(order[to], to))
                } else {
                    order = currentPages.map { it.id }
                }
            },
        )
    }
    val content: LazyListScope.() -> Unit = {
        itemsIndexed(shown, key = { _, page -> page.id.value }) { index, page ->
            StripPage(
                page = page,
                number = index + 1,
                pageCount = shown.size,
                isSelected = page.id == state.current?.id,
                size = size,
                isMenuOpen = menuPage == page.id,
                onMenuChange = { isOpen -> menuPage = page.id.takeIf { isOpen } },
                thumbnail = thumbnail,
                onAction = onAction,
                modifier = draggable(drag, page.id.value, orientation),
            )
        }
        item(key = ADD_TILE) { AddPagesTile(onClick = { onAction(EditorAction.OnAddPagesClick) }, size = size) }
    }
    val padding = PaddingValues(horizontal = AppSpacing.lg, vertical = AppSpacing.sm)
    if (orientation == Orientation.Horizontal) {
        LazyRow(gestures, list, padding, horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm), content = content)
    } else {
        LazyColumn(
            modifier = gestures,
            state = list,
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}

/** Key of the tile that adds pages. */
private const val ADD_TILE = "add"

private fun Offset.along(orientation: Orientation): Float = if (orientation == Orientation.Horizontal) x else y

/** Scrolls until the item at [index] is completely visible. */
private suspend fun LazyListState.showItem(index: Int) {
    val info = layoutInfo
    val item = info.visibleItemsInfo.firstOrNull { it.index == index }
    val isVisible = item != null && item.offset >= 0 && item.offset + item.size <= info.viewportEndOffset - info.afterContentPadding
    if (!isVisible) animateScrollToItem(index)
}

/** Moves the dragged item with the pointer, and the others to their new places. */
private fun LazyItemScope.draggable(drag: StripDrag, key: String, orientation: Orientation): Modifier =
    if (drag.key == key) {
        Modifier.zIndex(1f).graphicsLayer {
            val distance = drag.distance()
            if (orientation == Orientation.Horizontal) translationX = distance else translationY = distance
            scaleX = 1.08f
            scaleY = 1.08f
        }
    } else {
        Modifier.animateItem()
    }

/** The page that is dragged in a strip; positions are measured along the strip in pixels. */
@Stable
private class StripDrag(private val list: LazyListState) {
    /** Key of the dragged item, or null. */
    var key by mutableStateOf<String?>(null)

    /** Position of the pointer. */
    var position by mutableFloatStateOf(0f)

    /** Distance between the start of the item and the pointer. */
    private var grip = 0f

    private val inList get() = position - list.layoutInfo.beforeContentPadding

    fun itemAt(position: Float): LazyListItemInfo? {
        val inList = position - list.layoutInfo.beforeContentPadding
        return list.layoutInfo.visibleItemsInfo.firstOrNull { it.key != ADD_TILE && inList >= it.offset && inList < it.offset + it.size }
    }

    fun start(item: LazyListItemInfo, position: Float) {
        this.position = position
        grip = inList - item.offset
        key = item.key as String
    }

    /** How far the dragged item is drawn from its place. */
    fun distance(): Float {
        val item = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key } ?: return 0f
        return inList - grip - item.offset
    }

    /** Key of the item under the pointer. */
    fun target(): String? = itemAt(position)?.key as String?

    /** Part of the full speed, from -1 to 1, at which the strip scrolls when the pointer is within [zone] of an end. */
    fun scrollSpeed(zone: Float): Float {
        val end = list.layoutInfo.viewportEndOffset - list.layoutInfo.viewportStartOffset
        return when {
            position < zone -> -((zone - position) / zone).coerceAtMost(1f)
            position > end - zone -> ((position - end + zone) / zone).coerceAtMost(1f)
            else -> 0f
        }
    }
}

/** How a drag ended. */
private enum class DragEnd { DROPPED, NOT_MOVED, CANCELLED }

/** Reports drags of items before the list and the items receive them. A touch starts one with a long press. */
private suspend fun PointerInputScope.stripDragGestures(
    itemAt: (Offset) -> LazyListItemInfo?,
    onStart: (LazyListItemInfo, Offset) -> Unit,
    onMove: (Offset) -> Unit,
    onEnd: (DragEnd) -> Unit,
) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
    if (currentEvent.buttons.isSecondaryPressed || itemAt(down.position) == null) return@awaitEachGesture
    var isDragging = false
    var hasMoved = false
    var end = DragEnd.CANCELLED
    if (down.type != PointerType.Mouse) {
        val isShortOrMoved = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            do {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
            } while (change != null && change.pressed && (change.position - down.position).getDistance() <= viewConfiguration.touchSlop)
            true
        }
        if (isShortOrMoved != null) return@awaitEachGesture
        onStart(itemAt(down.position) ?: return@awaitEachGesture, down.position)
        isDragging = true
    }
    try {
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
            if (!hasMoved && change.pressed && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                if (!isDragging) onStart(itemAt(down.position) ?: break, down.position)
                isDragging = true
                hasMoved = true
            }
            if (isDragging) {
                change.consume()
                if (hasMoved && change.pressed) onMove(change.position)
                if (!change.pressed) end = if (hasMoved) DragEnd.DROPPED else DragEnd.NOT_MOVED
            }
            if (!change.pressed) break
        }
    } finally {
        if (isDragging) onEnd(end)
    }
}

/** A page whose menu opens on a long press or right click. */
@Composable
private fun StripPage(
    page: EditorPageUi,
    number: Int,
    pageCount: Int,
    isSelected: Boolean,
    size: DpSize,
    isMenuOpen: Boolean,
    onMenuChange: (Boolean) -> Unit,
    thumbnail: suspend (Page) -> ImageBitmap?,
    onAction: (EditorAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    fun choose(action: EditorAction) {
        onMenuChange(false)
        onAction(action)
    }
    Box(modifier = modifier, contentAlignment = Alignment.TopCenter) {
        PageThumbnail(
            number = number,
            selected = isSelected,
            onClick = { onAction(EditorAction.OnPageShown(page.id)) },
            size = size,
            onOpenMenu = { onMenuChange(true) },
            handlesLongPress = false,
        ) {
            PagePreviewImage(page.page, thumbnail)
        }
        DropdownMenu(expanded = isMenuOpen, onDismissRequest = { onMenuChange(false) }) {
            StripMenuItem(stringResource(Res.string.move_earlier), number > 1) { choose(EditorAction.OnMovePage(page.id, number - 2)) }
            StripMenuItem(stringResource(Res.string.move_later), number < pageCount) { choose(EditorAction.OnMovePage(page.id, number)) }
            StripMenuItem(stringResource(Res.string.delete_page), true) { choose(EditorAction.OnDeletePageClick(page.id)) }
        }
    }
}

@Composable
private fun StripMenuItem(label: String, enabled: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(label, style = AppTheme.typography.body) }, onClick = onClick, enabled = enabled)
}
