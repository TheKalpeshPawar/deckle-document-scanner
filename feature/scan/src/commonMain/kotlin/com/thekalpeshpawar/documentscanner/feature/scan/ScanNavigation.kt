package com.thekalpeshpawar.documentscanner.feature.scan

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import kotlinx.serialization.Serializable

/** Route of the Scan screen; pages are added to the document [documentId], or to a new one when it is null. */
@Serializable
data class ScanRoute(val documentId: String? = null)

/**
 * Adds the Scan screen. [onDone] receives the document that holds the pages of the session.
 * [onOpenPage] receives a page to crop and its number in the document.
 */
fun NavGraphBuilder.scanGraph(onClose: () -> Unit, onDone: (DocumentId) -> Unit, onOpenPage: (PageId, Int) -> Unit) {
    composable<ScanRoute> { ScanRoot(onClose = onClose, onDone = onDone, onOpenPage = onOpenPage) }
}
