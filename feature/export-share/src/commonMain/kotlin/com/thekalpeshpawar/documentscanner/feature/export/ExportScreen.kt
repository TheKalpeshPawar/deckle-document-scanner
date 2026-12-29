package com.thekalpeshpawar.documentscanner.feature.export

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppButton
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppIconButton
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppProgressBar
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppSnackbarHost
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppTopBar
import com.thekalpeshpawar.documentscanner.core.designsystem.component.ButtonStyle
import com.thekalpeshpawar.documentscanner.core.designsystem.component.PageFrame
import com.thekalpeshpawar.documentscanner.core.designsystem.component.PageThumbnail
import com.thekalpeshpawar.documentscanner.core.designsystem.component.RadioRow
import com.thekalpeshpawar.documentscanner.core.designsystem.component.RowDivider
import com.thekalpeshpawar.documentscanner.core.designsystem.component.SegmentedControl
import com.thekalpeshpawar.documentscanner.core.designsystem.component.ThumbnailSizes
import com.thekalpeshpawar.documentscanner.core.designsystem.icon.AppIcons
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSpacing
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.DocumentScannerTheme
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.forScriptOf
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.settings.ExportFormat
import com.thekalpeshpawar.documentscanner.core.ui.ObserveAsEvents
import com.thekalpeshpawar.documentscanner.core.ui.PagePreviewImage
import com.thekalpeshpawar.documentscanner.core.ui.UiText
import com.thekalpeshpawar.documentscanner.core.ui.toGroupedString
import com.thekalpeshpawar.documentscanner.feature.export.resources.Res
import com.thekalpeshpawar.documentscanner.feature.export.resources.all_pages
import com.thekalpeshpawar.documentscanner.feature.export.resources.can_leave
import com.thekalpeshpawar.documentscanner.feature.export.resources.cancel_export
import com.thekalpeshpawar.documentscanner.feature.export.resources.export
import com.thekalpeshpawar.documentscanner.feature.export.resources.exporting
import com.thekalpeshpawar.documentscanner.feature.export.resources.failed
import com.thekalpeshpawar.documentscanner.feature.export.resources.failed_disk_full
import com.thekalpeshpawar.documentscanner.feature.export.resources.failed_missing
import com.thekalpeshpawar.documentscanner.feature.export.resources.format
import com.thekalpeshpawar.documentscanner.feature.export.resources.format_images
import com.thekalpeshpawar.documentscanner.feature.export.resources.format_pdf
import com.thekalpeshpawar.documentscanner.feature.export.resources.go_back
import com.thekalpeshpawar.documentscanner.feature.export.resources.no_app_to_open
import com.thekalpeshpawar.documentscanner.feature.export.resources.no_pages_selected
import com.thekalpeshpawar.documentscanner.feature.export.resources.open
import com.thekalpeshpawar.documentscanner.feature.export.resources.pages
import com.thekalpeshpawar.documentscanner.feature.export.resources.save_images
import com.thekalpeshpawar.documentscanner.feature.export.resources.save_pdf
import com.thekalpeshpawar.documentscanner.feature.export.resources.saved_file
import com.thekalpeshpawar.documentscanner.feature.export.resources.saved_images
import com.thekalpeshpawar.documentscanner.feature.export.resources.saving
import com.thekalpeshpawar.documentscanner.feature.export.resources.selected_pages
import com.thekalpeshpawar.documentscanner.feature.export.resources.share
import com.thekalpeshpawar.documentscanner.feature.export.resources.size_kilobytes
import com.thekalpeshpawar.documentscanner.feature.export.resources.size_megabytes
import com.thekalpeshpawar.documentscanner.feature.export.resources.size_unknown
import kotlin.math.roundToInt
import kotlin.time.Instant
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Widest the content becomes on large windows. */
private val CONTENT_WIDTH = 560.dp

/** Connects the Export screen to its ViewModel, the save dialog and the sharing of the platform. */
@Composable
fun ExportRoot(onClose: () -> Unit, viewModel: ExportViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pickDestination = rememberDestinationPicker { viewModel.onAction(ExportAction.OnDestinationPicked(it)) }
    val shareFiles = rememberShare()
    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            ExportEvent.Closed -> onClose()
            is ExportEvent.Share -> shareFiles?.invoke(event.files)
        }
    }
    ExportScreen(state, viewModel::onAction, onClose, pickDestination, canShare = shareFiles != null, viewModel::thumbnail)
}

