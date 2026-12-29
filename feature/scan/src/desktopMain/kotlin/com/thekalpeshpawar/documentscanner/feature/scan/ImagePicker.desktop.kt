package com.thekalpeshpawar.documentscanner.feature.scan

import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragData
import androidx.compose.ui.draganddrop.dragData
import com.thekalpeshpawar.documentscanner.core.common.appLogger
import com.thekalpeshpawar.documentscanner.core.image.storage.ImageFormat
import com.thekalpeshpawar.documentscanner.feature.scan.resources.Res
import com.thekalpeshpawar.documentscanner.feature.scan.resources.choose_images
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.io.IOException
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Source
import okio.source
import org.jetbrains.compose.resources.stringResource

/** Endings of the supported files, for example `jpg`. */
private val suffixes = ImageFormat.entries.flatMap { it.suffixes }

@Composable
actual fun rememberImportOptions(onPicked: (List<ImageSource>) -> Unit): List<ImportOption> {
    val title = stringResource(Res.string.choose_images)
    val currentOnPicked by rememberUpdatedState(onPicked)
    return remember(title) {
        listOf(ImportOption(Res.string.choose_images) { currentOnPicked(chooseFiles(title).map(::FileImageSource)) })
    }
}

/** Shows the file dialog of the system and returns the chosen files. */
private fun chooseFiles(title: String): List<File> {
    val dialog = FileDialog(null as Frame?, title, FileDialog.LOAD)
    dialog.isMultipleMode = true
    dialog.setFilenameFilter { _, name -> hasSupportedSuffix(name) }
    if (System.getProperty("os.name").startsWith("Windows")) dialog.file = suffixes.joinToString(";") { "*.$it" }
    dialog.isVisible = true
    return dialog.files.toList().also { dialog.dispose() }
}

/** True when the file [name] ends like a supported image. */
internal fun hasSupportedSuffix(name: String): Boolean = name.substringAfterLast('.', "").lowercase() in suffixes

internal actual val supportsImageDrop: Boolean = true

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal actual fun ImageDropArea(
    enabled: Boolean,
    onDrop: (List<ImageSource>) -> Unit,
    modifier: Modifier,
    content: @Composable BoxScope.(dragged: DraggedImages?) -> Unit,
) {
    var dragged by remember { mutableStateOf<DraggedImages?>(null) }
    val currentOnDrop by rememberUpdatedState(onDrop)
    val isEnabled by rememberUpdatedState(enabled)
    val target = remember {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) {
                dragged = DraggedImages(event.files().size.takeIf { it > 0 })
            }

            override fun onExited(event: DragAndDropEvent) {
                dragged = null
            }

            override fun onEnded(event: DragAndDropEvent) {
                dragged = null
            }

            override fun onDrop(event: DragAndDropEvent): Boolean {
                val files = event.files()
                if (isEnabled) currentOnDrop(files.map(::FileImageSource))
                return isEnabled && files.isNotEmpty()
            }
        }
    }
    Box(
        modifier = modifier.dragAndDropTarget(
            shouldStartDragAndDrop = { event -> isEnabled && event.dragData() is DragData.FilesList },
            target = target,
        ),
    ) { content(dragged.takeIf { enabled }) }
}

@OptIn(ExperimentalComposeUiApi::class)
private fun DragAndDropEvent.files(): List<File> =
    (dragData() as? DragData.FilesList)?.readFiles().orEmpty().map { File(URI(it)) }

/** An image file on this computer. */
internal class FileImageSource(private val file: File) : ImageSource {
    override suspend fun open(): Source? = withContext(Dispatchers.IO) {
        try {
            file.source()
        } catch (exception: IOException) {
            appLogger("Import").w(exception) { "A chosen image could not be read" }
            null
        }
    }
}
