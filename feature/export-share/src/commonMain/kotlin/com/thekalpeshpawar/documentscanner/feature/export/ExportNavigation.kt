package com.thekalpeshpawar.documentscanner.feature.export

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

/** Route of the Export screen for the document [documentId]. */
@Serializable
data class ExportRoute(val documentId: String)

/** Adds the Export screen. */
fun NavGraphBuilder.exportGraph(onClose: () -> Unit) {
    composable<ExportRoute> { ExportRoot(onClose = onClose) }
}
