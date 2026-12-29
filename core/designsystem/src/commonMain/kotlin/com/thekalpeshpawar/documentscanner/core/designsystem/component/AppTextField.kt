package com.thekalpeshpawar.documentscanner.core.designsystem.component

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.thekalpeshpawar.documentscanner.core.designsystem.icon.AppIcons
import com.thekalpeshpawar.documentscanner.core.designsystem.preview.PreviewSurface
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.Res
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.clear_search
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppShapes
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSizes
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSpacing
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.forScriptOf
import org.jetbrains.compose.resources.stringResource

/** Single-line field with a [label] above it; [error] replaces [helper] and turns the border red. */
@Composable
fun AppTextField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    helper: String? = null,
    counter: String? = null,
    error: String? = null,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val colors = AppTheme.colors
    val typography = AppTheme.typography
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        Text(
            text = label,
            modifier = Modifier.clearAndSetSemantics {},
            color = if (enabled) colors.onSurface else colors.onSurface.copy(alpha = 0.38f),
            style = typography.label,
        )
        FieldBox(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.semantics {
                contentDescription = label
                if (error != null) error(error)
            },
            enabled = enabled,
            isError = error != null,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
        )
        val support = error ?: helper
        if (support != null || counter != null) {
            val supportColor = if (error != null) colors.error else colors.onSurfaceVariant
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                if (error != null) {
                    Icon(AppIcons.CircleAlert, contentDescription = null, modifier = Modifier.size(16.dp), tint = supportColor)
                }
                Text(text = support.orEmpty(), modifier = Modifier.weight(1f), color = supportColor, style = typography.caption)
                if (counter != null) Text(text = counter, color = colors.onSurfaceVariant, style = typography.dataSmall)
            }
        }
    }
}

/** Search input with a clear button while [query] is not empty. */
@Composable
fun SearchField(
    query: TextFieldValue,
    onQueryChange: (TextFieldValue) -> Unit,
    placeholder: String,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    onSearch: () -> Unit = {},
) {
    FieldBox(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.semantics { contentDescription = placeholder },
        isSearch = true,
        placeholder = placeholder,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        trailingIcon = if (query.text.isEmpty()) {
            null
        } else {
            { AppIconButton(AppIcons.X, stringResource(Res.string.clear_search), onClear) }
        },
    )
}

/** Looks like an empty [SearchField] and opens search when clicked. */
@Composable
fun SearchFieldButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.then(focusRing()).fillMaxWidth(),
        shape = AppShapes.medium,
        color = AppTheme.colors.surfaceContainer,
        contentColor = AppTheme.colors.onSurfaceVariant,
    ) {
        Row(
            modifier = Modifier.heightIn(min = AppSizes.control).padding(horizontal = AppSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(AppIcons.Search, contentDescription = null, modifier = Modifier.size(AppSizes.iconSmall))
            Text(text = text, style = AppTheme.typography.body)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FieldBox(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isError: Boolean = false,
    isSearch: Boolean = false,
    placeholder: String? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val colors = AppTheme.colors
    val style = AppTheme.typography.body.forScriptOf(value.text)
    val interactionSource = remember { MutableInteractionSource() }
    val container = if (isSearch) colors.surfaceContainer else colors.surface
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = container,
        unfocusedContainerColor = container,
        disabledContainerColor = container,
        errorContainerColor = container,
        focusedBorderColor = colors.primary,
        unfocusedBorderColor = if (isSearch) Color.Transparent else colors.outline,
        disabledBorderColor = colors.onSurface.copy(alpha = 0.12f),
        focusedLeadingIconColor = colors.onSurfaceVariant,
        unfocusedLeadingIconColor = colors.onSurfaceVariant,
        focusedPlaceholderColor = colors.onSurfaceVariant,
        unfocusedPlaceholderColor = colors.onSurfaceVariant,
    )
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth().heightIn(min = AppSizes.control),
        enabled = enabled,
        textStyle = style.copy(color = if (enabled) colors.onSurface else colors.onSurface.copy(alpha = 0.38f)),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = true,
        cursorBrush = SolidColor(if (isError) colors.error else colors.primary),
        interactionSource = interactionSource,
        decorationBox = { innerTextField ->
            OutlinedTextFieldDefaults.DecorationBox(
                value = value.text,
                innerTextField = innerTextField,
                enabled = enabled,
                singleLine = true,
                visualTransformation = VisualTransformation.None,
                interactionSource = interactionSource,
                isError = isError,
                placeholder = placeholder?.let { { Text(text = it, style = AppTheme.typography.body, maxLines = 1) } },
                leadingIcon = if (isSearch) {
                    { Icon(AppIcons.Search, contentDescription = null, modifier = Modifier.size(AppSizes.iconSmall)) }
                } else {
                    null
                },
                trailingIcon = trailingIcon,
                colors = fieldColors,
                contentPadding = PaddingValues(horizontal = AppSpacing.md, vertical = AppSpacing.md),
                container = {
                    OutlinedTextFieldDefaults.Container(
                        enabled = enabled,
                        isError = isError,
                        interactionSource = interactionSource,
                        colors = fieldColors,
                        shape = AppShapes.medium,
                        focusedBorderThickness = 2.dp,
                        unfocusedBorderThickness = if (isError) 2.dp else 1.dp,
                    )
                },
            )
        },
    )
}

@Preview(name = "Default")
@Composable
private fun DefaultPreview() = PreviewSurface {
    AppTextField(TextFieldValue("Electricity bill March"), {}, "Document name", helper = "Shown in the library", counter = "22/255")
}

@Preview(name = "Error")
@Composable
private fun ErrorPreview() = PreviewSurface {
    AppTextField(TextFieldValue(""), {}, "Document name", error = "Name can't be empty")
}

@Preview(name = "Disabled")
@Composable
private fun DisabledPreview() = PreviewSurface {
    AppTextField(TextFieldValue("Invoice (2)"), {}, "Document name", enabled = false)
}

@Preview(name = "Hindi, dark")
@Composable
private fun DarkPreview() = PreviewSurface(darkTheme = true) {
    AppTextField(TextFieldValue("बिजली बिल मार्च २०२६"), {}, "Document name", helper = "Shown in the library", counter = "20/255")
}

@Preview(name = "Search, empty")
@Composable
private fun SearchEmptyPreview() = PreviewSurface {
    SearchField(TextFieldValue(""), {}, "Search text in documents", onClear = {})
}

@Preview(name = "Search, with query")
@Composable
private fun SearchQueryPreview() = PreviewSurface {
    SearchField(TextFieldValue("gst"), {}, "Search text in documents", onClear = {})
}

@Preview(name = "Search button")
@Composable
private fun SearchButtonPreview() = PreviewSurface { SearchFieldButton("Search text in documents", onClick = {}) }
