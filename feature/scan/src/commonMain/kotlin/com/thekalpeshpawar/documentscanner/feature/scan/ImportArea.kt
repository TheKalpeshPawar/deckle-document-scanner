package com.thekalpeshpawar.documentscanner.feature.scan

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppButton
import com.thekalpeshpawar.documentscanner.core.designsystem.component.DropZone
import com.thekalpeshpawar.documentscanner.core.designsystem.icon.AppIcons
import com.thekalpeshpawar.documentscanner.core.designsystem.preview.PreviewSurface
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme
import com.thekalpeshpawar.documentscanner.feature.scan.resources.Res
import com.thekalpeshpawar.documentscanner.feature.scan.resources.add_images
import com.thekalpeshpawar.documentscanner.feature.scan.resources.added_after_page
import com.thekalpeshpawar.documentscanner.feature.scan.resources.choose_images
import com.thekalpeshpawar.documentscanner.feature.scan.resources.drop_images
import com.thekalpeshpawar.documentscanner.feature.scan.resources.drop_to_add
import com.thekalpeshpawar.documentscanner.feature.scan.resources.drop_to_add_count
import com.thekalpeshpawar.documentscanner.feature.scan.resources.drop_to_add_one
import com.thekalpeshpawar.documentscanner.feature.scan.resources.formats_note
import com.thekalpeshpawar.documentscanner.feature.scan.resources.import_images
import org.jetbrains.compose.resources.stringResource

/** Area to drop or choose images; new pages follow page [lastNumber], or start the document when it is null. */
@Composable
internal fun ImportArea(
    lastNumber: Int?,
    dragged: DraggedImages?,
    options: List<ImportOption>,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val title = when {
        dragged == null -> stringResource(if (supportsImageDrop) Res.string.drop_images else Res.string.add_images)
        dragged.count == null -> stringResource(Res.string.drop_to_add)
        dragged.count == 1 -> stringResource(Res.string.drop_to_add_one)
        else -> stringResource(Res.string.drop_to_add_count, dragged.count)
    }
    val note = if (dragged != null && lastNumber != null) {
        stringResource(Res.string.added_after_page, lastNumber)
    } else {
        stringResource(Res.string.formats_note)
    }
    DropZone(text = title, modifier = modifier, supportingText = note, isDragging = dragged != null) {
        ImportButton(options, enabled)
    }
}

/** Opens the only option directly, or a menu when there are several. */
@Composable
private fun ImportButton(options: List<ImportOption>, enabled: Boolean) {
    var isMenuOpen by remember { mutableStateOf(false) }
    val single = options.singleOrNull()
    Box {
        AppButton(
            text = stringResource(single?.label ?: Res.string.import_images),
            onClick = { if (single == null) isMenuOpen = true else single.open() },
            icon = if (single == null) AppIcons.Images else null,
            enabled = enabled,
        )
        DropdownMenu(expanded = isMenuOpen, onDismissRequest = { isMenuOpen = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(option.label), style = AppTheme.typography.body) },
                    onClick = {
                        isMenuOpen = false
                        option.open()
                    },
                )
            }
        }
    }
}

@Preview(name = "Import area, disabled")
@Composable
private fun DisabledPreview() = PreviewSurface {
    ImportArea(lastNumber = null, dragged = null, options = listOf(ImportOption(Res.string.choose_images) {}), enabled = false)
}

@Preview(name = "Import area, one image dragged, dark")
@Composable
private fun DraggedPreview() = PreviewSurface(darkTheme = true) {
    ImportArea(lastNumber = 3, dragged = DraggedImages(1), options = listOf(ImportOption(Res.string.choose_images) {}), enabled = true)
}
