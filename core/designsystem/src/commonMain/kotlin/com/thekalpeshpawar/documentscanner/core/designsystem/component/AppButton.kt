package com.thekalpeshpawar.documentscanner.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.thekalpeshpawar.documentscanner.core.designsystem.icon.AppIcons
import com.thekalpeshpawar.documentscanner.core.designsystem.preview.PreviewSurface
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.Res
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.loading
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppElevation
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppShapes
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSizes
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSpacing
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

/** Emphasis of an [AppButton]. */
enum class ButtonStyle {
    /** The main action of a view. */
    PRIMARY,

    /** The Scan action only. */
    SIGNAL,

    /** A secondary action. */
    OUTLINE,

    /** A low-emphasis action. */
    TEXT,

    /** Confirms a destructive action in a dialog. */
    DANGER,

    /** Starts a destructive action. */
    DANGER_TEXT,
}

/** Button with a label and optional [icon]; [loading] keeps its width and ignores clicks. */
@Composable
fun AppButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: ButtonStyle = ButtonStyle.PRIMARY,
    icon: Painter? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val colors = AppTheme.colors
    val container = when (style) {
        ButtonStyle.PRIMARY -> colors.primary
        ButtonStyle.SIGNAL -> colors.signal
        ButtonStyle.DANGER -> colors.error
        ButtonStyle.OUTLINE, ButtonStyle.TEXT, ButtonStyle.DANGER_TEXT -> Color.Transparent
    }
    val content = when (style) {
        ButtonStyle.PRIMARY -> colors.onPrimary
        ButtonStyle.SIGNAL -> colors.onSignal
        ButtonStyle.DANGER -> colors.onError
        ButtonStyle.OUTLINE, ButtonStyle.TEXT -> colors.primary
        ButtonStyle.DANGER_TEXT -> colors.error
    }
    val isFilled = container != Color.Transparent
    val hasNoBox = style == ButtonStyle.TEXT || style == ButtonStyle.DANGER_TEXT
    val loadingLabel = stringResource(Res.string.loading)
    Button(
        onClick = { if (!loading) onClick() },
        modifier = modifier
            .then(focusRing())
            .heightIn(min = AppSizes.control)
            .semantics { if (loading) stateDescription = loadingLabel },
        enabled = enabled,
        shape = AppShapes.medium,
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = if (isFilled) colors.onSurface.copy(alpha = 0.12f) else Color.Transparent,
            disabledContentColor = colors.onSurface.copy(alpha = 0.38f),
        ),
        elevation = null,
        border = if (style == ButtonStyle.OUTLINE) {
            BorderStroke(1.dp, if (enabled) colors.outline else colors.onSurface.copy(alpha = 0.12f))
        } else {
            null
        },
        contentPadding = PaddingValues(horizontal = if (hasNoBox) AppSpacing.md else AppSpacing.xl, vertical = AppSpacing.sm),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Row(
                modifier = Modifier.alpha(if (loading) 0f else 1f),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(AppSizes.iconSmall))
                Text(text = text, style = AppTheme.typography.label)
            }
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = LocalContentColor.current,
                    trackColor = Color.Transparent,
                    strokeWidth = 2.dp,
                )
            }
        }
    }
}

/** Text button in the content colour of its container, for actions in callouts and snackbars. */
@Composable
internal fun InheritedTextButton(text: String, onClick: () -> Unit, color: Color = LocalContentColor.current) {
    TextButton(
        onClick = onClick,
        modifier = focusRing(),
        shape = AppShapes.medium,
        colors = ButtonDefaults.textButtonColors(contentColor = color),
        contentPadding = PaddingValues(horizontal = AppSpacing.md),
    ) {
        Text(text = text, style = AppTheme.typography.label)
    }
}

