package com.thekalpeshpawar.documentscanner.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppButton
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppDialog
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppFloatingButton
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppIconButton
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppSnackbarHost
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppTopBar
import com.thekalpeshpawar.documentscanner.core.designsystem.component.ButtonStyle
import com.thekalpeshpawar.documentscanner.core.designsystem.component.Callout
import com.thekalpeshpawar.documentscanner.core.designsystem.component.CalloutKind
import com.thekalpeshpawar.documentscanner.core.designsystem.component.MessageState
import com.thekalpeshpawar.documentscanner.core.designsystem.component.RowDivider
import com.thekalpeshpawar.documentscanner.core.designsystem.component.ScanPageArt
import com.thekalpeshpawar.documentscanner.core.designsystem.component.SearchFieldButton
import com.thekalpeshpawar.documentscanner.core.designsystem.component.SkeletonBlock
import com.thekalpeshpawar.documentscanner.core.designsystem.component.SortButton
import com.thekalpeshpawar.documentscanner.core.designsystem.component.ThumbnailSizes
import com.thekalpeshpawar.documentscanner.core.designsystem.component.onSecondaryClick
import com.thekalpeshpawar.documentscanner.core.designsystem.icon.AppIcons
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSpacing
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.DocumentScannerTheme
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.geometry.CropQuad
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.ImageRef
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.settings.DocumentSortOrder
import com.thekalpeshpawar.documentscanner.core.model.sync.Badge
import com.thekalpeshpawar.documentscanner.core.model.sync.CloudEntry
import com.thekalpeshpawar.documentscanner.core.ui.DocumentRow
import com.thekalpeshpawar.documentscanner.core.ui.ObserveAsEvents
import com.thekalpeshpawar.documentscanner.core.ui.PagePreviewImage
import com.thekalpeshpawar.documentscanner.core.ui.RenameDialog
import com.thekalpeshpawar.documentscanner.core.ui.toGroupedString
import com.thekalpeshpawar.documentscanner.feature.library.resources.Res
import com.thekalpeshpawar.documentscanner.feature.library.resources.app_name
import com.thekalpeshpawar.documentscanner.feature.library.resources.cancel_selection
import com.thekalpeshpawar.documentscanner.feature.library.resources.choose_version
import com.thekalpeshpawar.documentscanner.feature.library.resources.delete
import com.thekalpeshpawar.documentscanner.feature.library.resources.delete_body
import com.thekalpeshpawar.documentscanner.feature.library.resources.delete_document
import com.thekalpeshpawar.documentscanner.feature.library.resources.delete_documents
import com.thekalpeshpawar.documentscanner.feature.library.resources.delete_drive_note
import com.thekalpeshpawar.documentscanner.feature.library.resources.delete_several_body
import com.thekalpeshpawar.documentscanner.feature.library.resources.delete_several_title
import com.thekalpeshpawar.documentscanner.feature.library.resources.delete_title
import com.thekalpeshpawar.documentscanner.feature.library.resources.document_count
import com.thekalpeshpawar.documentscanner.feature.library.resources.downloading
import com.thekalpeshpawar.documentscanner.feature.library.resources.drafts
import com.thekalpeshpawar.documentscanner.feature.library.resources.empty_body
import com.thekalpeshpawar.documentscanner.feature.library.resources.empty_title
import com.thekalpeshpawar.documentscanner.feature.library.resources.export
import com.thekalpeshpawar.documentscanner.feature.library.resources.keep_document
import com.thekalpeshpawar.documentscanner.feature.library.resources.keep_documents
import com.thekalpeshpawar.documentscanner.feature.library.resources.not_uploaded
import com.thekalpeshpawar.documentscanner.feature.library.resources.on_google_drive
import com.thekalpeshpawar.documentscanner.feature.library.resources.recognizing_text
import com.thekalpeshpawar.documentscanner.feature.library.resources.refresh
import com.thekalpeshpawar.documentscanner.feature.library.resources.rename
import com.thekalpeshpawar.documentscanner.feature.library.resources.retry
import com.thekalpeshpawar.documentscanner.feature.library.resources.scan
import com.thekalpeshpawar.documentscanner.feature.library.resources.search_hint
import com.thekalpeshpawar.documentscanner.feature.library.resources.select
import com.thekalpeshpawar.documentscanner.feature.library.resources.selected_count
import com.thekalpeshpawar.documentscanner.feature.library.resources.settings
import com.thekalpeshpawar.documentscanner.feature.library.resources.sort_last_modified
import com.thekalpeshpawar.documentscanner.feature.library.resources.sort_name
import com.thekalpeshpawar.documentscanner.feature.library.resources.sync_all
import com.thekalpeshpawar.documentscanner.feature.library.resources.sync_turn_off
import com.thekalpeshpawar.documentscanner.feature.library.resources.sync_turn_on
import com.thekalpeshpawar.documentscanner.feature.library.resources.unsynced
import com.thekalpeshpawar.documentscanner.feature.library.resources.uploading
import com.thekalpeshpawar.documentscanner.feature.library.resources.waiting_for_upload
import kotlin.time.Instant
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Window width from which the list has two columns and the Scan button is in the top bar. */
private val WIDE_LAYOUT = 840.dp

