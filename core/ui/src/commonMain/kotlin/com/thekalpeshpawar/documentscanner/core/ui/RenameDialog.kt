package com.thekalpeshpawar.documentscanner.core.ui

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppDialog
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppTextField
import com.thekalpeshpawar.documentscanner.core.designsystem.preview.PreviewSurface
import com.thekalpeshpawar.documentscanner.core.model.text.NameError
import com.thekalpeshpawar.documentscanner.core.model.text.NameRules
import com.thekalpeshpawar.documentscanner.core.ui.resources.Res
import com.thekalpeshpawar.documentscanner.core.ui.resources.cancel
import com.thekalpeshpawar.documentscanner.core.ui.resources.name
import com.thekalpeshpawar.documentscanner.core.ui.resources.name_control_character
import com.thekalpeshpawar.documentscanner.core.ui.resources.name_empty
import com.thekalpeshpawar.documentscanner.core.ui.resources.name_too_long
import com.thekalpeshpawar.documentscanner.core.ui.resources.rename_title
import com.thekalpeshpawar.documentscanner.core.ui.resources.save
import org.jetbrains.compose.resources.stringResource

/** Tells the user why a document name is refused. */
fun NameError.toUiText(): UiText = when (this) {
    NameError.EMPTY -> UiText.Resource(Res.string.name_empty)
    NameError.TOO_LONG -> UiText.Resource(Res.string.name_too_long, listOf(NameRules.MAX_LENGTH))
    NameError.CONTAINS_CONTROL_CHARACTER -> UiText.Resource(Res.string.name_control_character)
}

/** Asks for a new name of a document; [error] tells why the confirmed one was refused, and [onEdit] runs on every change. */
@Composable
fun RenameDialog(currentName: String, error: String?, onEdit: () -> Unit, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(currentName, TextRange(0, currentName.length)))
    }
    val focus = remember { FocusRequester() }
    AppDialog(
        title = stringResource(Res.string.rename_title),
        confirmLabel = stringResource(Res.string.save),
        onConfirm = { onConfirm(text.text) },
        dismissLabel = stringResource(Res.string.cancel),
        onDismiss = onDismiss,
    ) {
        AppTextField(
            value = text,
            onValueChange = {
                if (it.text != text.text) onEdit()
                text = it
            },
            label = stringResource(Res.string.name),
            modifier = Modifier.focusRequester(focus),
            error = error,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onConfirm(text.text) }),
        )
        LaunchedEffect(Unit) { focus.requestFocus() }
    }
}

@Preview(name = "Name refused")
@Composable
private fun RefusedPreview() = PreviewSurface { RenameDialog("", "Enter a name.", onEdit = {}, onConfirm = {}, onDismiss = {}) }
