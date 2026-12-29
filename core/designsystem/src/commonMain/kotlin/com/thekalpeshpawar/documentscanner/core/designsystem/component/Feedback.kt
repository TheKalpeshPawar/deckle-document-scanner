package com.thekalpeshpawar.documentscanner.core.designsystem.component

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.thekalpeshpawar.documentscanner.core.designsystem.icon.AppIcons
import com.thekalpeshpawar.documentscanner.core.designsystem.preview.PreviewSurface
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppElevation
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppShapes
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSizes
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSpacing
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.forScriptOf

/** Meaning of a [Callout]. */
enum class CalloutKind { INFO, WARNING, ERROR, SUCCESS }

/** Message about a lasting condition, shown in the screen until the condition ends. */
@Composable
fun Callout(
    kind: CalloutKind,
    title: String,
    modifier: Modifier = Modifier,
    body: String? = null,
    icon: Painter = kind.defaultIcon(),
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    val colors = AppTheme.colors
    val (container, content) = when (kind) {
        CalloutKind.INFO -> colors.infoContainer to colors.onInfoContainer
        CalloutKind.WARNING -> colors.warningContainer to colors.onWarningContainer
        CalloutKind.ERROR -> colors.errorContainer to colors.onErrorContainer
        CalloutKind.SUCCESS -> colors.successContainer to colors.onSuccessContainer
    }
    Surface(
        modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        shape = AppShapes.medium,
        color = container,
        contentColor = content,
    ) {
        Row(
            modifier = Modifier.padding(start = AppSpacing.lg, end = AppSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.padding(top = AppSpacing.md).size(AppSizes.iconSmall))
            Column(modifier = Modifier.weight(1f).padding(vertical = AppSpacing.md)) {
                Text(text = title, style = AppTheme.typography.label)
                if (body != null) Text(text = body, style = AppTheme.typography.bodySmall)
            }
            if (actionLabel != null) InheritedTextButton(text = actionLabel, onClick = onAction)
        }
    }
}

@Composable
private fun CalloutKind.defaultIcon(): Painter = when (this) {
    CalloutKind.INFO -> AppIcons.Info
    CalloutKind.WARNING -> AppIcons.TriangleAlert
    CalloutKind.ERROR -> AppIcons.CircleAlert
    CalloutKind.SUCCESS -> AppIcons.CircleCheck
}

/** Shows the snackbars of [hostState] in the app's style. */
@Composable
fun AppSnackbarHost(hostState: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(hostState = hostState, modifier = modifier) { data ->
        AppSnackbar(
            message = data.visuals.message,
            actionLabel = data.visuals.actionLabel,
            onAction = data::performAction,
        )
    }
}

/** Short message about something that just happened, with at most one action. */
@Composable
internal fun AppSnackbar(message: String, actionLabel: String?, onAction: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    Snackbar(
        modifier = modifier.padding(AppSpacing.lg).widthIn(max = 560.dp),
        action = actionLabel?.let { { InheritedTextButton(it, onAction, color = colors.inversePrimary) } },
        shape = AppShapes.medium,
        containerColor = colors.inverseSurface,
        contentColor = colors.onInverseSurface,
    ) {
        Text(text = message, style = AppTheme.typography.bodySmall.forScriptOf(message))
    }
}

/** Thin progress bar; [progress] from 0 to 1, or null while the amount is unknown. */
@Composable
fun AppProgressBar(modifier: Modifier = Modifier, progress: Float? = null) {
    val barModifier = modifier.fillMaxWidth().height(4.dp)
    if (progress == null) {
        LinearProgressIndicator(
            modifier = barModifier,
            color = AppTheme.colors.primary,
            trackColor = AppTheme.colors.surfaceContainer,
            strokeCap = StrokeCap.Butt,
            gapSize = 0.dp,
        )
    } else {
        LinearProgressIndicator(
            progress = { progress },
            modifier = barModifier,
            color = AppTheme.colors.primary,
            trackColor = AppTheme.colors.surfaceContainer,
            strokeCap = StrokeCap.Butt,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
    }
}

/** Shimmering placeholder for content that is loading; size it with [modifier]. */
@Composable
fun SkeletonBlock(modifier: Modifier = Modifier) {
    val base = AppTheme.colors.surfaceContainer
    val highlight = AppTheme.colors.surface.copy(alpha = 0.6f)
    val transition = rememberInfiniteTransition()
    val position by transition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1400), RepeatMode.Restart),
    )
    Box(
        modifier = modifier.clip(AppShapes.small).drawBehind {
            drawRect(base)
            drawRect(
                Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, highlight, Color.Transparent),
                    startX = position * size.width,
                    endX = (position + 1f) * size.width,
                ),
            )
        },
    )
}

