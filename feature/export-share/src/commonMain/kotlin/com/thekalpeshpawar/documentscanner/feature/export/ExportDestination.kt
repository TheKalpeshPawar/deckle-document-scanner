package com.thekalpeshpawar.documentscanner.feature.export

import androidx.compose.runtime.Composable
import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.export.ExportedFile

/** What the user is asked to choose a place for. */
sealed interface SaveRequest {
    /** One file with the suggested [name]. */
    data class File(val name: String, val mimeType: String) : SaveRequest

    /** A folder that receives several files. */
    data object Folder : SaveRequest
}

/** The place that the user chose for an export. */
interface ExportDestination {
    /** Copies [files] to this place. */
    suspend fun save(files: List<ExportedFile>): Result<SavedExport, DataError.Local>

    /** Removes everything that was created at this place, because the export failed or was cancelled. */
    suspend fun discard()
}

/** A finished export at the place that the user chose. */
class SavedExport(
    /** Name of the only file, or null for several files. */
    val name: String?,
    val fileCount: Int,
    /** Shows the export in another app and returns false when there is none; null when it can never be shown. */
    val open: (() -> Boolean)?,
)

/** Returns the function that shows the save dialog of the system; [onPicked] receives the chosen place. */
@Composable
internal expect fun rememberDestinationPicker(onPicked: (ExportDestination) -> Unit): (SaveRequest) -> Unit

/** Returns the function that hands files to another app, or null on systems without sharing. */
@Composable
internal expect fun rememberShare(): ((List<ExportedFile>) -> Unit)?