/** Chooses the format and the pages of an export. [onSave] asks for a place, and [thumbnail] loads a small copy of a page. */
@Composable
fun ExportScreen(
    state: ExportState,
    onAction: (ExportAction) -> Unit,
    onClose: () -> Unit,
    onSave: (SaveRequest) -> Unit,
    canShare: Boolean,
    thumbnail: suspend (Page) -> ImageBitmap?,
) {
    val snackbar = remember { SnackbarHostState() }
    ExportMessageEffect(state.message, snackbar, onAction)
    Column(modifier = Modifier.fillMaxSize()) {
        AppTopBar(
            title = stringResource(Res.string.export),
            navigationIcon = { AppIconButton(AppIcons.ArrowLeft, stringResource(Res.string.go_back), onClick = onClose) },
        )
        Column(modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                if (state.pages.isNotEmpty()) ExportOptions(state, onAction, thumbnail)
                AppSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
            }
            RowDivider()
            Box(modifier = Modifier.fillMaxWidth().background(AppTheme.colors.surface), contentAlignment = Alignment.Center) {
                Column(
                    modifier = Modifier.widthIn(max = CONTENT_WIDTH).padding(AppSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                    if (state.running == null) ExportButtons(state, onAction, onSave, canShare) else RunningExport(state.running, onAction)
                }
            }
        }
    }
}

