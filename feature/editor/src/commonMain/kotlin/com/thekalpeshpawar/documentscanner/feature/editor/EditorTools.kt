package com.thekalpeshpawar.documentscanner.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.dp
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppButton
import com.thekalpeshpawar.documentscanner.core.designsystem.component.ButtonStyle
import com.thekalpeshpawar.documentscanner.core.designsystem.component.FilterTile
import com.thekalpeshpawar.documentscanner.core.designsystem.component.RowDivider
import com.thekalpeshpawar.documentscanner.core.designsystem.component.ToolButton
import com.thekalpeshpawar.documentscanner.core.designsystem.icon.AppIcons
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSpacing
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.transform.PageFilter
import com.thekalpeshpawar.documentscanner.core.ui.PagePreviewImage
import com.thekalpeshpawar.documentscanner.core.ui.label
import com.thekalpeshpawar.documentscanner.feature.editor.resources.Res
import com.thekalpeshpawar.documentscanner.feature.editor.resources.apply_to_all
import com.thekalpeshpawar.documentscanner.feature.editor.resources.crop
import com.thekalpeshpawar.documentscanner.feature.editor.resources.delete
import com.thekalpeshpawar.documentscanner.feature.editor.resources.delete_page
import com.thekalpeshpawar.documentscanner.feature.editor.resources.filter
import com.thekalpeshpawar.documentscanner.feature.editor.resources.flip
import com.thekalpeshpawar.documentscanner.feature.editor.resources.flip_horizontal
import com.thekalpeshpawar.documentscanner.feature.editor.resources.flip_vertical
import com.thekalpeshpawar.documentscanner.feature.editor.resources.left
import com.thekalpeshpawar.documentscanner.feature.editor.resources.right
import com.thekalpeshpawar.documentscanner.feature.editor.resources.rotate_left
import com.thekalpeshpawar.documentscanner.feature.editor.resources.rotate_right
import org.jetbrains.compose.resources.stringResource

/** The tools below the page on narrow windows, with the filters above them while they are open. */
@Composable
internal fun ToolStrip(
    current: EditorPageUi,
    isFilterOpen: Boolean,
    thumbnail: suspend (Page) -> ImageBitmap?,
    onAction: (EditorAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.background(AppTheme.colors.surface)) {
        RowDivider()
        if (isFilterOpen) {
            Row(modifier = Modifier.padding(start = AppSpacing.lg, end = AppSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                FilterHeading(Modifier.weight(1f))
                AppButton(stringResource(Res.string.apply_to_all), { onAction(EditorAction.OnApplyToAllClick) }, style = ButtonStyle.TEXT)
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = AppSpacing.md),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                FilterTiles(current.page, thumbnail, onAction)
            }
        }
        Row(modifier = Modifier.fillMaxWidth().padding(AppSpacing.xs), horizontalArrangement = Arrangement.SpaceEvenly) {
            ToolButton(AppIcons.Crop, stringResource(Res.string.crop), { onAction(EditorAction.OnCropClick) })
            ToolButton(AppIcons.RotateCcw, stringResource(Res.string.left), { onAction(EditorAction.OnRotateClick(clockwise = false)) })
            ToolButton(AppIcons.RotateCw, stringResource(Res.string.right), { onAction(EditorAction.OnRotateClick(clockwise = true)) })
            FlipMenu(onAction) { open -> ToolButton(AppIcons.FlipHorizontal2, stringResource(Res.string.flip), open) }
            ToolButton(
                icon = AppIcons.WandSparkles,
                label = stringResource(Res.string.filter),
                onClick = { onAction(EditorAction.OnFilterToolClick) },
                active = isFilterOpen,
            )
            ToolButton(AppIcons.Trash2, stringResource(Res.string.delete), { onAction(EditorAction.OnDeletePageClick(current.id)) })
        }
    }
}

/** The tools and filters beside the page on wide windows. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ToolPanel(
    current: EditorPageUi,
    thumbnail: suspend (Page) -> ImageBitmap?,
    onAction: (EditorAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .width(288.dp)
            .fillMaxHeight()
            .background(AppTheme.colors.surface)
            .verticalScroll(rememberScrollState())
            .padding(AppSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
        PanelButton(AppIcons.Crop, stringResource(Res.string.crop)) { onAction(EditorAction.OnCropClick) }
        PanelButton(AppIcons.RotateCcw, stringResource(Res.string.rotate_left)) { onAction(EditorAction.OnRotateClick(clockwise = false)) }
        PanelButton(AppIcons.RotateCw, stringResource(Res.string.rotate_right)) { onAction(EditorAction.OnRotateClick(clockwise = true)) }
        FlipMenu(onAction) { open -> PanelButton(AppIcons.FlipHorizontal2, stringResource(Res.string.flip), open) }
        PanelButton(AppIcons.Trash2, stringResource(Res.string.delete_page)) { onAction(EditorAction.OnDeletePageClick(current.id)) }
        FilterHeading(Modifier.padding(top = AppSpacing.md))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            FilterTiles(current.page, thumbnail, onAction)
        }
        PanelButton(null, stringResource(Res.string.apply_to_all)) { onAction(EditorAction.OnApplyToAllClick) }
    }
}

@Composable
private fun PanelButton(icon: Painter?, label: String, onClick: () -> Unit) {
    AppButton(label, onClick, Modifier.fillMaxWidth(), style = ButtonStyle.OUTLINE, icon = icon)
}

@Composable
private fun FilterHeading(modifier: Modifier = Modifier) {
    Text(stringResource(Res.string.filter), modifier, color = AppTheme.colors.onSurface, style = AppTheme.typography.titleSmall)
}

/** One tile for each filter, drawn with the page [page]. */
@Composable
private fun FilterTiles(page: Page, thumbnail: suspend (Page) -> ImageBitmap?, onAction: (EditorAction) -> Unit) {
    PageFilter.entries.forEach { filter ->
        FilterTile(
            label = stringResource(filter.label),
            selected = page.transform.filter == filter,
            onClick = { onAction(EditorAction.OnFilterClick(filter)) },
        ) {
            PagePreviewImage(page.copy(transform = page.transform.copy(filter = filter)), thumbnail)
        }
    }
}

/** Opens the two ways to flip a page below [button], which receives the function that opens them. */
@Composable
private fun FlipMenu(onAction: (EditorAction) -> Unit, button: @Composable (open: () -> Unit) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        button { isOpen = true }
        DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            listOf(Res.string.flip_horizontal to true, Res.string.flip_vertical to false).forEach { (label, horizontal) ->
                DropdownMenuItem(
                    text = { Text(stringResource(label), style = AppTheme.typography.body) },
                    onClick = {
                        isOpen = false
                        onAction(EditorAction.OnFlipClick(horizontal))
                    },
                )
            }
        }
    }
}
