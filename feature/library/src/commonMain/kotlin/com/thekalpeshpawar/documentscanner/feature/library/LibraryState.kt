package com.thekalpeshpawar.documentscanner.feature.library

import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.DriveFileId
import com.thekalpeshpawar.documentscanner.core.model.settings.DocumentSortOrder
import com.thekalpeshpawar.documentscanner.core.model.sync.Badge
import com.thekalpeshpawar.documentscanner.core.model.sync.CloudEntry
import com.thekalpeshpawar.documentscanner.core.ui.UiText

/** Content of the library. */
data class LibraryState(
    /** All documents in the chosen order, or null while they are loading. */
    val documents: List<LibraryDocumentUi>? = null,
    val sortOrder: DocumentSortOrder = DocumentSortOrder.LAST_MODIFIED_DESC,
    /** Number of pages whose text is not recognised yet. */
    val pagesToRecognize: Int = 0,
    val dialog: LibraryDialog? = null,
    /** Error to show now, or null. */
    val message: LibraryMessage? = null,
    /** What is on the user's Google Drive, or null while no account is connected. */
    val cloud: LibraryCloud? = null,
) {
    val selected: List<LibraryDocumentUi> get() = documents.orEmpty().filter { it.isSelected }

    val isSelecting: Boolean get() = selected.isNotEmpty()
}

/** An error; [retry] is the document on Drive whose download can be tried again. */
data class LibraryMessage(val text: UiText, val retry: DriveFileId? = null)

/** The part of the library that is on Google Drive. */
data class LibraryCloud(
    /** Documents that are not on this device. */
    val entries: List<CloudEntry> = emptyList(),
    val downloading: Set<DriveFileId> = emptySet(),
    val unsynced: Int = 0,
    val isSyncing: Boolean = false,
)

/** What a document still waits for before its copy on Drive is up to date. */
enum class SyncNote { WAITING, UPLOADING, FAILED, CONFLICT }

/** One document of the list. */
data class LibraryDocumentUi(
    val id: DocumentId,
    val name: String,
    val pageCount: Int,
    val date: DocumentDate,
    /** Where copies of the document exist. */
    val badges: Set<Badge>,
    val firstPage: Page,
    val isSelected: Boolean,
    val isSyncOn: Boolean = false,
    /** True while the user has not finished the document. */
    val isDraft: Boolean = false,
    /** State of the upload, or null when there is nothing to tell. */
    val syncNote: SyncNote? = null,
)

/** Dialogs over the library. */
sealed interface LibraryDialog {
    /** Asks for a new name of the document [id]; [error] tells why the typed one is refused. */
    data class Rename(val id: DocumentId, val name: String, val error: UiText? = null) : LibraryDialog

    /** Asks whether [documents] should be deleted. */
    data class Delete(val documents: List<LibraryDocumentUi>) : LibraryDialog
}

/** What the user does in the library. */
sealed interface LibraryAction {
    data class OnSortClick(val order: DocumentSortOrder) : LibraryAction

    /** Selects a document, or takes it out of the selection. */
    data class OnToggleSelection(val id: DocumentId) : LibraryAction

    data object OnClearSelection : LibraryAction

    data class OnRenameClick(val document: LibraryDocumentUi) : LibraryAction

    /** The user types another name. */
    data object OnNameEdit : LibraryAction

    data class OnNameConfirm(val name: String) : LibraryAction

    data class OnDeleteClick(val documents: List<LibraryDocumentUi>) : LibraryAction

    data object OnDeleteConfirm : LibraryAction

    data object OnDialogDismiss : LibraryAction

    data object OnMessageGone : LibraryAction

    /** Turns the sync of [documents] on or off. */
    data class OnSyncChange(val documents: List<LibraryDocumentUi>, val isOn: Boolean) : LibraryAction

    data object OnSyncAllClick : LibraryAction

    data object OnRefreshClick : LibraryAction

    /** Downloads the document [file] from Drive and opens it. */
    data class OnDownloadClick(val file: DriveFileId) : LibraryAction
}

/** One-time results of the library. */
sealed interface LibraryEvent {
    /** The document [id] was downloaded. */
    data class Downloaded(val id: DocumentId) : LibraryEvent
}
