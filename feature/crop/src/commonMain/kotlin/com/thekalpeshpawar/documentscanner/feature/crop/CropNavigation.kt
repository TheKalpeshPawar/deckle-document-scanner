package com.thekalpeshpawar.documentscanner.feature.crop

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

/** Route of the crop editor for the page [pageId], which is shown to the user as [pageNumber]. */
@Serializable
data class CropRoute(val pageId: String, val pageNumber: Int)

/** Adds the crop editor. [onClose] is called after the changes are saved or discarded. */
fun NavGraphBuilder.cropGraph(onClose: () -> Unit) {
    composable<CropRoute> { CropRoot(onClose = onClose) }
}