/** The choices, with the pages below them while single pages are chosen. */
@Composable
private fun ExportOptions(state: ExportState, onAction: (ExportAction) -> Unit, thumbnail: suspend (Page) -> ImageBitmap?) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(ThumbnailSizes.large.width + AppSpacing.sm),
        modifier = Modifier.widthIn(max = CONTENT_WIDTH),
        contentPadding = PaddingValues(AppSpacing.lg),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { ExportSummary(state, thumbnail) }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(modifier = Modifier.padding(top = AppSpacing.md), verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                Heading(stringResource(Res.string.format))
                SegmentedControl(
                    options = listOf(stringResource(Res.string.format_pdf), stringResource(Res.string.format_images)),
                    selectedIndex = state.format.ordinal,
                    onSelect = { onAction(ExportAction.OnFormatClick(ExportFormat.entries[it])) },
                )
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(modifier = Modifier.padding(top = AppSpacing.md)) {
                Heading(stringResource(Res.string.pages))
                RadioRow(
                    text = pluralStringResource(Res.plurals.all_pages, state.pages.size, state.pages.size.toGroupedString()),
                    selected = state.isAllPages,
                    onClick = { onAction(ExportAction.OnPagesClick(isAllPages = true)) },
                )
                RadioRow(
                    text = stringResource(Res.string.selected_pages),
                    selected = !state.isAllPages,
                    onClick = { onAction(ExportAction.OnPagesClick(isAllPages = false)) },
                )
            }
        }
        if (!state.isAllPages) {
            items(state.pages, key = { it.page.id.value }) { page ->
                Box(contentAlignment = Alignment.TopCenter) {
                    PageThumbnail(
                        number = page.number,
                        selected = page.isSelected,
                        onClick = { onAction(ExportAction.OnPageClick(page.page.id)) },
                        size = ThumbnailSizes.large,
                    ) {
                        PagePreviewImage(page.page, thumbnail)
                        if (page.isSelected) SelectionMark(Modifier.align(Alignment.TopEnd))
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectionMark(modifier: Modifier = Modifier) {
    Icon(
        painter = AppIcons.Check,
        contentDescription = null,
        modifier = modifier.background(AppTheme.colors.signal).size(20.dp).padding(2.dp),
        tint = AppTheme.colors.onSignal,
    )
}

@Composable
private fun Heading(text: String) {
    Text(text, Modifier.semantics { heading() }, color = AppTheme.colors.onSurface, style = AppTheme.typography.titleSmall)
}

/** The first exported page with the file name and the expected size. */
@Composable
private fun ExportSummary(state: ExportState, thumbnail: suspend (Page) -> ImageBitmap?) {
    val chosen = state.pages.filter { it.isSelected }
    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.lg), verticalAlignment = Alignment.CenterVertically) {
        PageFrame(modifier = Modifier.size(ThumbnailSizes.large)) {
            PagePreviewImage((chosen.firstOrNull() ?: state.pages.first()).page, thumbnail)
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = state.title,
                color = AppTheme.colors.onSurface,
                overflow = TextOverflow.Ellipsis,
                maxLines = 2,
                style = AppTheme.typography.titleSmall.forScriptOf(state.title),
            )
            Text(
                text = if (chosen.isEmpty()) stringResource(Res.string.no_pages_selected) else sizeText(state.estimatedBytes).asString(),
                color = AppTheme.colors.onSurfaceVariant,
                style = AppTheme.typography.data,
            )
        }
    }
}

@Composable
private fun ExportButtons(state: ExportState, onAction: (ExportAction) -> Unit, onSave: (SaveRequest) -> Unit, canShare: Boolean) {
    AppButton(
        text = stringResource(if (state.format == ExportFormat.PDF) Res.string.save_pdf else Res.string.save_images),
        onClick = { state.saveRequest?.let(onSave) },
        modifier = Modifier.fillMaxWidth(),
        icon = AppIcons.Download,
        enabled = state.saveRequest != null,
    )
    if (canShare) {
        AppButton(
            text = stringResource(Res.string.share),
            onClick = { onAction(ExportAction.OnShareClick) },
            modifier = Modifier.fillMaxWidth(),
            style = ButtonStyle.OUTLINE,
            icon = AppIcons.Share2,
            enabled = state.saveRequest != null,
        )
    }
}

/** Progress of [export] with the button that cancels it. */
@Composable
private fun RunningExport(export: ExportJob.Running, onAction: (ExportAction) -> Unit) {
    val isDrawn = export.finished == export.total
    Text(
        text = if (isDrawn) {
            stringResource(Res.string.saving)
        } else {
            stringResource(Res.string.exporting, (export.finished + 1).toGroupedString(), export.total.toGroupedString())
        },
        color = AppTheme.colors.onSurface,
        style = AppTheme.typography.data,
    )
    AppProgressBar(progress = if (isDrawn) null else export.finished.toFloat() / export.total)
    if (export.isLong && !export.isForSharing) {
        Text(stringResource(Res.string.can_leave), color = AppTheme.colors.onSurfaceVariant, style = AppTheme.typography.bodySmall)
    }
    AppButton(
        text = stringResource(Res.string.cancel_export),
        onClick = { onAction(ExportAction.OnCancelClick) },
        modifier = Modifier.fillMaxWidth(),
        style = ButtonStyle.OUTLINE,
    )
}

/** Shows [message] in [snackbar], and opens the saved file on request. */
@Composable
private fun ExportMessageEffect(message: ExportMessage?, snackbar: SnackbarHostState, onAction: (ExportAction) -> Unit) {
    LaunchedEffect(message) {
        when (message) {
            null -> return@LaunchedEffect
            is ExportMessage.Failed -> snackbar.showSnackbar(getString(message.error.text), duration = SnackbarDuration.Long)
            is ExportMessage.Saved -> {
                val export = message.export
                val text = export.name?.let { getString(Res.string.saved_file, it) }
                    ?: getPluralString(Res.plurals.saved_images, export.fileCount, export.fileCount.toGroupedString())
                val label = if (export.open == null) null else getString(Res.string.open)
                val result = snackbar.showSnackbar(text, actionLabel = label, duration = SnackbarDuration.Long)
                if (result == SnackbarResult.ActionPerformed && export.open?.invoke() == false) {
                    snackbar.showSnackbar(getString(Res.string.no_app_to_open), duration = SnackbarDuration.Long)
                }
            }
        }
        onAction(ExportAction.OnMessageGone)
    }
}

private val DataError.Local.text
    get() = when (this) {
        DataError.Local.DISK_FULL -> Res.string.failed_disk_full
        DataError.Local.NOT_FOUND, DataError.Local.UNSUPPORTED_FORMAT -> Res.string.failed_missing
        DataError.Local.UNKNOWN -> Res.string.failed
    }

/** The size [bytes] in words, for example "About 2.4 MB". */
internal fun sizeText(bytes: Long?): UiText {
    if (bytes == null) return UiText.Resource(Res.string.size_unknown)
    val tenths = (bytes / 100_000.0).roundToInt()
    return when {
        tenths < 10 -> UiText.Resource(Res.string.size_kilobytes, listOf((bytes / 1000).coerceAtLeast(1).toString()))
        tenths < 100 -> UiText.Resource(Res.string.size_megabytes, listOf("${tenths / 10}.${tenths % 10}"))
        else -> UiText.Resource(Res.string.size_megabytes, listOf((bytes / 1_000_000.0).roundToInt().toGroupedString()))
    }
}

@Preview(name = "Options", widthDp = 400, heightDp = 800)
@Composable
private fun OptionsPreview() = SampleExport(sampleState())

@Preview(name = "Selected pages, dark", widthDp = 400, heightDp = 800)
@Composable
private fun SelectionPreview() = SampleExport(sampleState().copy(isAllPages = false, format = ExportFormat.IMAGES), darkTheme = true)

@Preview(name = "Long export", widthDp = 400, heightDp = 800)
@Composable
private fun RunningPreview() =
    SampleExport(sampleState().copy(running = ExportJob.Running(411, 1250, isForSharing = false, isLong = true)))

@Preview(name = "Desktop", widthDp = 1100, heightDp = 700)
@Composable
private fun DesktopPreview() = SampleExport(sampleState(), canShare = false)

@Composable
private fun SampleExport(state: ExportState, darkTheme: Boolean = false, canShare: Boolean = true) {
    DocumentScannerTheme(darkTheme = darkTheme) {
        Surface(color = AppTheme.colors.background) {
            ExportScreen(state, onAction = {}, onClose = {}, onSave = {}, canShare = canShare, thumbnail = { null })
        }
    }
}

private fun sampleState() = ExportState(
    title = "Electricity bill March.pdf",
    pages = List(4) { index ->
        val page = Page.captured(PageId("$index"), DocumentId("bill"), index, ImageRef("$index.jpg"), CropQuad.FULL, Instant.fromEpochSeconds(0))
        ExportPageUi(page, index + 1, isSelected = index < 2)
    },
    estimatedBytes = 2_400_000,
    saveRequest = SaveRequest.Folder,
)
