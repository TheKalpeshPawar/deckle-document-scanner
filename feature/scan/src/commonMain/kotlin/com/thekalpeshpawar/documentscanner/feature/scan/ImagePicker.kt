package com.thekalpeshpawar.documentscanner.feature.scan

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.StringResource

/** A place from which the user can pick images, for example the photo library. */
class ImportOption(
    /** Name of the place, or of the action when it is the only one. */
    val label: StringResource,
    /** Opens the picker of the system. */
    val open: () -> Unit,
)

/** The places of this platform; each passes the picked images to [onPicked] in the chosen order. */
@Composable
expect fun rememberImportOptions(onPicked: (List<ImageSource>) -> Unit): List<ImportOption>

/** True when images can be dropped on the window. */
internal expect val supportsImageDrop: Boolean

/** Images that are dragged over the window. */
data class DraggedImages(
    /** Number of files, or null while it is unknown. */
    val count: Int?,
)

/** Shows [content] and accepts files that are dropped on it while [enabled]. */
@Composable
internal expect fun ImageDropArea(
    enabled: Boolean,
    onDrop: (List<ImageSource>) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.(dragged: DraggedImages?) -> Unit,
)
