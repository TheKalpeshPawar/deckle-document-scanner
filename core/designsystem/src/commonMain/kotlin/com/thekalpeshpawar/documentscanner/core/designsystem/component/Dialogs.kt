package com.thekalpeshpawar.documentscanner.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.thekalpeshpawar.documentscanner.core.designsystem.preview.PreviewSurface
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppShapes
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSpacing
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.forScriptOf

/** Dialog that asks for a decision; [content] adds input below the [body]. */
@Composable
fun AppDialog(
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    dismissLabel: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    body: String? = null,
    isDestructive: Boolean = false,
    confirmEnabled: Boolean = true,
    onDismissRequest: () -> Unit = onDismiss,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            AppButton(
                text = confirmLabel,
                onClick = onConfirm,
                style = if (isDestructive) ButtonStyle.DANGER else ButtonStyle.PRIMARY,
                enabled = confirmEnabled,
            )
        },
        modifier = modifier,
        dismissButton = { AppButton(text = dismissLabel, onClick = onDismiss, style = ButtonStyle.TEXT) },
        title = { Text(text = title, modifier = Modifier.semantics { heading() }, style = AppTheme.typography.title.forScriptOf(title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.lg)) {
                if (body != null) Text(text = body, style = AppTheme.typography.body.forScriptOf(body))
                content?.invoke(this)
            }
        },
        shape = AppShapes.large,
        containerColor = AppTheme.colors.surfaceContainerHigh,
        titleContentColor = AppTheme.colors.onSurface,
        textContentColor = AppTheme.colors.onSurfaceVariant,
        tonalElevation = 0.dp,
    )
}

/** Sheet that slides up from the bottom with a short list of choices under a [title]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppBottomSheet(
    title: String,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp),
        containerColor = AppTheme.colors.surfaceContainerHigh,
        contentColor = AppTheme.colors.onSurface,
        tonalElevation = 0.dp,
        dragHandle = { BottomSheetDefaults.DragHandle(color = AppTheme.colors.outline) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = AppSpacing.lg, end = AppSpacing.lg, bottom = AppSpacing.xxl),
        ) {
            Text(text = title, modifier = Modifier.semantics { heading() }, style = AppTheme.typography.titleSmall)
            content()
        }
    }
}

@Preview(name = "Destructive dialog")
@Composable
private fun DestructivePreview() = PreviewSurface { SampleDeleteDialog() }

@Preview(name = "Destructive dialog, dark")
@Composable
private fun DestructiveDarkPreview() = PreviewSurface(darkTheme = true) { SampleDeleteDialog() }

@Preview(name = "Dialog with input")
@Composable
private fun InputPreview() = PreviewSurface {
    AppDialog(
        title = "Changed on two devices",
        body = "Your version is kept as \"Invoice (2)\" and the other as \"Invoice\".",
        confirmLabel = "Save name",
        onConfirm = {},
        dismissLabel = "Keep \"Invoice (2)\"",
        onDismiss = {},
    ) {
        AppTextField(TextFieldValue("Invoice (2)"), {}, "Name for your version")
    }
}

@Preview(name = "Sheet")
@Composable
private fun SheetPreview() = PreviewSurface {
    AppBottomSheet(title = "Sort by", onDismissRequest = {}) {
        RadioRow("Last modified", selected = true, onClick = {})
        RadioRow("Name", selected = false, onClick = {})
    }
}

@Composable
private fun SampleDeleteDialog() {
    AppDialog(
        title = "Delete \"Electricity bill March\"?",
        body = "Its 2 pages are removed from this device. The copy on Google Drive is deleted too.",
        confirmLabel = "Delete document",
        onConfirm = {},
        dismissLabel = "Keep document",
        onDismiss = {},
        isDestructive = true,
    )
}
