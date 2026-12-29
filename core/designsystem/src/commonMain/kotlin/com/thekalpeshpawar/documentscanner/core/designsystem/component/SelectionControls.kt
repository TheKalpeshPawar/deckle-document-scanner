package com.thekalpeshpawar.documentscanner.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.thekalpeshpawar.documentscanner.core.designsystem.preview.PreviewSurface
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppElevation
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppShapes
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSizes
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSpacing
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme

/** Row that turns a setting on or off; the whole row is the target. */
@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .then(focusRing())
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowText(title = title, description = description, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(uncheckedTrackColor = AppTheme.colors.surfaceContainerHigh),
        )
    }
}

/** One option of a single-choice list. */
@Composable
fun RadioRow(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .then(focusRing())
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .fillMaxWidth()
            .heightIn(min = AppSizes.touch),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(unselectedColor = AppTheme.colors.outline),
        )
        Text(text = text, color = AppTheme.colors.onSurface, style = AppTheme.typography.body)
    }
}

/** One option of a multiple-choice list. */
@Composable
fun CheckboxRow(text: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .then(focusRing())
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange)
            .fillMaxWidth()
            .heightIn(min = AppSizes.touch),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            colors = CheckboxDefaults.colors(uncheckedColor = AppTheme.colors.outline),
        )
        Text(text = text, color = AppTheme.colors.onSurface, style = AppTheme.typography.body)
    }
}

/** Two to four short [options] side by side, one of them selected. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    SingleChoiceSegmentedButtonRow(modifier = modifier) {
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = index == selectedIndex,
                onClick = { onSelect(index) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size, baseShape = AppShapes.medium),
                modifier = focusRing(),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = colors.primaryContainer,
                    activeContentColor = colors.onPrimaryContainer,
                    activeBorderColor = colors.outline,
                    inactiveContainerColor = colors.surface,
                    inactiveContentColor = colors.onSurface,
                    inactiveBorderColor = colors.outline,
                ),
                icon = {},
                label = { Text(text = option, maxLines = 1, style = AppTheme.typography.label) },
            )
        }
    }
}

/** Slider with its [label] and formatted value, such as "−3.5°", above the track. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ValueSlider(
    label: String,
    valueText: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val colors = AppTheme.colors
    val span = valueRange.endInclusive - valueRange.start
    val valueFraction = (value.coerceIn(valueRange) - valueRange.start) / span
    val originFraction = (0f.coerceIn(valueRange) - valueRange.start) / span
    val state = remember(valueRange) { SliderState(value, 0, valueRange) }
    state.value = value
    Column(modifier = modifier) {
        Row(modifier = Modifier.clearAndSetSemantics {}, verticalAlignment = Alignment.CenterVertically) {
            Text(text = label, modifier = Modifier.weight(1f), color = colors.onSurface, style = AppTheme.typography.label)
            Text(text = valueText, color = colors.onSurfaceVariant, style = AppTheme.typography.data)
        }
        Slider(
            state = state,
            onValueChange = onValueChange,
            modifier = Modifier.semantics {
                contentDescription = label
                stateDescription = valueText
            },
            onValueChangeFinished = onValueChangeFinished,
            thumb = {
                Box(
                    modifier = Modifier
                        .then(focusRing(CircleShape))
                        .size(20.dp)
                        .shadow(AppElevation.low, CircleShape)
                        .background(colors.surface, CircleShape)
                        .border(2.dp, colors.primary, CircleShape),
                )
            },
            track = {
                Canvas(modifier = Modifier.fillMaxWidth().height(4.dp)) {
                    val radius = CornerRadius(size.height / 2)
                    drawRoundRect(colors.outline, cornerRadius = radius, alpha = 0.5f)
                    val from = minOf(valueFraction, originFraction) * size.width
                    val to = maxOf(valueFraction, originFraction) * size.width
                    drawRoundRect(colors.primary, Offset(from, 0f), Size(to - from, size.height), radius)
                }
            },
        )
    }
}

@Preview(name = "Switch on and off")
@Composable
private fun SwitchPreview() = PreviewSurface {
    SwitchRow("Sync to Google Drive", checked = true, onCheckedChange = {})
    SwitchRow("Crash reports", checked = false, onCheckedChange = {}, description = "Documents and names are never sent.")
}

@Preview(name = "Switch disabled")
@Composable
private fun SwitchDisabledPreview() = PreviewSurface {
    SwitchRow("Sync to Google Drive", checked = false, onCheckedChange = {}, enabled = false)
}

@Preview(name = "Radio")
@Composable
private fun RadioPreview() = PreviewSurface {
    RadioRow("Last modified", selected = true, onClick = {})
    RadioRow("Name", selected = false, onClick = {})
}

@Preview(name = "Checkbox")
@Composable
private fun CheckboxPreview() = PreviewSurface {
    CheckboxRow("Page 2", checked = true, onCheckedChange = {})
    CheckboxRow("Page 3", checked = false, onCheckedChange = {})
}

@Preview(name = "Segmented")
@Composable
private fun SegmentedPreview() = PreviewSurface { SegmentedControl(listOf("PDF", "Images"), selectedIndex = 0, onSelect = {}) }

@Preview(name = "Slider around zero")
@Composable
private fun SliderPreview() = PreviewSurface { ValueSlider("Fine rotation", "−3.5°", -3.5f, {}, -15f..15f) }

@Preview(name = "Slider from the start")
@Composable
private fun SliderStartPreview() = PreviewSurface { ValueSlider("Quality", "80%", 80f, {}, 0f..100f) }

@Preview(name = "Dark")
@Composable
private fun DarkPreview() = PreviewSurface(darkTheme = true) {
    SwitchRow("Sync to Google Drive", checked = true, onCheckedChange = {})
    SwitchRow("Crash reports", checked = false, onCheckedChange = {})
    RadioRow("Last modified", selected = true, onClick = {})
    CheckboxRow("Page 2", checked = true, onCheckedChange = {})
    SegmentedControl(listOf("PDF", "Images"), selectedIndex = 1, onSelect = {})
    ValueSlider("Fine rotation", "4.0°", 4f, {}, -15f..15f)
}
