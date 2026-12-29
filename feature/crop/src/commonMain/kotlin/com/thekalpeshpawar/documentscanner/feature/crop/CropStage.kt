package com.thekalpeshpawar.documentscanner.feature.crop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import com.thekalpeshpawar.documentscanner.core.designsystem.component.CropHandle
import com.thekalpeshpawar.documentscanner.core.designsystem.component.CropHandleKind
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSizes
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.feature.crop.resources.Res
import com.thekalpeshpawar.documentscanner.feature.crop.resources.bottom_edge
import com.thekalpeshpawar.documentscanner.feature.crop.resources.bottom_left_corner
import com.thekalpeshpawar.documentscanner.feature.crop.resources.bottom_right_corner
import com.thekalpeshpawar.documentscanner.feature.crop.resources.handle_position
import com.thekalpeshpawar.documentscanner.feature.crop.resources.left_edge
import com.thekalpeshpawar.documentscanner.feature.crop.resources.move_down
import com.thekalpeshpawar.documentscanner.feature.crop.resources.move_left
import com.thekalpeshpawar.documentscanner.feature.crop.resources.move_right
import com.thekalpeshpawar.documentscanner.feature.crop.resources.move_up
import com.thekalpeshpawar.documentscanner.feature.crop.resources.right_edge
import com.thekalpeshpawar.documentscanner.feature.crop.resources.top_edge
import com.thekalpeshpawar.documentscanner.feature.crop.resources.top_left_corner
import com.thekalpeshpawar.documentscanner.feature.crop.resources.top_right_corner
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.pow
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Free space around the whole photo, so that handles at its edges can be touched. */
private val STAGE_MARGIN = 28.dp

/** Distance from a handle at which a touch still takes it. */
private val TOUCH_RADIUS = 48.dp

/** How much closer a touch has to be to an edge handle than to a corner. */
private val CORNER_ADVANTAGE = 12.dp

private val LOUPE_RADIUS = 56.dp

/** Distance between the touched point and the edge of the magnifier. */
private val LOUPE_DISTANCE = 36.dp

private const val LOUPE_ZOOM = 2.5f

/** Zoom from which a sharper copy of the photo is requested. */
private const val DETAIL_ZOOM = 1.5f

/** Enlargement for one step of the mouse wheel. */
private const val WHEEL_ZOOM = 1.15f

/** Steps of an arrow key alone and together with Shift. */
private val SMALL_STEP = 1.dp
private val LARGE_STEP = 10.dp

/** The photo with its corners, or the finished page while it is straightened. */
@Composable
internal fun CropStage(state: CropState, photo: ImageBitmap, onAction: (CropAction) -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier = modifier.background(AppTheme.colors.viewfinder).clipToBounds()) {
        val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val margin = with(LocalDensity.current) { STAGE_MARGIN.toPx() }
        if (state.isStraightening) {
            FinishedPage(photo, StageViewport(state.pageGeometry, area, margin))
        } else {
            CornerStage(state, photo, area, margin, onAction)
        }
    }
}

@Composable
private fun FinishedPage(photo: ImageBitmap, viewport: StageViewport) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val page = Rect(viewport.origin, viewport.pageSize)
        clipRect(page.left, page.top, page.right, page.bottom) { drawPhoto(photo, viewport) }
    }
}

@Composable
private fun CornerStage(state: CropState, photo: ImageBitmap, area: Size, margin: Float, onAction: (CropAction) -> Unit) {
    var zoom by remember(area) { mutableStateOf(StageZoom()) }
    val viewport = StageViewport(state.photoGeometry, area, margin, zoom)
    val currentViewport by rememberUpdatedState(viewport)
    val currentState by rememberUpdatedState(state)
    val currentOnAction by rememberUpdatedState(onAction)
    val focus = remember { CropHandleId.entries.associateWith { FocusRequester() } }
    val needsDetail = zoom.scale >= DETAIL_ZOOM || state.draggedHandle != null
    LaunchedEffect(needsDetail) { if (needsDetail) onAction(CropAction.OnPhotoEnlarged) }

    val colors = AppTheme.colors
    val outline = CropHandleId.entries.filter { it.isCorner }.map { viewport.toView(state.edits.quad.position(it)) }
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                cropGestures(
                    viewport = { currentViewport },
                    state = { currentState },
                    onZoom = { zoom = it },
                    onTouch = { focus.getValue(it).requestFocus() },
                    onAction = { currentOnAction(it) },
                )
            }
            .pointerInput(Unit) { wheelZoom({ currentViewport }, onZoom = { zoom = it }) },
    ) {
        drawPhoto(photo, viewport)
        val page = Path().apply { addPolygon(outline) }
        val outside = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(viewport.origin, viewport.pageSize))
            addPath(page)
        }
        drawPath(outside, colors.viewfinder.copy(alpha = 0.55f))
        drawPath(page, colors.signal, style = Stroke(2.dp.toPx()))
    }
    CropHandleId.entries.forEach { handle ->
        StageHandle(handle, state, viewport, onAction, Modifier.focusRequester(focus.getValue(handle)))
    }
    state.draggedHandle?.let { handle -> Loupe(photo, viewport, outline, viewport.toView(state.edits.quad.position(handle)), area) }
}

