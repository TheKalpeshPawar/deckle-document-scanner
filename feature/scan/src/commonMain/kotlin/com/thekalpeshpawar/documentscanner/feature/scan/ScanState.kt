package com.thekalpeshpawar.documentscanner.feature.scan

import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.ui.UiText

/** Content of the Scan screen. */
data class ScanState(
    /** Name of the document that receives pages, or null for a new one. */
    val documentName: String? = null,
    /** Pages added in this session. */
    val pages: List<ScanPageUi> = emptyList(),
    /** Numbers of the pages that are still being imported, for example 4 and 5. */
    val pendingNumbers: List<Int> = emptyList(),
    val isImporting: Boolean = false,
    /** True when the running import only adds photos of the camera; nobody has to wait for it. */
    val isSavingPhotos: Boolean = false,
    /** True while the user is asked whether to stop the running import. */
    val isConfirmingClose: Boolean = false,
    /** Title of the warning that processing takes long, or null. */
    val largeDocumentWarning: UiText? = null,
    /** Message to show now, or null. */
    val message: ScanMessage? = null,
) {
    /** True when Done and Close need no question about a running import. */
    val canFinish: Boolean get() = !isImporting || isSavingPhotos

    /** Number of the page after which new pages are added, or null for an empty document. */
    val lastNumber: Int? get() = pendingNumbers.lastOrNull() ?: pages.lastOrNull()?.number
}

/** A page of the strip. */
data class ScanPageUi(
    val page: Page,
    /** Position in the document, starting at 1. */
    val number: Int,
) {
    val id: PageId get() = page.id
}

/** Short message at the bottom of the screen. */
sealed interface ScanMessage {
    /** Tells the result of an import. */
    data class Info(val text: UiText) : ScanMessage

    /** Offers to bring back the removed page [id], which had [number]. */
    data class PageRemoved(val id: PageId, val number: Int) : ScanMessage
}

/** What the user does on the Scan screen. */
sealed interface ScanAction {
    data class OnImagesPicked(val images: List<ImageSource>) : ScanAction

    /** The camera has taken [photo]. */
    data class OnPhotoTaken(val photo: ImageSource) : ScanAction

    /** The camera could not take a photo. */
    data object OnPhotoFailed : ScanAction

    data class OnRemovePageClick(val page: ScanPageUi) : ScanAction

    data object OnUndoRemoveClick : ScanAction

    /** The [message] has disappeared by itself. */
    data class OnMessageGone(val message: ScanMessage) : ScanAction

    data object OnDoneClick : ScanAction

    data object OnCloseClick : ScanAction

    data object OnKeepImportingClick : ScanAction

    data object OnStopImportClick : ScanAction
}

/** Navigation that follows once pending changes are saved. */
sealed interface ScanEvent {
    data object Closed : ScanEvent

    /** The session is finished; its pages are in the document [id]. */
    data class Done(val id: DocumentId) : ScanEvent
}
