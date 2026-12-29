package com.thekalpeshpawar.documentscanner.feature.scan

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppDialog
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppIconButton
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppSnackbarHost
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppTopBar
import com.thekalpeshpawar.documentscanner.core.designsystem.component.Callout
import com.thekalpeshpawar.documentscanner.core.designsystem.component.CalloutKind
import com.thekalpeshpawar.documentscanner.core.designsystem.icon.AppIcons
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSpacing
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.DocumentScannerTheme
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.ui.ObserveAsEvents
import com.thekalpeshpawar.documentscanner.core.ui.UiText
import com.thekalpeshpawar.documentscanner.feature.scan.resources.Res
import com.thekalpeshpawar.documentscanner.feature.scan.resources.choose_images
import com.thekalpeshpawar.documentscanner.feature.scan.resources.close
import com.thekalpeshpawar.documentscanner.feature.scan.resources.files
import com.thekalpeshpawar.documentscanner.feature.scan.resources.keep_adding_pages
import com.thekalpeshpawar.documentscanner.feature.scan.resources.keep_importing
import com.thekalpeshpawar.documentscanner.feature.scan.resources.new_document
import com.thekalpeshpawar.documentscanner.feature.scan.resources.page_removed
import com.thekalpeshpawar.documentscanner.feature.scan.resources.photos
import com.thekalpeshpawar.documentscanner.feature.scan.resources.processing_takes_minutes
import com.thekalpeshpawar.documentscanner.feature.scan.resources.stop_and_close
import com.thekalpeshpawar.documentscanner.feature.scan.resources.stop_import_body
import com.thekalpeshpawar.documentscanner.feature.scan.resources.stop_import_title
import com.thekalpeshpawar.documentscanner.feature.scan.resources.undo
import kotlin.time.Instant
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Window width from which the pages are shown beside the import area. */
private val WIDE_LAYOUT = 840.dp

/** Connects the Scan screen to its ViewModel and the image pickers of the platform. */
@Composable
fun ScanRoot(
    onClose: () -> Unit,
    onDone: (DocumentId) -> Unit,
    onOpenPage: (PageId, Int) -> Unit,
    viewModel: ScanViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val importOptions = rememberImportOptions { viewModel.onAction(ScanAction.OnImagesPicked(it)) }
    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            ScanEvent.Closed -> onClose()
            is ScanEvent.Done -> onDone(event.id)
        }
    }
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        onBackCompleted = { viewModel.onAction(ScanAction.OnCloseClick) },
    )
    ScanScreen(
        state = state,
        onAction = viewModel::onAction,
        importOptions = importOptions,
        camera = rememberScanCamera(),
        thumbnail = viewModel::thumbnail,
        onPageClick = { onOpenPage(it.page.id, it.number) },
    )
}

/** Adds pages to a document with the [camera], or only by importing when it is null. [thumbnail] loads a small copy of a page image, or null when it cannot be read. */
@Composable
fun ScanScreen(
    state: ScanState,
    onAction: (ScanAction) -> Unit,
    importOptions: List<ImportOption>,
    camera: ScanCamera?,
    thumbnail: suspend (Page) -> ImageBitmap?,
    onPageClick: (ScanPageUi) -> Unit,
) {
    val snackbar = remember { SnackbarHostState() }
    ScanMessageEffect(state.message, snackbar, onAction)
    if (state.isConfirmingClose) StopImportDialog(onAction)
    val shutter = remember(camera) { camera?.let { Shutter(it, onAction) } }

    ImageDropArea(
        enabled = !state.isImporting,
        onDrop = { onAction(ScanAction.OnImagesPicked(it)) },
        modifier = Modifier.fillMaxSize(),
    ) { dragged ->
        Column(modifier = Modifier.fillMaxSize()) {
            AppTopBar(
                title = state.documentName ?: stringResource(Res.string.new_document),
                navigationIcon = {
                    AppIconButton(AppIcons.X, stringResource(Res.string.close), onClick = { onAction(ScanAction.OnCloseClick) })
                },
                actions = { if (camera != null) LightButton(camera) },
            )
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
            ) {
                val isWide = maxWidth >= WIDE_LAYOUT
                val hasPages = state.lastNumber != null
                if (isWide) {
                    Row {
                        AddPane(state, dragged, importOptions, camera, shutter, snackbar, Modifier.weight(1f).fillMaxHeight())
                        if (camera != null && shutter != null) CameraControls(camera, shutter, importOptions, !state.isImporting, isVertical = true)
                        if (hasPages) SessionSidebar(state, onAction, thumbnail, onPageClick)
                    }
                } else {
                    Column {
                        AddPane(state, dragged, importOptions, camera, shutter, snackbar, Modifier.weight(1f).fillMaxWidth())
                        if (hasPages) SessionBar(state, onAction, thumbnail, onPageClick)
                        if (camera != null && shutter != null) CameraControls(camera, shutter, importOptions, !state.isImporting, isVertical = false)
                    }
                }
            }
        }
    }
}

