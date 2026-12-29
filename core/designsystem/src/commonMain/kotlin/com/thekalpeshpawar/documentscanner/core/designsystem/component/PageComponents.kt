package com.thekalpeshpawar.documentscanner.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.thekalpeshpawar.documentscanner.core.designsystem.icon.AppIcons
import com.thekalpeshpawar.documentscanner.core.designsystem.preview.PreviewSurface
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.Res
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.add_pages
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.page_number
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.page_options
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppShapes
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSizes
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSpacing
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

/** Sizes of page thumbnails. */
object ThumbnailSizes {
    /** Page strips on phones. */
    val strip = DpSize(44.dp, 58.dp)

    /** Library rows. */
    val row = DpSize(48.dp, 64.dp)

    /** Filter tiles. */
    val filter = DpSize(52.dp, 68.dp)

    /** Page strips on wide windows. */
    val large = DpSize(64.dp, 86.dp)
}

/** White sheet that frames a page image drawn by [image]. */
@Composable
fun PageFrame(modifier: Modifier = Modifier, selected: Boolean = false, image: @Composable BoxScope.() -> Unit) {
    val colors = AppTheme.colors
    Box(
        modifier = modifier
            .clip(AppShapes.small)
            .background(colors.paper)
            .border(if (selected) 2.dp else 1.dp, if (selected) colors.signal else colors.outlineVariant, AppShapes.small),
        contentAlignment = Alignment.Center,
        content = image,
    )
}

/** Stands in for a page image that no longer exists. */
@Composable
fun MissingPageImage(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxSize().background(AppTheme.colors.surfaceContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            AppIcons.ImageOff,
            contentDescription = null,
            modifier = Modifier.size(AppSizes.iconSmall),
            tint = AppTheme.colors.onSurfaceVariant,
        )
    }
}

/**
 * Page of a page strip with its number below. [onOpenMenu] runs on a right click, on request of assistive tools and,
 * unless [handlesLongPress] is false, on a long press.
 */
@Composable
fun PageThumbnail(
    number: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: DpSize = ThumbnailSizes.strip,
    onOpenMenu: (() -> Unit)? = null,
    handlesLongPress: Boolean = true,
    image: @Composable BoxScope.() -> Unit,
) {
    val label = stringResource(Res.string.page_number, number)
    val menuLabel = stringResource(Res.string.page_options)
    Column(
        modifier = modifier
            .then(focusRing())
            .onSecondaryClick(onOpenMenu)
            .combinedClickable(role = Role.Button, onLongClickLabel = menuLabel, onLongClick = onOpenMenu.takeIf { handlesLongPress }, onClick = onClick)
            .semantics {
                contentDescription = label
                this.selected = selected
                if (onOpenMenu != null && !handlesLongPress) {
                    onLongClick(menuLabel) {
                        onOpenMenu()
                        true
                    }
                }
            }
            .widthIn(min = AppSizes.touch),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PageFrame(modifier = Modifier.size(size), selected = selected, image = image)
        Text(
            text = number.toString(),
            modifier = Modifier.clearAndSetSemantics {},
            color = AppTheme.colors.onSurfaceVariant,
            style = AppTheme.typography.dataSmall,
        )
    }
}

/** Runs [action] when the secondary mouse button is pressed. */
fun Modifier.onSecondaryClick(action: (() -> Unit)?): Modifier =
    if (action == null) this else pointerInput(action) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                    event.changes.forEach { it.consume() }
                    action()
                }
            }
        }
    }

/** Tile at the end of a page strip that adds pages. */
@Composable
fun AddPagesTile(onClick: () -> Unit, modifier: Modifier = Modifier, size: DpSize = ThumbnailSizes.strip) {
    OutlinedIconButton(
        onClick = onClick,
        modifier = modifier.then(focusRing(AppShapes.small)).size(size),
        shape = AppShapes.small,
        border = BorderStroke(1.dp, AppTheme.colors.outline),
    ) {
        Icon(AppIcons.Plus, contentDescription = stringResource(Res.string.add_pages), tint = AppTheme.colors.onSurface)
    }
}

/** Filter choice: the page with the filter applied, drawn by [image], above the filter's name. */
@Composable
fun FilterTile(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    image: @Composable BoxScope.() -> Unit,
) {
    val border = if (selected) Modifier.border(2.dp, AppTheme.colors.signal, AppShapes.medium) else Modifier
    Column(
        modifier = modifier
            .then(focusRing())
            .clip(AppShapes.medium)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .then(border)
            .padding(AppSpacing.xs),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PageFrame(modifier = Modifier.size(ThumbnailSizes.filter), image = image)
        Text(text = label, color = AppTheme.colors.onSurface, style = AppTheme.typography.caption)
    }
}

/** Editor tool: an icon above its label. */
@Composable
fun ToolButton(
    icon: Painter,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
) {
    val color = if (active) AppTheme.colors.primary else AppTheme.colors.onSurface
    Column(
        modifier = modifier
            .then(focusRing())
            .clip(AppShapes.medium)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .widthIn(min = AppSizes.touch)
            .padding(horizontal = AppSpacing.xs, vertical = AppSpacing.xs),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(AppSizes.iconSmall), tint = color)
        Text(text = label, color = color, maxLines = 1, style = AppTheme.typography.caption)
    }
}

/** Small label shown over a page or the camera image; [mono] for measured values such as "2 / 4". */
@Composable
fun OverlayLabel(text: String, modifier: Modifier = Modifier, mono: Boolean = false) {
    Text(
        text = text,
        modifier = modifier
            .background(AppTheme.colors.inverseSurface, if (mono) AppShapes.small else AppShapes.medium)
            .padding(horizontal = if (mono) AppSpacing.sm else AppSpacing.md, vertical = if (mono) 2.dp else AppSpacing.xs),
        color = AppTheme.colors.onInverseSurface,
        style = if (mono) AppTheme.typography.dataSmall else AppTheme.typography.bodySmall,
    )
}

@Preview(name = "Page strip")
@Composable
private fun StripPreview() = PreviewSurface { SampleStrip() }

@Preview(name = "Page strip, dark")
@Composable
private fun StripDarkPreview() = PreviewSurface(darkTheme = true) { SampleStrip() }

@Preview(name = "Large thumbnail")
@Composable
private fun LargePreview() = PreviewSurface {
    PageThumbnail(1204, selected = false, onClick = {}, size = ThumbnailSizes.large) { SamplePage() }
}

@Preview(name = "Missing image")
@Composable
private fun MissingPreview() = PreviewSurface { PageThumbnail(1, selected = false, onClick = {}) { MissingPageImage() } }

@Preview(name = "Filter tiles")
@Composable
private fun FilterPreview() = PreviewSurface {
    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
        FilterTile("Original", selected = true, onClick = {}) { SamplePage() }
        FilterTile("Grayscale", selected = false, onClick = {}) { SamplePage() }
    }
}

@Preview(name = "Tools")
@Composable
private fun ToolsPreview() = PreviewSurface {
    Row {
        ToolButton(AppIcons.Crop, "Crop", onClick = {})
        ToolButton(AppIcons.WandSparkles, "Filter", onClick = {}, active = true)
    }
}

@Preview(name = "Overlay labels")
@Composable
private fun OverlayPreview() = PreviewSurface {
    OverlayLabel("Fit the whole page in view")
    OverlayLabel("2 / 4", mono = true)
}

@Composable
private fun SampleStrip() {
    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        repeat(3) { index -> PageThumbnail(index + 1, selected = index == 1, onClick = {}) { SamplePage() } }
        AddPagesTile(onClick = {})
    }
}
