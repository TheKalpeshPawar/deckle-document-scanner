package com.thekalpeshpawar.documentscanner.feature.crop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppButton
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppDialog
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppIconButton
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppProgressBar
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppSnackbarHost
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppTopBar
import com.thekalpeshpawar.documentscanner.core.designsystem.component.ButtonStyle
import com.thekalpeshpawar.documentscanner.core.designsystem.component.Callout
import com.thekalpeshpawar.documentscanner.core.designsystem.component.CalloutKind
import com.thekalpeshpawar.documentscanner.core.designsystem.component.MessageState
import com.thekalpeshpawar.documentscanner.core.designsystem.component.RowDivider
import com.thekalpeshpawar.documentscanner.core.designsystem.component.SkeletonBlock
import com.thekalpeshpawar.documentscanner.core.designsystem.component.ToolButton
import com.thekalpeshpawar.documentscanner.core.designsystem.component.ValueSlider
import com.thekalpeshpawar.documentscanner.core.designsystem.icon.AppIcons
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSpacing
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.DocumentScannerTheme
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.geometry.NormalizedPoint
import com.thekalpeshpawar.documentscanner.core.model.geometry.PixelSize
import com.thekalpeshpawar.documentscanner.core.model.transform.FineRotation
import com.thekalpeshpawar.documentscanner.core.ui.ObserveAsEvents
import com.thekalpeshpawar.documentscanner.core.ui.UiText
import com.thekalpeshpawar.documentscanner.feature.crop.resources.Res
import com.thekalpeshpawar.documentscanner.feature.crop.resources.apply
import com.thekalpeshpawar.documentscanner.feature.crop.resources.auto_detect
import com.thekalpeshpawar.documentscanner.feature.crop.resources.cancel
import com.thekalpeshpawar.documentscanner.feature.crop.resources.corners
import com.thekalpeshpawar.documentscanner.feature.crop.resources.crop_page
import com.thekalpeshpawar.documentscanner.feature.crop.resources.discard
import com.thekalpeshpawar.documentscanner.feature.crop.resources.discard_body
import com.thekalpeshpawar.documentscanner.feature.crop.resources.discard_title
import com.thekalpeshpawar.documentscanner.feature.crop.resources.edit_corners
import com.thekalpeshpawar.documentscanner.feature.crop.resources.fine_rotation
import com.thekalpeshpawar.documentscanner.feature.crop.resources.go_back
import com.thekalpeshpawar.documentscanner.feature.crop.resources.keep_editing
import com.thekalpeshpawar.documentscanner.feature.crop.resources.move_refused_body
import com.thekalpeshpawar.documentscanner.feature.crop.resources.move_refused_title
import com.thekalpeshpawar.documentscanner.feature.crop.resources.no_page_found
import com.thekalpeshpawar.documentscanner.feature.crop.resources.output_size
import com.thekalpeshpawar.documentscanner.feature.crop.resources.photo_missing
import com.thekalpeshpawar.documentscanner.feature.crop.resources.pixel_size
import com.thekalpeshpawar.documentscanner.feature.crop.resources.reset
import com.thekalpeshpawar.documentscanner.feature.crop.resources.straighten
import com.thekalpeshpawar.documentscanner.feature.crop.resources.tilt_horizontal
import com.thekalpeshpawar.documentscanner.feature.crop.resources.tilt_vertical
import com.thekalpeshpawar.documentscanner.feature.crop.resources.whole_image
import kotlin.math.abs
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Window width from which the tools are shown beside the photo. */
private val WIDE_LAYOUT = 840.dp

/** Connects the crop editor to its ViewModel. */
@Composable
fun CropRoot(onClose: () -> Unit, viewModel: CropViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            CropEvent.Closed -> onClose()
        }
    }
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        onBackCompleted = { viewModel.onAction(CropAction.OnCloseClick) },
    )
    CropScreen(state, viewModel::onAction)
}

/** Places the corners of a page in its photo and straightens the page. */
@Composable
fun CropScreen(state: CropState, onAction: (CropAction) -> Unit) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        snackbar.showSnackbar(message.resolve(), duration = SnackbarDuration.Long)
        onAction(CropAction.OnMessageGone)
    }
    if (state.isConfirmingDiscard) DiscardDialog(onAction)

    Column(modifier = Modifier.fillMaxSize()) {
        AppTopBar(
            title = stringResource(Res.string.crop_page, state.pageNumber),
            navigationIcon = {
                AppIconButton(
                    icon = AppIcons.X,
                    contentDescription = stringResource(Res.string.cancel),
                    onClick = { onAction(CropAction.OnCloseClick) },
                    enabled = !state.isApplying,
                )
            },
            actions = {
                AppButton(
                    text = stringResource(Res.string.apply),
                    onClick = { onAction(CropAction.OnApplyClick) },
                    enabled = state.photo != null,
                    loading = state.isApplying,
                )
            },
        )
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
        ) {
            if (maxWidth >= WIDE_LAYOUT) {
                Row {
                    StagePane(state, snackbar, onAction, Modifier.weight(1f).fillMaxHeight())
                    if (state.photo != null) SidePanel(state, onAction)
                }
            } else {
                Column {
                    StagePane(state, snackbar, onAction, Modifier.weight(1f).fillMaxWidth())
                    if (state.photo != null) ToolStrip(state, onAction)
                }
            }
        }
    }
}

