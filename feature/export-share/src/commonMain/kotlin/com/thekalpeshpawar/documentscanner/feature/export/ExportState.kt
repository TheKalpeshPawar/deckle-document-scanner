package com.thekalpeshpawar.documentscanner.feature.export

import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.export.ExportedFile
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.settings.ExportFormat

/** Content of the Export screen. */
data class ExportState(
    /** Name of the file, or of the document when it becomes several files. */
    val title: String = "",
    val format: ExportFormat = ExportFormat.PDF,
    val isAllPages: Boolean = true,
    /** All pages of the document; empty while it is loading. */
    val pages: List<ExportPageUi> = emptyList(),
    /** Expected size of the export in bytes, or null while it is unknown. */
    val estimatedBytes: Long? = null,
    /** What the save dialog asks for, or null when no page is chosen. */
    val saveRequest: SaveRequest? = null,
    /** The running export, or null. */
    val running: ExportJob.Running? = null,
    /** Result to show now, or null. */
    val message: ExportMessage? = null,
)

/** A page that can be exported. */
data class ExportPageUi(
    val page: Page,
    /** Position in the document, starting at 1. */
    val number: Int,
    val isSelected: Boolean,
)

/** Short message at the bottom of the screen. */
sealed interface ExportMessage {
    data class Saved(val export: SavedExport) : ExportMessage

    data class Failed(val error: DataError.Local) : ExportMessage
}

/** What the user does on the Export screen. */
sealed interface ExportAction {
    data class OnFormatClick(val format: ExportFormat) : ExportAction

    data class OnPagesClick(val isAllPages: Boolean) : ExportAction

    data class OnPageClick(val id: PageId) : ExportAction

    data class OnDestinationPicked(val destination: ExportDestination) : ExportAction

    data object OnShareClick : ExportAction

    data object OnCancelClick : ExportAction

    data object OnMessageGone : ExportAction
}

/** One-time results of an export. */
sealed interface ExportEvent {
    data class Share(val files: List<ExportedFile>) : ExportEvent

    /** The document no longer exists. */
    data object Closed : ExportEvent
}
