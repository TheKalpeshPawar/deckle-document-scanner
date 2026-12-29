package com.thekalpeshpawar.documentscanner.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppButton
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppDialog
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppIconButton
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppSnackbarHost
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppTopBar
import com.thekalpeshpawar.documentscanner.core.designsystem.component.ButtonStyle
import com.thekalpeshpawar.documentscanner.core.designsystem.component.Callout
import com.thekalpeshpawar.documentscanner.core.designsystem.component.CalloutKind
import com.thekalpeshpawar.documentscanner.core.designsystem.component.MessageState
import com.thekalpeshpawar.documentscanner.core.designsystem.component.OverlayLabel
import com.thekalpeshpawar.documentscanner.core.designsystem.component.RowDivider
import com.thekalpeshpawar.documentscanner.core.designsystem.component.SkeletonBlock
import com.thekalpeshpawar.documentscanner.core.designsystem.component.ThumbnailSizes
import com.thekalpeshpawar.documentscanner.core.designsystem.icon.AppIcons
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSpacing
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.DocumentScannerTheme
import com.thekalpeshpawar.documentscanner.core.model.document.DraftState
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.ocr.OcrState
import com.thekalpeshpawar.documentscanner.core.model.sync.Badge
import com.thekalpeshpawar.documentscanner.core.ui.LocationIcons
import com.thekalpeshpawar.documentscanner.core.ui.ObserveAsEvents
import com.thekalpeshpawar.documentscanner.core.ui.RenameDialog
import com.thekalpeshpawar.documentscanner.core.ui.label
import com.thekalpeshpawar.documentscanner.core.ui.toGroupedString
import com.thekalpeshpawar.documentscanner.feature.editor.resources.Res
import com.thekalpeshpawar.documentscanner.feature.editor.resources.delete_document
import com.thekalpeshpawar.documentscanner.feature.editor.resources.delete_document_body
import com.thekalpeshpawar.documentscanner.feature.editor.resources.delete_document_title
import com.thekalpeshpawar.documentscanner.feature.editor.resources.delete_drive_note
import com.thekalpeshpawar.documentscanner.feature.editor.resources.delete_only_page_title
import com.thekalpeshpawar.documentscanner.feature.editor.resources.discard
import com.thekalpeshpawar.documentscanner.feature.editor.resources.discard_changes_body
import com.thekalpeshpawar.documentscanner.feature.editor.resources.discard_changes_title
import com.thekalpeshpawar.documentscanner.feature.editor.resources.discard_draft_title
import com.thekalpeshpawar.documentscanner.feature.editor.resources.document_menu
import com.thekalpeshpawar.documentscanner.feature.editor.resources.done
import com.thekalpeshpawar.documentscanner.feature.editor.resources.draft
import com.thekalpeshpawar.documentscanner.feature.editor.resources.export
import com.thekalpeshpawar.documentscanner.feature.editor.resources.filter_applied
import com.thekalpeshpawar.documentscanner.feature.editor.resources.from_other_device
import com.thekalpeshpawar.documentscanner.feature.editor.resources.go_back
import com.thekalpeshpawar.documentscanner.feature.editor.resources.images_missing_body
import com.thekalpeshpawar.documentscanner.feature.editor.resources.images_missing_title
import com.thekalpeshpawar.documentscanner.feature.editor.resources.keep_document
import com.thekalpeshpawar.documentscanner.feature.editor.resources.keep_draft
import com.thekalpeshpawar.documentscanner.feature.editor.resources.keep_page
import com.thekalpeshpawar.documentscanner.feature.editor.resources.page_deleted
import com.thekalpeshpawar.documentscanner.feature.editor.resources.page_position
import com.thekalpeshpawar.documentscanner.feature.editor.resources.rename
import com.thekalpeshpawar.documentscanner.feature.editor.resources.sync_done
import com.thekalpeshpawar.documentscanner.feature.editor.resources.sync_failed
import com.thekalpeshpawar.documentscanner.feature.editor.resources.sync_turn_off
import com.thekalpeshpawar.documentscanner.feature.editor.resources.sync_turn_on
import com.thekalpeshpawar.documentscanner.feature.editor.resources.sync_uploading
import com.thekalpeshpawar.documentscanner.feature.editor.resources.sync_waiting
import com.thekalpeshpawar.documentscanner.feature.editor.resources.text_done
import com.thekalpeshpawar.documentscanner.feature.editor.resources.text_failed_body
import com.thekalpeshpawar.documentscanner.feature.editor.resources.text_failed_title
import com.thekalpeshpawar.documentscanner.feature.editor.resources.text_none
import com.thekalpeshpawar.documentscanner.feature.editor.resources.text_running
import com.thekalpeshpawar.documentscanner.feature.editor.resources.try_again
import com.thekalpeshpawar.documentscanner.feature.editor.resources.undo
import kotlin.time.Instant
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Window width from which the pages and tools are shown beside the page. */
private val WIDE_LAYOUT = 840.dp

