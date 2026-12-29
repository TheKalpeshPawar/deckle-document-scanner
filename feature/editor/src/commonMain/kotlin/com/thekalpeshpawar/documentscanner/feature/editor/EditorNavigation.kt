package com.thekalpeshpawar.documentscanner.feature.editor

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import kotlinx.serialization.Serializable

/** Route of the editor for the document [documentId]. It opens at the page [pageId], or at the first one when it is null. */
@Serializable
data class EditorRoute(val documentId: String, val pageId: String? = null)

/** Adds the document editor. [onCrop] receives a page and its number, the other functions the document. */
fun NavGraphBuilder.editorGraph(
    onClose: () -> Unit,
    onCrop: (PageId, Int) -> Unit,
    onAddPages: (DocumentId) -> Unit,
    onExport: (DocumentId) -> Unit,
) {
    composable<EditorRoute> { EditorRoot(onClose, onCrop, onAddPages, onExport) }
}