/** The camera image or the import area, with the warning above it and messages below. */
@Composable
private fun AddPane(
    state: ScanState,
    dragged: DraggedImages?,
    importOptions: List<ImportOption>,
    camera: ScanCamera?,
    shutter: Shutter?,
    snackbar: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        if (camera != null && shutter != null) {
            CameraView(state, camera, shutter, Modifier.fillMaxSize())
        } else {
            ImportArea(
                lastNumber = state.lastNumber,
                dragged = dragged,
                options = importOptions,
                enabled = !state.isImporting,
                modifier = Modifier.fillMaxSize().padding(AppSpacing.lg),
            )
        }
        state.largeDocumentWarning?.let { warning ->
            Callout(
                kind = CalloutKind.WARNING,
                title = warning.asString(),
                modifier = Modifier.align(Alignment.TopCenter).padding(AppSpacing.md).widthIn(max = 560.dp),
                body = stringResource(Res.string.keep_adding_pages),
            )
        }
        AppSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

/** Shows [message] in [snackbar] and reports how it ended. */
@Composable
private fun ScanMessageEffect(message: ScanMessage?, snackbar: SnackbarHostState, onAction: (ScanAction) -> Unit) {
    LaunchedEffect(message) {
        val result = when (message) {
            null -> return@LaunchedEffect
            is ScanMessage.Info -> snackbar.showSnackbar(message.text.resolve(), duration = SnackbarDuration.Long)
            is ScanMessage.PageRemoved -> snackbar.showSnackbar(
                message = getString(Res.string.page_removed, message.number),
                actionLabel = getString(Res.string.undo),
                duration = SnackbarDuration.Long,
            )
        }
        onAction(if (result == SnackbarResult.ActionPerformed) ScanAction.OnUndoRemoveClick else ScanAction.OnMessageGone(message))
    }
}

@Composable
private fun StopImportDialog(onAction: (ScanAction) -> Unit) {
    AppDialog(
        title = stringResource(Res.string.stop_import_title),
        body = stringResource(Res.string.stop_import_body),
        confirmLabel = stringResource(Res.string.stop_and_close),
        onConfirm = { onAction(ScanAction.OnStopImportClick) },
        dismissLabel = stringResource(Res.string.keep_importing),
        onDismiss = { onAction(ScanAction.OnKeepImportingClick) },
        isDestructive = true,
    )
}

@Preview(name = "Empty, one picker", widthDp = 412, heightDp = 700)
@Composable
private fun EmptyPreview() = ScanPreview(ScanState(), isMenu = false)

@Preview(name = "Empty, menu, dark", widthDp = 412, heightDp = 700)
@Composable
private fun EmptyDarkPreview() = ScanPreview(ScanState(), darkTheme = true)

@Preview(name = "Pages", widthDp = 412, heightDp = 700)
@Composable
private fun PagesPreview() = ScanPreview(ScanState(pages = samplePages(3)))

@Preview(name = "Existing document, long name", widthDp = 412, heightDp = 700)
@Composable
private fun ExistingPreview() =
    ScanPreview(ScanState(documentName = "Electricity bills and receipts of the whole year 2026", pages = samplePages(2, first = 1249)))

@Preview(name = "Importing, wide", widthDp = 1100, heightDp = 700)
@Composable
private fun ImportingPreview() = ScanPreview(ScanState(pages = samplePages(3), pendingNumbers = listOf(4, 5, 6), isImporting = true))

@Preview(name = "Warning, wide, dark", widthDp = 1100, heightDp = 700)
@Composable
private fun WarningPreview() = ScanPreview(
    ScanState(pages = samplePages(60), largeDocumentWarning = UiText.Resource(Res.string.processing_takes_minutes, listOf(3))),
    darkTheme = true,
)

@Preview(name = "Asking to stop the import", widthDp = 412, heightDp = 700)
@Composable
private fun StopImportPreview() =
    ScanPreview(ScanState(pendingNumbers = listOf(1, 2), isImporting = true, isConfirmingClose = true))

@Preview(name = "Camera", widthDp = 412, heightDp = 800)
@Composable
private fun CameraPreview() = ScanPreview(ScanState(), camera = SampleCamera(CameraPermission.GRANTED))

@Preview(name = "Camera with pages, on its side", widthDp = 915, heightDp = 412)
@Composable
private fun CameraLandscapePreview() =
    ScanPreview(ScanState(pages = samplePages(3)), camera = SampleCamera(CameraPermission.GRANTED))

@Preview(name = "Camera not asked", widthDp = 412, heightDp = 800)
@Composable
private fun CameraNotAskedPreview() = ScanPreview(ScanState(), camera = SampleCamera(CameraPermission.NOT_ASKED))

@Preview(name = "Camera denied, dark", widthDp = 412, heightDp = 800)
@Composable
private fun CameraDeniedPreview() =
    ScanPreview(ScanState(pages = samplePages(2)), darkTheme = true, camera = SampleCamera(CameraPermission.DENIED))

/** A camera without an image. */
private class SampleCamera(override val permission: CameraPermission) : ScanCamera {
    override val hasLight = true
    override val isLightOn = false

    override fun requestPermission() = Unit

    override fun openSettings() = Unit

    override fun toggleLight() = Unit

    @Composable
    override fun Viewfinder(modifier: Modifier) = Box(modifier)

    override suspend fun takePhoto(): ImageSource? = null
}

@Composable
private fun ScanPreview(state: ScanState, darkTheme: Boolean = false, isMenu: Boolean = true, camera: ScanCamera? = null) {
    val labels = if (isMenu) listOf(Res.string.photos, Res.string.files) else listOf(Res.string.choose_images)
    DocumentScannerTheme(darkTheme = darkTheme) {
        Surface(color = AppTheme.colors.background) {
            ScanScreen(state, onAction = {}, importOptions = labels.map { ImportOption(it) {} }, camera, thumbnail = { null }, onPageClick = {})
        }
    }
}

private fun samplePages(count: Int, first: Int = 1): List<ScanPageUi> =
    List(count) {
        val image = ImageRef("pages/$it/original.jpg")
        val page = Page.captured(PageId("page-$it"), DocumentId("sample"), it, image, CropQuad.FULL, Instant.fromEpochSeconds(0))
        ScanPageUi(page, first + it)
    }
