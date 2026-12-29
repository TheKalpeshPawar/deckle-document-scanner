package com.thekalpeshpawar.documentscanner.feature.scan

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.thekalpeshpawar.documentscanner.core.common.appLogger
import com.thekalpeshpawar.documentscanner.core.image.storage.ImageFormat
import com.thekalpeshpawar.documentscanner.feature.scan.resources.Res
import com.thekalpeshpawar.documentscanner.feature.scan.resources.files
import com.thekalpeshpawar.documentscanner.feature.scan.resources.photos
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Source
import okio.source

/** Media types of the supported image formats. */
private val mimeTypes = ImageFormat.entries.flatMap { it.mimeTypes }.toTypedArray()

@Composable
actual fun rememberImportOptions(onPicked: (List<ImageSource>) -> Unit): List<ImportOption> {
    val resolver = LocalContext.current.applicationContext.contentResolver
    val onResult = { uris: List<Uri> -> onPicked(uris.map { UriImageSource(it, resolver) }) }
    val photos = rememberLauncherForActivityResult(PickSupportedPhotos(), onResult)
    val files = rememberLauncherForActivityResult(OpenMultipleDocuments(), onResult)
    return remember(photos, files) {
        listOf(
            ImportOption(Res.string.photos) { photos.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
            ImportOption(Res.string.files) { files.launch(mimeTypes) },
        )
    }
}

internal actual val supportsImageDrop: Boolean = false

@Composable
internal actual fun ImageDropArea(
    enabled: Boolean,
    onDrop: (List<ImageSource>) -> Unit,
    modifier: Modifier,
    content: @Composable BoxScope.(dragged: DraggedImages?) -> Unit,
) {
    Box(modifier = modifier) { content(null) }
}

/** Photo picker of the system that shows only the supported image formats. */
private class PickSupportedPhotos : PickMultipleVisualMedia() {
    override fun createIntent(context: Context, input: PickVisualMediaRequest): Intent =
        super.createIntent(context, input).putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes)
}

/** An image of another app, such as the gallery. */
private class UriImageSource(private val uri: Uri, private val resolver: ContentResolver) : ImageSource {
    override suspend fun open(): Source? = withContext(Dispatchers.IO) {
        try {
            resolver.openInputStream(uri)?.source()
        } catch (exception: IOException) {
            unreadable(exception)
        } catch (exception: SecurityException) {
            unreadable(exception)
        }
    }

    private fun unreadable(exception: Exception): Source? {
        appLogger("Import").w(exception) { "A picked image could not be read" }
        return null
    }
}