/** One handle at its place; it can be moved with the arrow keys and by assistive tools. */
@Composable
private fun StageHandle(
    handle: CropHandleId,
    state: CropState,
    viewport: StageViewport,
    onAction: (CropAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val quad = state.edits.quad
    val point = quad.position(handle)
    val position = viewport.toView(point)
    val label = stringResource(handle.label)
    val pixels = stringResource(
        Res.string.handle_position,
        (point.x * state.photoSize.width).roundToInt(),
        (point.y * state.photoSize.height).roundToInt(),
    )
    val density = LocalDensity.current
    fun nudge(direction: Offset, step: Float) {
        val distance = viewport.photoDistance(position, direction * step)
        onAction(CropAction.OnNudge(handle, distance.x, distance.y))
    }
    val directions = listOf(
        stringResource(Res.string.move_up) to Offset(0f, -1f),
        stringResource(Res.string.move_down) to Offset(0f, 1f),
        stringResource(Res.string.move_left) to Offset(-1f, 0f),
        stringResource(Res.string.move_right) to Offset(1f, 0f),
    )
    Box(
        modifier = Modifier
            .offset { (position - Offset(AppSizes.touch.toPx() / 2, AppSizes.touch.toPx() / 2)).round() }
            .rotate(if (handle.isCorner) 0f else viewport.edgeAngle(quad, handle)),
    ) {
        CropHandle(
            kind = if (handle.isCorner) CropHandleKind.CORNER else CropHandleKind.HORIZONTAL_EDGE,
            modifier = modifier
                .onKeyEvent { event ->
                    val direction = event.key.direction()
                    if (direction == null || event.type != KeyEventType.KeyDown) return@onKeyEvent false
                    nudge(direction, with(density) { (if (event.isShiftPressed) LARGE_STEP else SMALL_STEP).toPx() })
                    true
                }
                .focusable()
                .semantics {
                    contentDescription = label
                    stateDescription = pixels
                    customActions = directions.map { (name, direction) ->
                        CustomAccessibilityAction(name) {
                            nudge(direction, with(density) { LARGE_STEP.toPx() })
                            true
                        }
                    }
                },
            active = state.draggedHandle == handle,
        )
    }
}

/** Magnified photo around [target], beside the finger. */
@Composable
private fun Loupe(photo: ImageBitmap, viewport: StageViewport, outline: List<Offset>, target: Offset, area: Size) {
    val colors = AppTheme.colors
    Canvas(modifier = Modifier.fillMaxSize()) {
        val radius = LOUPE_RADIUS.toPx()
        val distance = radius + LOUPE_DISTANCE.toPx()
        val above = target.y - distance
        val center = Offset(
            target.x.coerceIn(radius, maxOf(radius, area.width - radius)),
            if (above >= radius) above else target.y + distance,
        )
        val circle = Path().apply { addOval(Rect(center, radius)) }
        clipPath(circle) {
            drawRect(colors.viewfinder)
            translate(center.x - target.x, center.y - target.y) {
                scale(LOUPE_ZOOM, pivot = target) {
                    drawPhoto(photo, viewport)
                    drawPath(Path().apply { addPolygon(outline) }, colors.signal, style = Stroke(2.dp.toPx() / LOUPE_ZOOM))
                }
            }
            val arm = 8.dp.toPx()
            drawLine(colors.signal, center - Offset(arm, 0f), center + Offset(arm, 0f), 1.dp.toPx())
            drawLine(colors.signal, center - Offset(0f, arm), center + Offset(0f, arm), 1.dp.toPx())
        }
        drawCircle(colors.paper, radius, center, style = Stroke(2.dp.toPx()))
    }
}

private fun DrawScope.drawPhoto(photo: ImageBitmap, viewport: StageViewport) {
    withTransform({ transform(viewport.drawingMatrix(photo.width, photo.height)) }) {
        drawImage(photo, dstSize = IntSize(photo.width, photo.height), filterQuality = FilterQuality.Medium)
    }
}

/** Drags the touched handle with one finger, moves an enlarged photo with one finger, and enlarges it with two. */
private suspend fun PointerInputScope.cropGestures(
    viewport: () -> StageViewport,
    state: () -> CropState,
    onZoom: (StageZoom) -> Unit,
    onTouch: (CropHandleId) -> Unit,
    onAction: (CropAction) -> Unit,
) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false)
    val start = down.position
    var handle = viewport().handleAt(start, state(), TOUCH_RADIUS.toPx(), CORNER_ADVANTAGE.toPx())
    val origin = handle?.let { viewport().toView(state().edits.quad.position(it)) } ?: start
    var isEnlarging = false
    var distance = Offset.Zero
    try {
        handle?.let {
            onTouch(it)
            onAction(CropAction.OnDragStart(it))
        }
        do {
            val event = awaitPointerEvent()
            val pressed = event.changes.count { it.pressed }
            if (pressed > 1) {
                if (handle != null) {
                    onAction(CropAction.OnDrag(0f, 0f))
                    onAction(CropAction.OnDragEnd)
                    handle = null
                }
                isEnlarging = true
                val centroid = event.calculateCentroid(useCurrent = false)
                if (centroid != Offset.Unspecified) onZoom(viewport().zoomed(event.calculateZoom(), centroid, event.calculatePan()))
            } else if (!isEnlarging) {
                val change = event.changes.firstOrNull { it.id == down.id }?.positionChange() ?: Offset.Zero
                if (change != Offset.Zero) {
                    distance += change
                    if (handle != null) {
                        val moved = viewport().photoDistance(origin, distance)
                        onAction(CropAction.OnDrag(moved.x, moved.y))
                    } else {
                        onZoom(viewport().zoomed(1f, start, change))
                    }
                }
            }
            event.changes.forEach { it.consume() }
        } while (pressed > 0)
    } finally {
        if (handle != null) onAction(CropAction.OnDragEnd)
    }
}