/** The photo with hints above it and messages below. */
@Composable
private fun StagePane(state: CropState, snackbar: SnackbarHostState, onAction: (CropAction) -> Unit, modifier: Modifier = Modifier) {
    Box(modifier = modifier) {
        when {
            state.photo != null -> CropStage(state, state.photo, onAction, Modifier.fillMaxSize())
            state.photoError != null -> MessageState(
                title = stringResource(Res.string.photo_missing),
                body = state.photoError.asString(),
                modifier = Modifier.fillMaxSize(),
                action = { AppButton(stringResource(Res.string.go_back), onClick = { onAction(CropAction.OnCloseClick) }) },
            )
            else -> SkeletonBlock(Modifier.fillMaxSize())
        }
        if (state.isDetecting) AppProgressBar(Modifier.align(Alignment.TopCenter).fillMaxWidth())
        if (state.isMoveRefused) {
            Callout(
                kind = CalloutKind.WARNING,
                title = stringResource(Res.string.move_refused_title),
                modifier = Modifier.align(Alignment.BottomCenter).padding(AppSpacing.md).widthIn(max = 420.dp),
                body = stringResource(Res.string.move_refused_body),
            )
        }
        AppSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

/** The tools below the photo on narrow windows, with the sliders above them while they are open. */
@Composable
private fun ToolStrip(state: CropState, onAction: (CropAction) -> Unit) {
    Column(modifier = Modifier.background(AppTheme.colors.surface)) {
        RowDivider()
        if (state.isStraightening) {
            Column(modifier = Modifier.padding(start = AppSpacing.lg, end = AppSpacing.lg, top = AppSpacing.sm)) {
                StraightenPanel(state, onAction)
            }
        }
        Row(modifier = Modifier.fillMaxWidth().padding(AppSpacing.sm), horizontalArrangement = Arrangement.SpaceEvenly) {
            ToolButton(AppIcons.WandSparkles, stringResource(Res.string.auto_detect), onClick = { onAction(CropAction.OnAutoDetectClick) })
            ToolButton(AppIcons.Maximize, stringResource(Res.string.whole_image), onClick = { onAction(CropAction.OnWholeImageClick) })
            ToolButton(
                icon = AppIcons.SlidersHorizontal,
                label = stringResource(Res.string.straighten),
                onClick = { onAction(CropAction.OnStraightenClick) },
                active = state.isStraightening,
            )
        }
    }
}

/** The tools beside the photo on wide windows. */
@Composable
private fun SidePanel(state: CropState, onAction: (CropAction) -> Unit) {
    Column(
        modifier = Modifier
            .width(288.dp)
            .fillMaxHeight()
            .background(AppTheme.colors.surface)
            .verticalScroll(rememberScrollState())
            .padding(AppSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xl),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            Text(stringResource(Res.string.corners), color = AppTheme.colors.onSurface, style = AppTheme.typography.titleSmall)
            AppButton(
                text = stringResource(Res.string.auto_detect),
                onClick = { onAction(CropAction.OnAutoDetectClick) },
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.OUTLINE,
                icon = AppIcons.WandSparkles,
                loading = state.isDetecting,
            )
            AppButton(
                text = stringResource(Res.string.whole_image),
                onClick = { onAction(CropAction.OnWholeImageClick) },
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.OUTLINE,
                icon = AppIcons.Maximize,
            )
            if (state.isStraightening) {
                AppButton(
                    text = stringResource(Res.string.edit_corners),
                    onClick = { onAction(CropAction.OnEditCornersClick) },
                    modifier = Modifier.fillMaxWidth(),
                    style = ButtonStyle.TEXT,
                )
            }
        }
        StraightenPanel(state, onAction)
        OutputSize(state.pageGeometry.size)
    }
}

/** The three sliders with a button that returns them to zero. */
@Composable
private fun StraightenPanel(state: CropState, onAction: (CropAction) -> Unit) {
    val current = state.edits.straightening
    fun change(changed: Straightening) = onAction(CropAction.OnStraighteningChange(changed))
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(Res.string.straighten),
                modifier = Modifier.weight(1f),
                color = AppTheme.colors.onSurface,
                style = AppTheme.typography.titleSmall,
            )
            AppButton(
                text = stringResource(Res.string.reset),
                onClick = { onAction(CropAction.OnResetStraighteningClick) },
                style = ButtonStyle.TEXT,
                enabled = current != Straightening(),
            )
        }
        ValueSlider(
            label = stringResource(Res.string.fine_rotation),
            valueText = current.degrees.toDegreesText(),
            value = current.degrees,
            onValueChange = { change(current.copy(degrees = (it * 10).roundToInt() / 10f)) },
            valueRange = -FineRotation.MAX_DEGREES..FineRotation.MAX_DEGREES,
        )
        ValueSlider(
            label = stringResource(Res.string.tilt_vertical),
            valueText = current.verticalTilt.toSignedText(),
            value = current.verticalTilt.toFloat(),
            onValueChange = { change(current.copy(verticalTilt = it.roundToInt())) },
            valueRange = TILT_RANGE,
        )
        ValueSlider(
            label = stringResource(Res.string.tilt_horizontal),
            valueText = current.horizontalTilt.toSignedText(),
            value = current.horizontalTilt.toFloat(),
            onValueChange = { change(current.copy(horizontalTilt = it.roundToInt())) },
            valueRange = TILT_RANGE,
        )
    }
}