/** Square button showing only [icon]; [contentDescription] names the action. */
@Composable
fun AppIconButton(
    icon: Painter,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier.then(focusRing()).size(AppSizes.touch),
        enabled = enabled,
        shape = AppShapes.medium,
        colors = IconButtonDefaults.iconButtonColors(
            contentColor = AppTheme.colors.onSurfaceVariant,
            disabledContentColor = AppTheme.colors.onSurface.copy(alpha = 0.38f),
        ),
    ) {
        Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(AppSizes.icon))
    }
}

/** Floating button for the main action of a screen. */
@Composable
fun AppFloatingButton(text: String, icon: Painter, onClick: () -> Unit, modifier: Modifier = Modifier) {
    ExtendedFloatingActionButton(
        onClick = onClick,
        modifier = modifier.then(focusRing()),
        shape = AppShapes.medium,
        containerColor = AppTheme.colors.signal,
        contentColor = AppTheme.colors.onSignal,
        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = AppElevation.medium),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(AppSizes.iconSmall))
        Text(
            text = text,
            modifier = Modifier.padding(start = AppSpacing.sm),
            style = AppTheme.typography.label,
        )
    }
}

/** Compact outlined button that shows the current sort order. */
@Composable
fun SortButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        modifier = modifier.then(focusRing()),
        shape = AppShapes.medium,
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = AppTheme.colors.onSurface),
        elevation = null,
        border = BorderStroke(1.dp, AppTheme.colors.outline),
        contentPadding = PaddingValues(horizontal = AppSpacing.md),
    ) {
        Icon(AppIcons.ArrowUpDown, contentDescription = null, modifier = Modifier.size(AppSizes.iconSmall))
        Text(text = text, modifier = Modifier.padding(start = AppSpacing.sm), style = AppTheme.typography.label)
    }
}

@Preview(name = "Primary")
@Composable
private fun PrimaryPreview() = PreviewSurface { AppButton("Export PDF", onClick = {}) }

@Preview(name = "Signal with icon")
@Composable
private fun SignalPreview() = PreviewSurface {
    AppButton("Scan", onClick = {}, style = ButtonStyle.SIGNAL, icon = AppIcons.ScanLine)
}

@Preview(name = "Outline")
@Composable
private fun OutlinePreview() = PreviewSurface { AppButton("Share", onClick = {}, style = ButtonStyle.OUTLINE) }

@Preview(name = "Text")
@Composable
private fun TextPreview() = PreviewSurface { AppButton("Sync all", onClick = {}, style = ButtonStyle.TEXT) }

@Preview(name = "Danger")
@Composable
private fun DangerPreview() = PreviewSurface { AppButton("Delete document", onClick = {}, style = ButtonStyle.DANGER) }

@Preview(name = "Danger text")
@Composable
private fun DangerTextPreview() = PreviewSurface { AppButton("Disconnect", onClick = {}, style = ButtonStyle.DANGER_TEXT) }

@Preview(name = "Loading")
@Composable
private fun LoadingPreview() = PreviewSurface { AppButton("Export PDF", onClick = {}, loading = true) }

@Preview(name = "Disabled")
@Composable
private fun DisabledPreview() = PreviewSurface {
    AppButton("Export PDF", onClick = {}, enabled = false)
    AppButton("Share", onClick = {}, style = ButtonStyle.OUTLINE, enabled = false)
}

@Preview(name = "Dark")
@Composable
private fun DarkPreview() = PreviewSurface(darkTheme = true) {
    ButtonStyle.entries.forEach { AppButton("Export PDF", onClick = {}, style = it) }
}

@Preview(name = "Icon button")
@Composable
private fun IconButtonPreview() = PreviewSurface {
    AppIconButton(AppIcons.Settings, contentDescription = "Settings", onClick = {})
    AppIconButton(AppIcons.Settings, contentDescription = "Settings", onClick = {}, enabled = false)
}

@Preview(name = "Floating button")
@Composable
private fun FloatingButtonPreview() = PreviewSurface { AppFloatingButton("Scan", AppIcons.ScanLine, onClick = {}) }

@Preview(name = "Sort button")
@Composable
private fun SortButtonPreview() = PreviewSurface { SortButton("Last modified", onClick = {}) }
