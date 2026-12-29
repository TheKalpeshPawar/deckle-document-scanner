package com.thekalpeshpawar.documentscanner.feature.conflict

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppDialog
import com.thekalpeshpawar.documentscanner.core.designsystem.component.RadioRow
import com.thekalpeshpawar.documentscanner.core.designsystem.preview.PreviewSurface
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSpacing
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme
import com.thekalpeshpawar.documentscanner.core.ui.toGroupedString
import com.thekalpeshpawar.documentscanner.feature.conflict.resources.Res
import com.thekalpeshpawar.documentscanner.feature.conflict.resources.body
import com.thekalpeshpawar.documentscanner.feature.conflict.resources.edited
import com.thekalpeshpawar.documentscanner.feature.conflict.resources.google_drive
import com.thekalpeshpawar.documentscanner.feature.conflict.resources.keep
import com.thekalpeshpawar.documentscanner.feature.conflict.resources.later
import com.thekalpeshpawar.documentscanner.feature.conflict.resources.pages
import com.thekalpeshpawar.documentscanner.feature.conflict.resources.this_device
import com.thekalpeshpawar.documentscanner.feature.conflict.resources.title
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Shows a dialog over the current screen while a document has two versions to choose from. */
@Composable
fun ConflictPrompt(viewModel: ConflictViewModel = koinViewModel()) {
    val conflict by viewModel.state.collectAsStateWithLifecycle()
    conflict?.let { ConflictDialog(it, viewModel::onChoose, viewModel::onConfirm, viewModel::onLater) }
}

/** Asks which version of a document is kept; [onChoose] gets true for the one of this device. */
@Composable
internal fun ConflictDialog(conflict: ConflictUi, onChoose: (Boolean) -> Unit, onConfirm: () -> Unit, onLater: () -> Unit) {
    AppDialog(
        title = stringResource(Res.string.title, conflict.onThisDevice.name),
        body = stringResource(Res.string.body),
        confirmLabel = stringResource(Res.string.keep),
        onConfirm = onConfirm,
        dismissLabel = stringResource(Res.string.later),
        onDismiss = onLater,
        isDestructive = true,
        confirmEnabled = conflict.keepsThisDevice != null && !conflict.isWorking,
    ) {
        val hasTwoNames = conflict.onThisDevice.name != conflict.onDrive.name
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
            RadioRow(
                text = conflict.onThisDevice.describe(stringResource(Res.string.this_device), hasTwoNames),
                selected = conflict.keepsThisDevice == true,
                onClick = { onChoose(true) },
            )
            RadioRow(
                text = conflict.onDrive.describe(stringResource(Res.string.google_drive), hasTwoNames),
                selected = conflict.keepsThisDevice == false,
                onClick = { onChoose(false) },
            )
        }
        conflict.error?.let { Text(it.asString(), color = AppTheme.colors.error, style = AppTheme.typography.body) }
    }
}

/** This version at [place], for example "This device · 3 pages" and "Edited 2026-12-28 09:14", with its name when [showsName] is true. */
@Composable
private fun VersionUi.describe(place: String, showsName: Boolean): String = listOfNotNull(
    place + " · " + pluralStringResource(Res.plurals.pages, pageCount, pageCount.toGroupedString()),
    name.takeIf { showsName },
    editedAt?.let { stringResource(Res.string.edited, it) },
).joinToString("\n")

private val sample = ConflictUi(VersionUi("Invoice", 3, "2026-12-28 09:14"), VersionUi("Invoice", 2, "2026-12-27 18:40"))

@Preview(name = "Nothing chosen")
@Composable
private fun DialogPreview() = PreviewSurface { ConflictDialog(sample, {}, {}, {}) }

@Preview(name = "Two names")
@Composable
private fun TwoNamesPreview() = PreviewSurface {
    ConflictDialog(sample.copy(onDrive = VersionUi("Invoice March", 3, "2026-12-27 18:40")), {}, {}, {})
}

@Preview(name = "Chosen, dark")
@Composable
private fun ChosenPreview() = PreviewSurface(darkTheme = true) { ConflictDialog(sample.copy(keepsThisDevice = true), {}, {}, {}) }
