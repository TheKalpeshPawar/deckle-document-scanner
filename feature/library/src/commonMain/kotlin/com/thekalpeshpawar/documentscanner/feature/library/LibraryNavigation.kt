package com.thekalpeshpawar.documentscanner.feature.library

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import kotlinx.serialization.Serializable

/** Route of the library, the first screen of the app. */
@Serializable
data object LibraryRoute

/** Adds the library. */
fun NavGraphBuilder.libraryGraph(
    onScan: () -> Unit,
    onOpen: (DocumentId) -> Unit,
    onExport: (DocumentId) -> Unit,
    onSettings: () -> Unit,
    onSearch: () -> Unit,
) {
    composable<LibraryRoute> { LibraryRoot(onScan, onOpen, onExport, onSettings, onSearch) }
}
