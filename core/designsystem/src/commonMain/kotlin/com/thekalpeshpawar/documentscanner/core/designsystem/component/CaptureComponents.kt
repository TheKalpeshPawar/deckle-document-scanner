package com.thekalpeshpawar.documentscanner.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.thekalpeshpawar.documentscanner.core.designsystem.icon.AppIcons
import com.thekalpeshpawar.documentscanner.core.designsystem.preview.PreviewSurface
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.Res
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.take_photo
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppShapes
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSizes
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSpacing
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

/** Camera button that takes a photo. */
@Composable
fun ShutterButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val label = stringResource(Res.string.take_photo)
    val signal = AppTheme.colors.signal
    val ring = if (enabled) signal else AppTheme.colors.outline
    Box(modifier = modifier.border(2.dp, ring, RoundedCornerShape(10.dp)).padding(6.dp)) {
        FilledIconButton(
            onClick = onClick,
            modifier = focusRing(RoundedCornerShape(10.dp)).size(72.dp).semantics { contentDescription = label },
            enabled = enabled,
            shape = AppShapes.large,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = signal,
                contentColor = AppTheme.colors.onSignal,
                disabledContainerColor = AppTheme.colors.onSurface.copy(alpha = 0.12f),
                disabledContentColor = AppTheme.colors.onSurface.copy(alpha = 0.38f),
            ),
        ) {
            Icon(painter = AppIcons.Camera, contentDescription = null, modifier = Modifier.size(32.dp))
        }
    }
}

/** Position of a crop handle on the page outline. */
enum class CropHandleKind(internal val markSize: DpSize) {
    /** At one of the four corners. */
    CORNER(DpSize(24.dp, 24.dp)),

    /** In the middle of the top or bottom edge. */
    HORIZONTAL_EDGE(DpSize(28.dp, 10.dp)),

    /** In the middle of the left or right edge. */
    VERTICAL_EDGE(DpSize(10.dp, 28.dp)),
}

/** Mark the user drags to adjust the crop, centred in a 48dp target; [active] while dragged. */
@Composable
fun CropHandle(kind: CropHandleKind, modifier: Modifier = Modifier, active: Boolean = false) {
    val signal = AppTheme.colors.signal
    val outline = AppTheme.colors.viewfinder
    Canvas(modifier = focusRing().then(modifier).size(AppSizes.touch)) {
        val mark = kind.markSize.toSize()
        if (active) drawMark(signal.copy(alpha = 0.45f), mark, spread = 6.dp.toPx())
        drawMark(outline, mark, spread = 2.dp.toPx())
        drawMark(signal, mark, spread = 0f)
    }
}

private fun DrawScope.drawMark(color: Color, mark: Size, spread: Float) {
    val size = Size(mark.width + 2 * spread, mark.height + 2 * spread)
    drawRoundRect(
        color = color,
        topLeft = Offset(center.x - size.width / 2, center.y - size.height / 2),
        size = size,
        cornerRadius = CornerRadius(2.dp.toPx() + spread),
    )
}

/** Area that accepts dropped files; [isDragging] while files hover over it. [action] offers another way to choose them. */
@Composable
fun DropZone(
    text: String,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    isDragging: Boolean = false,
    action: @Composable () -> Unit,
) {
    val colors = AppTheme.colors
    Surface(
        modifier = modifier,
        shape = AppShapes.medium,
        color = if (isDragging) colors.signal.copy(alpha = 0.06f).compositeOver(colors.surface) else colors.surface,
        contentColor = colors.onSurfaceVariant,
        border = BorderStroke(2.dp, if (isDragging) colors.signal else colors.outline.copy(alpha = 0.7f)),
    ) {
        Column(
            modifier = Modifier.heightIn(min = 160.dp).padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(AppIcons.ImagePlus, contentDescription = null, modifier = Modifier.size(40.dp))
            Text(text = text, color = colors.onSurface, textAlign = TextAlign.Center, style = AppTheme.typography.titleSmall)
            if (supportingText != null) {
                Text(text = supportingText, textAlign = TextAlign.Center, style = AppTheme.typography.body)
            }
            action()
        }
    }
}

@Preview(name = "Shutter")
@Composable
private fun ShutterPreview() = PreviewSurface { ShutterButton(onClick = {}) }

@Preview(name = "Shutter, disabled")
@Composable
private fun ShutterDisabledPreview() = PreviewSurface { ShutterButton(onClick = {}, enabled = false) }

@Preview(name = "Crop handles")
@Composable
private fun HandlesPreview() = PreviewSurface {
    Row(modifier = Modifier.background(AppTheme.colors.viewfinder)) {
        CropHandleKind.entries.forEach { CropHandle(it) }
        CropHandle(CropHandleKind.CORNER, active = true)
    }
}

@Preview(name = "Drop zone")
@Composable
private fun DropZonePreview() = PreviewSurface {
    DropZone("Drop images here", Modifier.fillMaxWidth(), "JPG, PNG, WebP or BMP.") { AppButton("Choose images", onClick = {}) }
}

@Preview(name = "Drop zone, dragging, dark")
@Composable
private fun DropZoneDraggingPreview() = PreviewSurface(darkTheme = true) {
    DropZone("Drop to add 3 images", Modifier.fillMaxWidth(), "They are added after page 3", isDragging = true) {
        AppButton("Choose images", onClick = {})
    }
}