/** Time in milliseconds before placeholders are shown for a list that is still loading. */
private const val PLACEHOLDER_DELAY = 300L

private val DocumentSortOrder.label: StringResource
    get() = when (this) {
        DocumentSortOrder.LAST_MODIFIED_DESC -> Res.string.sort_last_modified
        DocumentSortOrder.NAME_ASC -> Res.string.sort_name
    }

/** Connects the library to its ViewModel. */
@Composable
fun LibraryRoot(
    onScan: () -> Unit,
    onOpen: (DocumentId) -> Unit,
    onExport: (DocumentId) -> Unit,
    onSettings: () -> Unit,
    onSearch: () -> Unit,
    viewModel: LibraryViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is LibraryEvent.Downloaded -> onOpen(event.id)
        }
    }
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = state.isSelecting,
        onBackCompleted = { viewModel.onAction(LibraryAction.OnClearSelection) },
    )
    LibraryScreen(state, viewModel::onAction, onScan, onOpen, onExport, onSettings, onSearch, viewModel::thumbnail)
}

/** The list of all documents. [thumbnail] loads a small copy of a page. */
@Composable
fun LibraryScreen(
    state: LibraryState,
    onAction: (LibraryAction) -> Unit,
    onScan: () -> Unit,
    onOpen: (DocumentId) -> Unit,
    onExport: (DocumentId) -> Unit,
    onSettings: () -> Unit,
    onSearch: () -> Unit,
    thumbnail: suspend (Page) -> ImageBitmap?,
) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        val label = message.retry?.let { getString(Res.string.retry) }
        val result = snackbar.showSnackbar(message.text.resolve(), actionLabel = label, duration = SnackbarDuration.Long)
        onAction(LibraryAction.OnMessageGone)
        if (result == SnackbarResult.ActionPerformed) message.retry?.let { onAction(LibraryAction.OnDownloadClick(it)) }
    }
    LibraryDialogs(state.dialog, onAction)
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= WIDE_LAYOUT
        val documents = state.documents
        Column {
            if (state.isSelecting) {
                SelectionBar(state.selected, canSync = state.cloud != null, onAction, onExport)
            } else {
                AppTopBar(
                    title = stringResource(Res.string.app_name),
                    actions = {
                        if (isWide && !(documents.isNullOrEmpty() && state.cloud?.entries.isNullOrEmpty())) {
                            AppButton(stringResource(Res.string.scan), onScan, style = ButtonStyle.SIGNAL, icon = AppIcons.ScanLine)
                        }
                        AppIconButton(AppIcons.Settings, stringResource(Res.string.settings), onClick = onSettings)
                    },
                )
            }
            Box(modifier = Modifier.weight(1f).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
                when {
                    documents == null -> LoadingList()
                    documents.isEmpty() && state.cloud?.entries.isNullOrEmpty() -> EmptyLibrary(onScan)
                    else -> DocumentList(documents, state, isWide, onAction, onOpen, onExport, onSearch, thumbnail)
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
                    horizontalAlignment = Alignment.End,
                ) {
                    if (!isWide && !state.isSelecting && !(documents.isNullOrEmpty() && state.cloud?.entries.isNullOrEmpty())) {
                        AppFloatingButton(stringResource(Res.string.scan), AppIcons.ScanLine, onScan, Modifier.padding(AppSpacing.lg))
                    }
                    AppSnackbarHost(snackbar)
                }
            }
        }
    }
}