@Composable
private fun OutputSize(size: PixelSize) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(Res.string.output_size),
            modifier = Modifier.weight(1f),
            color = AppTheme.colors.onSurfaceVariant,
            style = AppTheme.typography.bodySmall,
        )
        Text(
            text = stringResource(Res.string.pixel_size, size.width, size.height),
            color = AppTheme.colors.onSurfaceVariant,
            style = AppTheme.typography.data,
        )
    }
}

@Composable
private fun DiscardDialog(onAction: (CropAction) -> Unit) {
    AppDialog(
        title = stringResource(Res.string.discard_title),
        body = stringResource(Res.string.discard_body),
        confirmLabel = stringResource(Res.string.discard),
        onConfirm = { onAction(CropAction.OnDiscardClick) },
        dismissLabel = stringResource(Res.string.keep_editing),
        onDismiss = { onAction(CropAction.OnKeepEditingClick) },
        isDestructive = true,
    )
}

private val TILT_RANGE = -Straightening.MAX_TILT.toFloat()..Straightening.MAX_TILT.toFloat()

/** This angle with one decimal, for example "−3.5°". */
internal fun Float.toDegreesText(): String {
    val tenths = abs((this * 10).roundToInt())
    return "${if (this < 0 && tenths > 0) "−" else ""}${tenths / 10}.${tenths % 10}°"
}

private fun Int.toSignedText(): String = if (this < 0) "−${-this}" else toString()

@Preview(name = "Corners", widthDp = 412, heightDp = 800)
@Composable
private fun CornersPreview() = CropPreview(sampleState())

@Preview(name = "Dragging a corner, dark", widthDp = 412, heightDp = 800)
@Composable
private fun DraggingPreview() = CropPreview(sampleState().copy(draggedHandle = CropHandleId.TOP_LEFT), darkTheme = true)

@Preview(name = "Refused move", widthDp = 412, heightDp = 800)
@Composable
private fun RefusedPreview() = CropPreview(sampleState().copy(isMoveRefused = true))

@Preview(name = "Straightening", widthDp = 412, heightDp = 800)
@Composable
private fun StraighteningPreview() = CropPreview(
    sampleState().let { it.copy(isStraightening = true, edits = it.edits.copy(straightening = Straightening(-3.5f, 12, 0))) },
)

@Preview(name = "Wide", widthDp = 1100, heightDp = 700)
@Composable
private fun WidePreview() = CropPreview(sampleState())

@Preview(name = "Wide, straightening, dark", widthDp = 1100, heightDp = 700)
@Composable
private fun WideStraighteningPreview() = CropPreview(sampleState().copy(isStraightening = true), darkTheme = true)

@Preview(name = "Detecting", widthDp = 1100, heightDp = 700)
@Composable
private fun DetectingPreview() = CropPreview(sampleState().copy(isDetecting = true))

@Preview(name = "Applying", widthDp = 412, heightDp = 800)
@Composable
private fun ApplyingPreview() = CropPreview(sampleState().copy(isApplying = true))

@Preview(name = "Loading", widthDp = 412, heightDp = 800)
@Composable
private fun LoadingPreview() = CropPreview(CropState(pageNumber = 2))

@Preview(name = "Photo missing", widthDp = 412, heightDp = 800)
@Composable
private fun MissingPreview() = CropPreview(CropState(photoError = UiText.Resource(Res.string.no_page_found)))

@Preview(name = "Asking to discard", widthDp = 412, heightDp = 800)
@Composable
private fun DiscardPreview() = CropPreview(sampleState().copy(isConfirmingDiscard = true))

@Composable
private fun CropPreview(state: CropState, darkTheme: Boolean = false) {
    DocumentScannerTheme(darkTheme = darkTheme) {
        Surface(color = AppTheme.colors.background) { CropScreen(state, onAction = {}) }
    }
}

private fun sampleState(): CropState {
    val photo = ImageBitmap(300, 400)
    val canvas = Canvas(photo)
    canvas.drawRect(0f, 0f, 300f, 400f, Paint().apply { color = Color.Gray })
    canvas.drawRect(45f, 48f, 255f, 352f, Paint().apply { color = Color.White })
    val corners = listOf(NormalizedPoint(0.15f, 0.12f), NormalizedPoint(0.85f, 0.12f), NormalizedPoint(0.85f, 0.88f), NormalizedPoint(0.15f, 0.88f))
    return CropState(
        pageNumber = 2,
        photo = photo,
        photoSize = PixelSize(3000, 4000),
        edits = CropEdits(CropQuad.ordered(corners).getOrNull() ?: CropQuad.FULL),
    )
}