/** Longest edge of a thumbnail in pixels. */
private const val THUMBNAIL_MAX_EDGE = 256

/** Connects the document editor to its ViewModel. */
@Composable
fun EditorRoot(
    onClose: () -> Unit,
    onCrop: (PageId, Int) -> Unit,
    onAddPages: (DocumentId) -> Unit,
    onExport: (DocumentId) -> Unit,
    viewModel: EditorViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            EditorEvent.Closed -> onClose()
            is EditorEvent.OpenCrop -> onCrop(event.page, event.number)
            is EditorEvent.OpenScan -> onAddPages(event.document)
            is EditorEvent.OpenExport -> onExport(event.document)
        }
    }
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        onBackCompleted = { viewModel.onAction(EditorAction.OnCloseClick) },
    )
    EditorScreen(state, viewModel::onAction, viewModel::preview)
}

/** The pages of one document with the tools to change them. [preview] loads a page with a longest edge in pixels. */
@Composable
fun EditorScreen(state: EditorState, onAction: (EditorAction) -> Unit, preview: suspend (Page, Int) -> ImageBitmap?) {
    val snackbar = remember { SnackbarHostState() }
    val focus = remember { FocusRequester() }
    val thumbnail: suspend (Page) -> ImageBitmap? = remember(preview) { { page -> preview(page, THUMBNAIL_MAX_EDGE) } }
    EditorMessageEffect(state.message, snackbar, onAction)
    EditorDialogs(state, onAction)
    LaunchedEffect(Unit) { focus.requestFocus() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .onKeyEvent { event ->
                val step = when (event.key) {
                    Key.DirectionLeft -> -1
                    Key.DirectionRight -> 1
                    else -> return@onKeyEvent false
                }
                val page = state.pages.getOrNull(state.currentIndex + step)
                if (event.type == KeyEventType.KeyDown && page != null) onAction(EditorAction.OnPageShown(page.id))
                page != null
            }
            .focusRequester(focus)
            .focusable(),
    ) {
        EditorTopBar(state, onAction)
        if (state.draft != DraftState.NONE) DraftBar(onAction)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
        ) {
            val current = state.current
            when {
                current == null -> SkeletonBlock(Modifier.fillMaxSize())
                state.isMissing -> MissingDocument(onAction)
                maxWidth >= WIDE_LAYOUT -> Row {
                    PageStrip(
                        state = state,
                        orientation = Orientation.Vertical,
                        size = ThumbnailSizes.large,
                        thumbnail = thumbnail,
                        onAction = onAction,
                        modifier = Modifier.width(112.dp).fillMaxHeight().background(AppTheme.colors.surface),
                    )
                    PagePane(state, current, snackbar, onAction, preview, Modifier.weight(1f).fillMaxHeight())
                    ToolPanel(current, thumbnail, onAction)
                }
                else -> Column {
                    PagePane(state, current, snackbar, onAction, preview, Modifier.weight(1f).fillMaxWidth())
                    RowDivider()
                    PageStrip(
                        state = state,
                        orientation = Orientation.Horizontal,
                        size = ThumbnailSizes.strip,
                        thumbnail = thumbnail,
                        onAction = onAction,
                        modifier = Modifier.fillMaxWidth().background(AppTheme.colors.surface),
                    )
                    ToolStrip(current, state.isFilterOpen, thumbnail, onAction)
                }
            }
        }
    }
}

@Composable
private fun EditorTopBar(state: EditorState, onAction: (EditorAction) -> Unit) {
    var isMenuOpen by remember { mutableStateOf(false) }
    fun choose(action: EditorAction) {
        isMenuOpen = false
        onAction(action)
    }
    AppTopBar(
        title = state.name,
        navigationIcon = {
            AppIconButton(AppIcons.ArrowLeft, stringResource(Res.string.go_back), onClick = { onAction(EditorAction.OnCloseClick) })
        },
        subtitle = {
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                LocationIcons(state.badges)
                state.sync?.label?.let { Text(stringResource(it), color = AppTheme.colors.onSurfaceVariant, style = AppTheme.typography.dataSmall) }
            }
        },
        actions = {
            if (!state.isMissing) {
                AppButton(
                    text = stringResource(Res.string.export),
                    onClick = { onAction(EditorAction.OnExportClick) },
                    style = if (state.draft == DraftState.NONE) ButtonStyle.PRIMARY else ButtonStyle.OUTLINE,
                )
            }
            Box {
                AppIconButton(AppIcons.EllipsisVertical, stringResource(Res.string.document_menu), onClick = { isMenuOpen = true })
                DropdownMenu(expanded = isMenuOpen, onDismissRequest = { isMenuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(Res.string.rename), style = AppTheme.typography.body) },
                        onClick = { choose(EditorAction.OnNameClick) },
                    )
                    state.sync?.let { sync ->
                        DropdownMenuItem(
                            text = {
                                val label = if (sync == EditorSync.OFF) Res.string.sync_turn_on else Res.string.sync_turn_off
                                Text(stringResource(label), style = AppTheme.typography.body)
                            },
                            onClick = { choose(EditorAction.OnSyncClick) },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(Res.string.delete_document), style = AppTheme.typography.body) },
                        onClick = { choose(EditorAction.OnDeleteDocumentClick) },
                    )
                }
            }
        },
    )
}

