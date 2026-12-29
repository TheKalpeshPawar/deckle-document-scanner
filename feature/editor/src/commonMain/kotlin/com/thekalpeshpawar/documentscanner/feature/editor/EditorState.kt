package com.thekalpeshpawar.documentscanner.feature.editor

import com.thekalpeshpawar.documentscanner.core.model.document.DraftState
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.sync.Badge
import com.thekalpeshpawar.documentscanner.core.model.transform.PageFilter
import com.thekalpeshpawar.documentscanner.core.ui.UiText

/** Content of the document editor. */
data class EditorState(
    val name: String = "",
    /** Where copies of the document exist. */
    val badges: Set<Badge> = emptySet(),
    /** State of the copy on Drive, or null while no account is connected. */
    val sync: EditorSync? = null,
    /** Pages in the order the user sees; empty while the document is loading. */
    val pages: List<EditorPageUi> = emptyList(),
    /** Position of the shown page in [pages]. */
    val currentIndex: Int = 0,
    val draft: DraftState = DraftState.NONE,
    val isFilterOpen: Boolean = false,
    /** True when no image of the document can be read any more. */
    val isMissing: Boolean = false,
    val dialog: EditorDialog? = null,
    /** Message to show now, or null. */
    val message: EditorMessage? = null,
) {
    /** The shown page, or null while the document is loading. */
    val current: EditorPageUi? get() = pages.getOrNull(currentIndex)
}

/** State of a document's copy on Drive. */
enum class EditorSync { OFF, WAITING, UPLOADING, FAILED, UP_TO_DATE }

/** A page of the strip. */
data class EditorPageUi(
    val page: Page,
    /** Position in the document, starting at 1. */
    val number: Int,
) {
    val id: PageId get() = page.id
}

/** Dialogs over the editor. */
sealed interface EditorDialog {
    /** Asks for a new name; [error] tells why the typed one is refused. */
    data class Rename(val error: UiText? = null) : EditorDialog

    data object DeleteOnlyPage : EditorDialog

    data object DeleteDocument : EditorDialog

    /** Asks whether the draft should be discarded. */
    data object Discard : EditorDialog
}

/** Short message at the bottom of the editor. */
sealed interface EditorMessage {
    data class Info(val text: UiText) : EditorMessage

    /** Offers to bring back the deleted page [id], which had [number]. */
    data class PageDeleted(val id: PageId, val number: Int) : EditorMessage

    /** Offers to give the pages their [previous] filters instead of [filter]; [pageCount] pages have it now. */
    data class FilterApplied(val filter: PageFilter, val pageCount: Int, val previous: Map<PageId, PageFilter>) : EditorMessage
}

/** What the user does in the editor. */
sealed interface EditorAction {
    data class OnPageShown(val id: PageId) : EditorAction

    data class OnRotateClick(val clockwise: Boolean) : EditorAction

    /** Mirrors the page left to right, or top to bottom when [horizontal] is false. */
    data class OnFlipClick(val horizontal: Boolean) : EditorAction

    data object OnFilterToolClick : EditorAction

    data class OnFilterClick(val filter: PageFilter) : EditorAction

    data object OnApplyToAllClick : EditorAction

    /** Moves the page [id] to position [to], counted from 0. */
    data class OnMovePage(val id: PageId, val to: Int) : EditorAction

    data class OnDeletePageClick(val id: PageId) : EditorAction

    /** Undoes what [message] tells. */
    data class OnUndoClick(val message: EditorMessage) : EditorAction

    /** The [message] has disappeared by itself. */
    data class OnMessageGone(val message: EditorMessage) : EditorAction

    data object OnNameClick : EditorAction

    /** The user types another name. */
    data object OnNameEdit : EditorAction

    data class OnNameConfirm(val name: String) : EditorAction

    /** Turns the sync of the document on or off. */
    data object OnSyncClick : EditorAction

    data object OnDeleteDocumentClick : EditorAction

    data object OnDeleteDocumentConfirm : EditorAction

    data object OnDialogDismiss : EditorAction

    /** The image of the shown page cannot be read. */
    data object OnPageUnreadable : EditorAction

    /** Recognises the text of the shown page once more after it failed. */
    data object OnRecognizeAgainClick : EditorAction

    data object OnCropClick : EditorAction

    data object OnAddPagesClick : EditorAction

    data object OnExportClick : EditorAction

    data object OnDiscardClick : EditorAction

    data object OnDiscardConfirm : EditorAction

    /** Finishes the draft and leaves the editor. */
    data object OnDoneClick : EditorAction

    /** Leaves the editor; a draft stays a draft. */
    data object OnCloseClick : EditorAction
}

/** Navigation that follows once pending changes are saved. */
sealed interface EditorEvent {
    data object Closed : EditorEvent

    data class OpenCrop(val page: PageId, val number: Int) : EditorEvent

    data class OpenScan(val document: DocumentId) : EditorEvent

    data class OpenExport(val document: DocumentId) : EditorEvent
}