/** Enlarges the photo around the mouse pointer while Ctrl is held and the wheel turns. */
private suspend fun PointerInputScope.wheelZoom(viewport: () -> StageViewport, onZoom: (StageZoom) -> Unit) = awaitPointerEventScope {
    while (true) {
        val event = awaitPointerEvent()
        if (event.type != PointerEventType.Scroll || !event.keyboardModifiers.isCtrlPressed) continue
        val change = event.changes.first()
        onZoom(viewport().zoomed(WHEEL_ZOOM.pow(-change.scrollDelta.y), change.position))
        change.consume()
    }
}

/** The handle that a touch at [position] takes, or null. */
internal fun StageViewport.handleAt(position: Offset, state: CropState, radius: Float, cornerAdvantage: Float): CropHandleId? =
    CropHandleId.entries
        .map { it to (toView(state.edits.quad.position(it)) - position).getDistance() }
        .filter { (_, distance) -> distance <= radius }
        .minByOrNull { (handle, distance) -> if (handle.isCorner) distance else distance + cornerAdvantage }
        ?.first

/** Angle in degrees of the edge that [handle] moves, as it is seen on the screen. */
private fun StageViewport.edgeAngle(quad: CropQuad, handle: CropHandleId): Float {
    val (from, to) = handle.corners.map { toView(quad.corner(it)) }
    return (atan2(to.y - from.y, to.x - from.x) * 180 / PI).toFloat()
}

private fun Path.addPolygon(points: List<Offset>) {
    points.forEachIndexed { index, point -> if (index == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y) }
    close()
}

private fun Key.direction(): Offset? = when (this) {
    Key.DirectionUp -> Offset(0f, -1f)
    Key.DirectionDown -> Offset(0f, 1f)
    Key.DirectionLeft -> Offset(-1f, 0f)
    Key.DirectionRight -> Offset(1f, 0f)
    else -> null
}

private val CropHandleId.label: StringResource
    get() = when (this) {
        CropHandleId.TOP_LEFT -> Res.string.top_left_corner
        CropHandleId.TOP_RIGHT -> Res.string.top_right_corner
        CropHandleId.BOTTOM_RIGHT -> Res.string.bottom_right_corner
        CropHandleId.BOTTOM_LEFT -> Res.string.bottom_left_corner
        CropHandleId.TOP -> Res.string.top_edge
        CropHandleId.RIGHT -> Res.string.right_edge
        CropHandleId.BOTTOM -> Res.string.bottom_edge
        CropHandleId.LEFT -> Res.string.left_edge
    }