/** Tells that the document is a draft, with the two ways to end it. */
@Composable
private fun DraftBar(onAction: (EditorAction) -> Unit) {
    Column(modifier = Modifier.background(AppTheme.colors.surface)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(start = AppSpacing.lg, top = AppSpacing.xs, end = AppSpacing.sm, bottom = AppSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(AppIcons.Pencil, contentDescription = null, modifier = Modifier.size(16.dp), tint = AppTheme.colors.onSurfaceVariant)
            Text(
                text = stringResource(Res.string.draft),
                modifier = Modifier.weight(1f),
                color = AppTheme.colors.onSurfaceVariant,
                style = AppTheme.typography.body,
            )
            AppButton(stringResource(Res.string.discard), onClick = { onAction(EditorAction.OnDiscardClick) }, style = ButtonStyle.DANGER_TEXT)
            AppButton(stringResource(Res.string.done), onClick = { onAction(EditorAction.OnDoneClick) })
        }
        RowDivider()
    }
}

/** The shown page with its position and messages. */
@Composable
private fun PagePane(
    state: EditorState,
    current: EditorPageUi,
    snackbar: SnackbarHostState,
    onAction: (EditorAction) -> Unit,
    preview: suspend (Page, Int) -> ImageBitmap?,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        if (current.page.ocr == OcrState.Failed) {
            Callout(
                kind = CalloutKind.WARNING,
                title = stringResource(Res.string.text_failed_title),
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(start = AppSpacing.md, top = AppSpacing.md, end = AppSpacing.md)
                    .widthIn(max = 560.dp),
                body = stringResource(Res.string.text_failed_body),
                actionLabel = stringResource(Res.string.try_again),
                onAction = { onAction(EditorAction.OnRecognizeAgainClick) },
            )
        }
        Box(modifier = Modifier.weight(1f)) {
            PageViewer(
                pages = state.pages,
                currentIndex = state.currentIndex,
                preview = preview,
                onPageShown = { onAction(EditorAction.OnPageShown(it)) },
                onUnreadable = { onAction(EditorAction.OnPageUnreadable) },
                modifier = Modifier.fillMaxSize(),
            )
            Row(
                modifier = Modifier.align(Alignment.BottomCenter).padding(AppSpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                OverlayLabel(
                    text = stringResource(Res.string.page_position, current.number.toGroupedString(), state.pages.size.toGroupedString()),
                    mono = true,
                )
                OverlayLabel(stringResource(current.page.ocr.label), mono = true)
                if (current.page.isReceived) OverlayLabel(stringResource(Res.string.from_other_device), mono = true)
            }
            AppSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/** Text for the state of the sync, or null when it is off. */
private val EditorSync.label: StringResource?
    get() = when (this) {
        EditorSync.OFF -> null
        EditorSync.WAITING -> Res.string.sync_waiting
        EditorSync.UPLOADING -> Res.string.sync_uploading
        EditorSync.FAILED -> Res.string.sync_failed
        EditorSync.UP_TO_DATE -> Res.string.sync_done
    }

private val OcrState.label: StringResource
    get() = when (this) {
        OcrState.Pending, OcrState.Running -> Res.string.text_running
        is OcrState.Done -> if (text.isEmpty()) Res.string.text_none else Res.string.text_done
        OcrState.Failed -> Res.string.text_none
    }

@Composable
private fun MissingDocument(onAction: (EditorAction) -> Unit) {
    MessageState(
        title = stringResource(Res.string.images_missing_title),
        body = stringResource(Res.string.images_missing_body),
        modifier = Modifier.fillMaxSize(),
        action = {
            AppButton(
                text = stringResource(Res.string.delete_document),
                onClick = { onAction(EditorAction.OnDeleteDocumentClick) },
                style = ButtonStyle.OUTLINE,
            )
        },
    )
}

/** Shows [message] in [snackbar] and reports how it ended. */
@Composable
private fun EditorMessageEffect(message: EditorMessage?, snackbar: SnackbarHostState, onAction: (EditorAction) -> Unit) {
    LaunchedEffect(message) {
        val text = when (message) {
            null -> return@LaunchedEffect
            is EditorMessage.Info -> message.text.resolve()
            is EditorMessage.PageDeleted -> getString(Res.string.page_deleted, message.number)
            is EditorMessage.FilterApplied -> getPluralString(
                Res.plurals.filter_applied, message.pageCount, getString(message.filter.label), message.pageCount.toGroupedString(),
            )
        }
        val undo = if (message is EditorMessage.Info) null else getString(Res.string.undo)
        val result = snackbar.showSnackbar(text, actionLabel = undo, duration = SnackbarDuration.Long)
        onAction(if (result == SnackbarResult.ActionPerformed) EditorAction.OnUndoClick(message) else EditorAction.OnMessageGone(message))
    }
}

@Composable
private fun EditorDialogs(state: EditorState, onAction: (EditorAction) -> Unit) {
    when (val dialog = state.dialog) {
        null -> Unit
        is EditorDialog.Rename -> RenameDialog(
            currentName = state.name,
            error = dialog.error?.asString(),
            onEdit = { onAction(EditorAction.OnNameEdit) },
            onConfirm = { onAction(EditorAction.OnNameConfirm(it)) },
            onDismiss = { onAction(EditorAction.OnDialogDismiss) },
        )
        EditorDialog.DeleteOnlyPage -> DeleteDialog(
            title = stringResource(Res.string.delete_only_page_title),
            body = deleteText(state),
            dismissLabel = stringResource(Res.string.keep_page),
            onAction = onAction,
        )
        EditorDialog.DeleteDocument -> DeleteDialog(
            title = stringResource(Res.string.delete_document_title),
            body = deleteText(state),
            dismissLabel = stringResource(Res.string.keep_document),
            onAction = onAction,
        )
        EditorDialog.Discard -> {
            val isNew = state.draft == DraftState.NEW
            AppDialog(
                title = stringResource(if (isNew) Res.string.discard_draft_title else Res.string.discard_changes_title),
                body = stringResource(if (isNew) Res.string.delete_document_body else Res.string.discard_changes_body),
                confirmLabel = stringResource(Res.string.discard),
                onConfirm = { onAction(EditorAction.OnDiscardConfirm) },
                dismissLabel = stringResource(Res.string.keep_draft),
                onDismiss = { onAction(EditorAction.OnDialogDismiss) },
                isDestructive = true,
            )
        }
    }
}

/** Tells what is deleted together with the document. */
@Composable
private fun deleteText(state: EditorState): String =
    stringResource(Res.string.delete_document_body) +
        if (Badge.CLOUD in state.badges) " " + stringResource(Res.string.delete_drive_note) else ""

@Composable
private fun DeleteDialog(title: String, body: String, dismissLabel: String, onAction: (EditorAction) -> Unit) {
    AppDialog(
        title = title,
        body = body,
        confirmLabel = stringResource(Res.string.delete_document),
        onConfirm = { onAction(EditorAction.OnDeleteDocumentConfirm) },
        dismissLabel = dismissLabel,
        onDismiss = { onAction(EditorAction.OnDialogDismiss) },
        isDestructive = true,
    )
}

@Preview(name = "Phone", widthDp = 400, heightDp = 800)
@Composable
private fun PhonePreview() = SampleEditor(sampleState())

@Preview(name = "Draft", widthDp = 400, heightDp = 800)
@Composable
private fun DraftPreview() = SampleEditor(sampleState().copy(draft = DraftState.EDITED))

@Preview(name = "Filters, dark", widthDp = 400, heightDp = 800)
@Composable
private fun FilterPreview() = SampleEditor(sampleState().copy(isFilterOpen = true), darkTheme = true)

@Preview(name = "Wide", widthDp = 1200, heightDp = 800)
@Composable
private fun WidePreview() = SampleEditor(sampleState())

@Preview(name = "Images missing", widthDp = 400, heightDp = 800)
@Composable
private fun MissingPreview() = SampleEditor(sampleState().copy(isMissing = true))

@Composable
private fun SampleEditor(state: EditorState, darkTheme: Boolean = false) {
    DocumentScannerTheme(darkTheme = darkTheme) {
        Surface(color = AppTheme.colors.background) { EditorScreen(state, onAction = {}, preview = { _, _ -> null }) }
    }
}

private fun sampleState() = EditorState(
    name = "Electricity bill March",
    badges = setOf(Badge.LOCAL, Badge.CLOUD),
    pages = List(4) { index ->
        val id = PageId("$index")
        EditorPageUi(Page.captured(id, DocumentId("bill"), index, ImageRef("$index.jpg"), CropQuad.FULL, Instant.fromEpochSeconds(0)), index + 1)
    },
    currentIndex = 1,
)