/** Centred message that stands in for a screen's content when it is empty or can't be shown. */
@Composable
fun MessageState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    art: @Composable () -> Unit = {},
    action: @Composable () -> Unit = {},
) {
    Column(
        modifier = modifier.padding(horizontal = AppSpacing.xxl, vertical = AppSpacing.xxxl),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        art()
        Text(
            text = title,
            color = AppTheme.colors.onSurface,
            textAlign = TextAlign.Center,
            style = AppTheme.typography.title,
        )
        Text(
            text = body,
            modifier = Modifier.widthIn(max = 320.dp),
            color = AppTheme.colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            style = AppTheme.typography.body,
        )
        action()
    }
}

/** Large icon for a [MessageState]. */
@Composable
fun MessageIcon(icon: Painter, modifier: Modifier = Modifier) {
    Icon(icon, contentDescription = null, modifier = modifier.size(32.dp), tint = AppTheme.colors.onSurfaceVariant)
}

@Preview(name = "Callout, info with action")
@Composable
private fun InfoPreview() = PreviewSurface {
    Callout(
        kind = CalloutKind.INFO,
        title = "4 documents are only on this device",
        body = "Sync them to Google Drive to open them elsewhere.",
        icon = AppIcons.CloudOff,
        actionLabel = "Sync all",
    )
}

@Preview(name = "Callout, warning")
@Composable
private fun WarningPreview() = PreviewSurface {
    Callout(CalloutKind.WARNING, "Processing will take about 3 min", body = "You can keep adding pages.")
}

@Preview(name = "Callout, error")
@Composable
private fun ErrorPreview() = PreviewSurface {
    Callout(CalloutKind.ERROR, "Couldn't recognise text on this page", actionLabel = "Try again")
}

@Preview(name = "Callout, success")
@Composable
private fun SuccessPreview() = PreviewSurface { Callout(CalloutKind.SUCCESS, "Up to date", body = "Synced at 14:05.") }

@Preview(name = "Callouts, dark")
@Composable
private fun CalloutsDarkPreview() = PreviewSurface(darkTheme = true) {
    CalloutKind.entries.forEach { Callout(it, "Up to date", body = "Synced at 14:05.", actionLabel = "Open") }
}

@Preview(name = "Snackbar with action")
@Composable
private fun SnackbarPreview() = PreviewSurface { AppSnackbar("Page 2 deleted", "Undo", onAction = {}) }

@Preview(name = "Snackbar, message only, dark")
@Composable
private fun SnackbarDarkPreview() = PreviewSurface(darkTheme = true) {
    AppSnackbar("2 files weren't images and were skipped", null, onAction = {})
}

@Preview(name = "Progress")
@Composable
private fun ProgressPreview() = PreviewSurface { AppProgressBar(progress = 0.72f) }

@Preview(name = "Progress, unknown amount")
@Composable
private fun UnknownProgressPreview() = PreviewSurface { AppProgressBar() }

@Preview(name = "Skeleton")
@Composable
private fun SkeletonPreview() = PreviewSurface { SkeletonBlock(Modifier.size(width = 200.dp, height = 12.dp)) }

@Preview(name = "Message with art and action")
@Composable
private fun MessagePreview() = PreviewSurface {
    MessageState(
        title = "Scan your first document",
        body = "Receipts, bills and IDs become clean, searchable PDFs.",
        art = { ScanPageArt() },
        action = { AppButton("Scan", onClick = {}, style = ButtonStyle.SIGNAL, icon = AppIcons.ScanLine) },
    )
}

@Preview(name = "Message with icon, dark")
@Composable
private fun MessageDarkPreview() = PreviewSurface(darkTheme = true) {
    MessageState(
        title = "This document's images are missing",
        body = "The files are no longer on this device.",
        art = { MessageIcon(AppIcons.ImageOff) },
    )
}
