package com.thekalpeshpawar.documentscanner.core.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.thekalpeshpawar.documentscanner.core.designsystem.component.MissingPageImage
import com.thekalpeshpawar.documentscanner.core.designsystem.component.SkeletonBlock
import com.thekalpeshpawar.documentscanner.core.model.document.Page

/** State of a small page image that is loaded in the background. */
private sealed interface PreviewImage {
    data object Loading : PreviewImage

    data object Missing : PreviewImage

    data class Loaded(val bitmap: ImageBitmap) : PreviewImage
}

/** The finished [page] in small size; an earlier image stays visible until [load] returns the new one. */
@Composable
fun BoxScope.PagePreviewImage(page: Page, load: suspend (Page) -> ImageBitmap?) {
    val image by produceState<PreviewImage>(PreviewImage.Loading, page.original, page.warped, page.cropQuad, page.transform) {
        value = load(page)?.let { PreviewImage.Loaded(it) } ?: PreviewImage.Missing
    }
    when (val current = image) {
        PreviewImage.Loading -> SkeletonBlock(Modifier.matchParentSize())
        PreviewImage.Missing -> MissingPageImage()
        is PreviewImage.Loaded ->
            Image(current.bitmap, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    }
}