/** Top bar with the actions for the [selected] documents. */
@Composable
private fun SelectionBar(
    selected: List<LibraryDocumentUi>,
    canSync: Boolean,
    onAction: (LibraryAction) -> Unit,
    onExport: (DocumentId) -> Unit,
) {
    AppTopBar(
        title = stringResource(Res.string.selected_count, selected.size.toGroupedString()),
        navigationIcon = {
            AppIconButton(AppIcons.X, stringResource(Res.string.cancel_selection), onClick = { onAction(LibraryAction.OnClearSelection) })
        },
        actions = {
            selected.singleOrNull()?.let { document ->
                AppIconButton(AppIcons.Pencil, stringResource(Res.string.rename), onClick = { onAction(LibraryAction.OnRenameClick(document)) })
                AppIconButton(
                    icon = AppIcons.Upload,
                    contentDescription = stringResource(Res.string.export),
                    onClick = {
                        onAction(LibraryAction.OnClearSelection)
                        onExport(document.id)
                    },
                )
            }
            if (canSync) {
                val isOn = selected.any { !it.isSyncOn }
                AppIconButton(
                    icon = if (isOn) AppIcons.CloudUpload else AppIcons.CloudOff,
                    contentDescription = stringResource(if (isOn) Res.string.sync_turn_on else Res.string.sync_turn_off),
                    onClick = { onAction(LibraryAction.OnSyncChange(selected, isOn)) },
                )
            }
            AppIconButton(AppIcons.Trash2, stringResource(Res.string.delete), onClick = { onAction(LibraryAction.OnDeleteClick(selected)) })
        },
    )
}

@Composable
private fun DocumentList(
    documents: List<LibraryDocumentUi>,
    state: LibraryState,
    isWide: Boolean,
    onAction: (LibraryAction) -> Unit,
    onOpen: (DocumentId) -> Unit,
    onExport: (DocumentId) -> Unit,
    onSearch: () -> Unit,
    thumbnail: suspend (Page) -> ImageBitmap?,
) {
    val list = rememberLazyGridState()
    val (drafts, finished) = documents.partition { it.isDraft }
    val item: @Composable LazyGridItemScope.(LibraryDocumentUi) -> Unit = { document ->
        Column(modifier = Modifier.animateItem()) {
            DocumentItem(document, state.isSelecting, canSync = state.cloud != null, onAction, onOpen, onExport, thumbnail)
            RowDivider()
        }
    }
    LaunchedEffect(state.sortOrder) { list.scrollToItem(0) }
    val bottom = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
    LazyVerticalGrid(
        columns = GridCells.Fixed(if (isWide) 2 else 1),
        modifier = Modifier.fillMaxSize().windowInsetsPadding(bottom),
        state = list,
        contentPadding = PaddingValues(bottom = if (isWide) AppSpacing.lg else 88.dp),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.lg),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                if (!state.isSelecting) {
                    SearchFieldButton(
                        text = stringResource(Res.string.search_hint),
                        onClick = onSearch,
                        modifier = Modifier.padding(start = AppSpacing.lg, top = AppSpacing.lg, end = AppSpacing.lg),
                    )
                }
                state.cloud?.unsynced?.takeIf { it > 0 }?.let { count -> SyncAllCallout(count, onAction) }
                if (drafts.isNotEmpty()) DraftsTitle()
            }
        }
        items(drafts, key = { it.id.value }) { item(it) }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                val count = finished.size + state.cloud?.entries.orEmpty().size
                if (count > 0 || state.cloud != null) ListHeader(state.sortOrder, count, state.cloud, onAction)
                if (state.pagesToRecognize > 0) RecognitionLine(state.pagesToRecognize)
            }
        }
        items(finished, key = { it.id.value }) { item(it) }
        if (!state.isSelecting) {
            items(state.cloud?.entries.orEmpty(), key = { it.fileId.value }) { entry ->
                Column(modifier = Modifier.animateItem()) {
                    CloudItem(entry, isDownloading = entry.fileId in state.cloud?.downloading.orEmpty(), onAction)
                    RowDivider()
                }
            }
        }
    }
}

