package com.thekalpeshpawar.documentscanner.feature.editor

import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppProgressBar
import com.thekalpeshpawar.documentscanner.core.designsystem.component.SkeletonBlock
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSpacing
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.feature.editor.resources.Res
import com.thekalpeshpawar.documentscanner.feature.editor.resources.page_image
import com.thekalpeshpawar.documentscanner.feature.editor.resources.page_missing
import kotlin.math.pow
import org.jetbrains.compose.resources.stringResource

/** Zoom from which a sharper preview is loaded. */
private const val DETAIL_ZOOM = 1.5f

/** Longest edge in pixels of the sharper preview. */
private const val DETAIL_EDGE = 4096

/** Zoom after a double tap. */
private const val DOUBLE_TAP_ZOOM = 2.5f

/** Enlargement for one step of the mouse wheel. */
private const val WHEEL_ZOOM = 1.15f

/** The pages side by side, one at a time; swiping changes the page while it is not enlarged. */
@Composable
internal fun PageViewer(
    pages: List<EditorPageUi>,
    currentIndex: Int,
    preview: suspend (Page, Int) -> ImageBitmap?,
    onPageShown: (PageId) -> Unit,
    onUnreadable: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pager = rememberPagerState(initialPage = currentIndex) { pages.size }
    var isEnlarged by remember { mutableStateOf(false) }
    val currentPages by rememberUpdatedState(pages)
    val shownIndex by rememberUpdatedState(currentIndex)
    val currentOnPageShown by rememberUpdatedState(onPageShown)
    LaunchedEffect(currentIndex, pages.size) { if (pager.currentPage != currentIndex) pager.scrollToPage(currentIndex) }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { index ->
            if (index != shownIndex) currentPages.getOrNull(index)?.let { currentOnPageShown(it.id) }
        }
    }
    HorizontalPager(state = pager, modifier = modifier.clipToBounds(), userScrollEnabled = !isEnlarged) { index ->
        val page = pages.getOrNull(index) ?: return@HorizontalPager
        key(page.id) {
            ZoomablePage(
                page = page,
                isShown = index == currentIndex,
                preview = preview,
                onEnlargedChange = { if (index == shownIndex) isEnlarged = it },
                onUnreadable = onUnreadable,
            )
        }
    }
}

/** One page that is enlarged with two fingers, a double tap, or Ctrl and the mouse wheel. */
@Composable
private fun ZoomablePage(
    page: EditorPageUi,
    isShown: Boolean,
    preview: suspend (Page, Int) -> ImageBitmap?,
    onEnlargedChange: (Boolean) -> Unit,
    onUnreadable: () -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(AppSpacing.lg), contentAlignment = Alignment.Center) {
        val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val edge = previewEdge(maxOf(constraints.maxWidth, constraints.maxHeight))
        val stored = page.page
        var bitmap by remember { mutableStateOf<ImageBitmap?>(null) }
        var isLoading by remember { mutableStateOf(true) }
        var zoom by remember(area, stored.transform, isShown) { mutableStateOf(PageZoom()) }
        val isDetailed = zoom.scale >= DETAIL_ZOOM
        LaunchedEffect(stored.original, stored.warped, stored.cropQuad, stored.transform, isDetailed, edge) {
            isLoading = true
            val loaded = preview(stored, if (isDetailed) maxOf(DETAIL_EDGE, edge) else edge)
            if (loaded != null || !isDetailed) bitmap = loaded
            isLoading = false
        }
        LaunchedEffect(isShown, zoom.isEnlarged) { if (isShown) onEnlargedChange(zoom.isEnlarged) }
        val isUnreadable = bitmap == null && !isLoading
        LaunchedEffect(isShown, isUnreadable) { if (isShown && isUnreadable) onUnreadable() }

        val image = bitmap
        when {
            image != null -> {
                val fitted = area.fitting(image.width, image.height)
                val gestures = rememberUpdatedState { factor: Float, focus: Offset, distance: Offset ->
                    zoom = zoom.changed(factor, focus, distance, area, fitted)
                }
                Image(
                    bitmap = image,
                    contentDescription = stringResource(Res.string.page_image, page.number),
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) { zoomGestures({ zoom.isEnlarged }) { factor, focus, distance -> gestures.value(factor, focus, distance) } }
                        .pointerInput(Unit) { wheelZoom { factor, focus -> gestures.value(factor, focus, Offset.Zero) } }
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = { gestures.value(if (zoom.isEnlarged) 1 / MAX_ZOOM else DOUBLE_TAP_ZOOM, it, Offset.Zero) },
                            )
                        }
                        .graphicsLayer {
                            scaleX = zoom.scale
                            scaleY = zoom.scale
                            translationX = zoom.pan.x
                            translationY = zoom.pan.y
                        },
                    contentScale = ContentScale.Fit,
                    filterQuality = FilterQuality.Medium,
                )
                if (isLoading) AppProgressBar(Modifier.align(Alignment.TopCenter).fillMaxWidth())
            }
            isLoading -> SkeletonBlock(Modifier.fillMaxSize())
            else -> Text(
                text = stringResource(Res.string.page_missing),
                color = AppTheme.colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                style = AppTheme.typography.body,
            )
        }
    }
}

/** Reports two-finger gestures, and one-finger moves while [isEnlarged]; other moves are left to the pager. */
private suspend fun PointerInputScope.zoomGestures(
    isEnlarged: () -> Boolean,
    onChange: (factor: Float, focus: Offset, distance: Offset) -> Unit,
) = awaitEachGesture {
    awaitFirstDown(requireUnconsumed = false)
    do {
        val event = awaitPointerEvent()
        val pressed = event.changes.count { it.pressed }
        val focus = event.calculateCentroid(useCurrent = false)
        if (focus != Offset.Unspecified && (pressed > 1 || isEnlarged())) {
            val factor = event.calculateZoom()
            val distance = event.calculatePan()
            if (factor != 1f || distance != Offset.Zero) {
                onChange(factor, focus, distance)
                event.changes.forEach { it.consume() }
            }
        }
    } while (pressed > 0)
}

/** Reports a zoom around the mouse pointer while Ctrl is held and the wheel turns. */
private suspend fun PointerInputScope.wheelZoom(onZoom: (factor: Float, focus: Offset) -> Unit) = awaitPointerEventScope {
    while (true) {
        val event = awaitPointerEvent()
        if (event.type != PointerEventType.Scroll || !event.keyboardModifiers.isCtrlPressed) continue
        val change = event.changes.first()
        onZoom(WHEEL_ZOOM.pow(-change.scrollDelta.y), change.position)
        change.consume()
    }
}
