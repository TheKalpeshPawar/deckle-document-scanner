package com.thekalpeshpawar.documentscanner.feature.search

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import kotlinx.serialization.Serializable

/** Route of the Search screen. */
@Serializable
data object SearchRoute

/** Adds the Search screen. [onOpen] receives a document and the page to show, or null for its first page. */
fun NavGraphBuilder.searchGraph(onClose: () -> Unit, onOpen: (DocumentId, PageId?) -> Unit) {
    composable<SearchRoute> { SearchRoot(onClose = onClose, onOpen = onOpen) }
}