/** Title above the documents that are not finished. */
@Composable
private fun DraftsTitle() {
    Text(
        text = stringResource(Res.string.drafts),
        modifier = Modifier.padding(start = AppSpacing.lg, top = AppSpacing.lg, end = AppSpacing.lg, bottom = AppSpacing.sm).semantics { heading() },
        color = AppTheme.colors.onSurface,
        style = AppTheme.typography.titleSmall,
    )
}

/** Tells that the text of [pageCount] pages cannot be found yet. */
@Composable
private fun RecognitionLine(pageCount: Int) {
    Text(
        text = pluralStringResource(Res.plurals.recognizing_text, pageCount, pageCount.toGroupedString()),
        modifier = Modifier.padding(start = AppSpacing.lg, end = AppSpacing.lg, bottom = AppSpacing.md),
        color = AppTheme.colors.onSurfaceVariant,
        style = AppTheme.typography.bodySmall,
    )
}

/** Offers to sync the [count] documents that have no copy on Drive. */
@Composable
private fun SyncAllCallout(count: Int, onAction: (LibraryAction) -> Unit) {
    Callout(
        kind = CalloutKind.INFO,
        title = pluralStringResource(Res.plurals.unsynced, count, count.toGroupedString()),
        modifier = Modifier.padding(start = AppSpacing.lg, top = AppSpacing.md, end = AppSpacing.lg),
        icon = AppIcons.CloudOff,
        actionLabel = stringResource(Res.string.sync_all),
        onAction = { onAction(LibraryAction.OnSyncAllClick) },
    )
}

/** A document that is only on Drive; a click downloads and opens it. */
@Composable
private fun CloudItem(entry: CloudEntry, isDownloading: Boolean, onAction: (LibraryAction) -> Unit) {
    DocumentRow(
        name = entry.name.value,
        pageCount = entry.pageCount,
        date = stringResource(if (isDownloading) Res.string.downloading else Res.string.on_google_drive),
        badges = entry.badges,
        onClick = { if (!isDownloading) onAction(LibraryAction.OnDownloadClick(entry.fileId)) },
        isDownloading = isDownloading,
    ) {
        Icon(AppIcons.Cloud, contentDescription = null, tint = AppTheme.colors.outline)
    }
}

private val SyncNote.label: StringResource
    get() = when (this) {
        SyncNote.WAITING -> Res.string.waiting_for_upload
        SyncNote.UPLOADING -> Res.string.uploading
        SyncNote.FAILED -> Res.string.not_uploaded
        SyncNote.CONFLICT -> Res.string.choose_version
    }

/** The sort menu, the number of documents and, with [cloud], the button that refreshes it. */
@Composable
private fun ListHeader(sortOrder: DocumentSortOrder, count: Int, cloud: LibraryCloud?, onAction: (LibraryAction) -> Unit) {
    var isMenuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            SortButton(stringResource(sortOrder.label), onClick = { isMenuOpen = true })
            DropdownMenu(expanded = isMenuOpen, onDismissRequest = { isMenuOpen = false }) {
                DocumentSortOrder.entries.forEach { order ->
                    MenuItem(order.label) {
                        isMenuOpen = false
                        onAction(LibraryAction.OnSortClick(order))
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = pluralStringResource(Res.plurals.document_count, count, count.toGroupedString()),
                color = AppTheme.colors.onSurfaceVariant,
                style = AppTheme.typography.data,
            )
            if (cloud != null) {
                AppIconButton(
                    icon = AppIcons.RefreshCw,
                    contentDescription = stringResource(Res.string.refresh),
                    onClick = { onAction(LibraryAction.OnRefreshClick) },
                    enabled = !cloud.isSyncing,
                )
            }
        }
    }
}

/** A row that is opened by a click, selected by a long press, and has a menu for the right mouse button. */
@Composable
private fun DocumentItem(
    document: LibraryDocumentUi,
    isSelecting: Boolean,
    canSync: Boolean,
    onAction: (LibraryAction) -> Unit,
    onOpen: (DocumentId) -> Unit,
    onExport: (DocumentId) -> Unit,
    thumbnail: suspend (Page) -> ImageBitmap?,
) {
    var isMenuOpen by remember { mutableStateOf(false) }
    val toggle = { onAction(LibraryAction.OnToggleSelection(document.id)) }
    fun choose(action: () -> Unit) {
        isMenuOpen = false
        action()
    }
    Box {
        DocumentRow(
            name = document.name,
            pageCount = document.pageCount,
            date = document.syncNote?.let { stringResource(it.label) } ?: document.date.asString(),
            badges = document.badges,
            onClick = { if (isSelecting) toggle() else onOpen(document.id) },
            modifier = Modifier.onSecondaryClick { isMenuOpen = true },
            selected = document.isSelected,
            isDraft = document.isDraft,
            onLongClick = toggle,
        ) {
            PagePreviewImage(document.firstPage, thumbnail)
        }
        Box(modifier = Modifier.align(Alignment.BottomCenter)) {
            DropdownMenu(expanded = isMenuOpen, onDismissRequest = { isMenuOpen = false }) {
                MenuItem(Res.string.select) { choose(toggle) }
                MenuItem(Res.string.rename) { choose { onAction(LibraryAction.OnRenameClick(document)) } }
                MenuItem(Res.string.export) { choose { onExport(document.id) } }
                if (canSync) {
                    MenuItem(if (document.isSyncOn) Res.string.sync_turn_off else Res.string.sync_turn_on) {
                        choose { onAction(LibraryAction.OnSyncChange(listOf(document), !document.isSyncOn)) }
                    }
                }
                MenuItem(Res.string.delete) { choose { onAction(LibraryAction.OnDeleteClick(listOf(document))) } }
            }
        }
    }
}

@Composable
private fun MenuItem(label: StringResource, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(stringResource(label), style = AppTheme.typography.body) }, onClick = onClick)
}

@Composable
private fun EmptyLibrary(onScan: () -> Unit) {
    MessageState(
        title = stringResource(Res.string.empty_title),
        body = stringResource(Res.string.empty_body),
        modifier = Modifier.fillMaxSize(),
        art = { ScanPageArt() },
        action = { AppButton(stringResource(Res.string.scan), onScan, style = ButtonStyle.SIGNAL, icon = AppIcons.ScanLine) },
    )
}

/** Placeholders for the rows, once loading takes noticeably long. */
@Composable
private fun LoadingList() {
    var isVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(PLACEHOLDER_DELAY)
        isVisible = true
    }
    if (!isVisible) return
    Column(modifier = Modifier.padding(AppSpacing.lg), verticalArrangement = Arrangement.spacedBy(AppSpacing.xxl)) {
        repeat(5) {
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.md), verticalAlignment = Alignment.CenterVertically) {
                SkeletonBlock(Modifier.size(ThumbnailSizes.row))
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    SkeletonBlock(Modifier.fillMaxWidth(0.7f).height(16.dp))
                    SkeletonBlock(Modifier.fillMaxWidth(0.4f).height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun LibraryDialogs(dialog: LibraryDialog?, onAction: (LibraryAction) -> Unit) {
    when (dialog) {
        null -> Unit
        is LibraryDialog.Rename -> RenameDialog(
            currentName = dialog.name,
            error = dialog.error?.asString(),
            onEdit = { onAction(LibraryAction.OnNameEdit) },
            onConfirm = { onAction(LibraryAction.OnNameConfirm(it)) },
            onDismiss = { onAction(LibraryAction.OnDialogDismiss) },
        )
        is LibraryDialog.Delete -> {
            val only = dialog.documents.singleOrNull()
            val onDrive = dialog.documents.count { Badge.CLOUD in it.badges }
            AppDialog(
                title = if (only != null) {
                    stringResource(Res.string.delete_title, only.name)
                } else {
                    stringResource(Res.string.delete_several_title, dialog.documents.size.toGroupedString())
                },
                body = if (only != null) {
                    stringResource(Res.string.delete_body)
                } else {
                    stringResource(Res.string.delete_several_body)
                } + if (onDrive > 0) " " + pluralStringResource(Res.plurals.delete_drive_note, onDrive) else "",
                confirmLabel = stringResource(if (only != null) Res.string.delete_document else Res.string.delete_documents),
                onConfirm = { onAction(LibraryAction.OnDeleteConfirm) },
                dismissLabel = stringResource(if (only != null) Res.string.keep_document else Res.string.keep_documents),
                onDismiss = { onAction(LibraryAction.OnDialogDismiss) },
                isDestructive = true,
            )
        }
    }
}

@Preview(name = "Documents", widthDp = 400, heightDp = 800)
@Composable
private fun DocumentsPreview() = SampleLibrary(LibraryState(sampleDocuments()))

@Preview(name = "Drafts", widthDp = 400, heightDp = 800)
@Composable
private fun DraftsPreview() = SampleLibrary(LibraryState(sampleDocuments().mapIndexed { index, it -> it.copy(isDraft = index == 1) }))

@Preview(name = "Selection, dark", widthDp = 400, heightDp = 800)
@Composable
private fun SelectionPreview() =
    SampleLibrary(LibraryState(sampleDocuments().mapIndexed { index, it -> it.copy(isSelected = index < 2) }), darkTheme = true)

@Preview(name = "Empty", widthDp = 400, heightDp = 800)
@Composable
private fun EmptyPreview() = SampleLibrary(LibraryState(emptyList()))

@Preview(name = "Wide", widthDp = 1100, heightDp = 700)
@Composable
private fun WidePreview() = SampleLibrary(LibraryState(sampleDocuments()))

@Composable
private fun SampleLibrary(state: LibraryState, darkTheme: Boolean = false) {
    DocumentScannerTheme(darkTheme = darkTheme) {
        Surface(color = AppTheme.colors.background) { LibraryScreen(state, {}, {}, {}, {}, {}, {}, thumbnail = { null }) }
    }
}

private fun sampleDocuments() = listOf(
    Triple("Electricity bill March", 2, DocumentDate.MinutesAgo(14)),
    Triple("बिजली बिल मार्च २०२६", 3, DocumentDate.Yesterday),
    Triple("Tax assessment and supporting statements for financial year 2025-26", 1250, DocumentDate.JustNow),
).mapIndexed { index, (name, pageCount, date) ->
    val id = DocumentId("$index")
    val page = Page.captured(PageId("$index"), id, 0, ImageRef("$index.jpg"), CropQuad.FULL, Instant.fromEpochSeconds(0))
    LibraryDocumentUi(id, name, pageCount, date, setOf(Badge.LOCAL), page, isSelected = false)
}
