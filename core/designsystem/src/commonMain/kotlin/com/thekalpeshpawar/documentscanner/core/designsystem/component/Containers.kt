package com.thekalpeshpawar.documentscanner.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.thekalpeshpawar.documentscanner.core.designsystem.icon.AppIcons
import com.thekalpeshpawar.documentscanner.core.designsystem.preview.PreviewSurface
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppShapes
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSpacing
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.forScriptOf

/** Bar at the top of a screen; [subtitle] holds small content below the title, such as location icons. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppTopBar(
    title: String,
    modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = {},
    subtitle: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = AppTheme.colors
    val style = if (subtitle == null) AppTheme.typography.title else AppTheme.typography.titleSmall
    Column(modifier = modifier) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = title,
                        modifier = Modifier.semantics { heading() },
                        overflow = TextOverflow.Ellipsis,
                        maxLines = 1,
                        style = style.forScriptOf(title),
                    )
                    subtitle?.invoke()
                }
            },
            navigationIcon = navigationIcon,
            actions = actions,
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = colors.surface,
                scrolledContainerColor = colors.surface,
                titleContentColor = colors.onSurface,
                navigationIconContentColor = colors.onSurfaceVariant,
                actionIconContentColor = colors.onSurfaceVariant,
            ),
        )
        RowDivider()
    }
}

/** Bordered card that groups rows, with an optional [title]. */
@Composable
fun GroupCard(modifier: Modifier = Modifier, title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = AppShapes.medium,
        colors = CardDefaults.cardColors(containerColor = AppTheme.colors.surface, contentColor = AppTheme.colors.onSurface),
        border = BorderStroke(1.dp, AppTheme.colors.outlineVariant),
    ) {
        if (title != null) {
            Text(
                text = title,
                modifier = Modifier
                    .padding(start = AppSpacing.lg, top = AppSpacing.md, end = AppSpacing.lg)
                    .semantics { heading() },
                color = AppTheme.colors.onSurfaceVariant,
                style = AppTheme.typography.label,
            )
        }
        content()
    }
}

/** Thin line between rows. */
@Composable
fun RowDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier = modifier, thickness = 1.dp, color = AppTheme.colors.outlineVariant)
}

/** Row that shows a setting or opens another screen; not clickable when [onClick] is null. */
@Composable
fun SettingRow(
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
    val clickModifier = if (onClick == null) Modifier else focusRing().clickable(role = Role.Button, onClick = onClick)
    Row(
        modifier = modifier
            .then(clickModifier)
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowText(title = title, description = description, modifier = Modifier.weight(1f))
        trailing()
    }
}

/** Title and optional description of a row. */
@Composable
internal fun RowText(title: String, description: String?, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = title, color = AppTheme.colors.onSurface, style = AppTheme.typography.body)
        if (description != null) {
            Text(text = description, color = AppTheme.colors.onSurfaceVariant, style = AppTheme.typography.bodySmall)
        }
    }
}

@Preview(name = "Top bar")
@Composable
private fun TopBarPreview() = PreviewSurface {
    AppTopBar("Deckle", actions = { AppIconButton(AppIcons.Settings, "Settings", onClick = {}) })
}

@Preview(name = "Top bar, long title and subtitle", widthDp = 320)
@Composable
private fun TopBarLongPreview() = PreviewSurface {
    AppTopBar(
        title = "Tax assessment and supporting statements 2025",
        navigationIcon = { AppIconButton(AppIcons.ArrowLeft, "Back", onClick = {}) },
        subtitle = { Text("Synced 14:05", style = AppTheme.typography.dataSmall) },
        actions = { AppButton("Export", onClick = {}) },
    )
}

@Preview(name = "Group with rows")
@Composable
private fun GroupPreview() = PreviewSurface { SampleGroup() }

@Preview(name = "Group, dark")
@Composable
private fun GroupDarkPreview() = PreviewSurface(darkTheme = true) {
    AppTopBar("Settings", navigationIcon = { AppIconButton(AppIcons.ArrowLeft, "Back", onClick = {}) })
    SampleGroup()
}

@Composable
private fun SampleGroup() {
    GroupCard(title = "Preferences") {
        SettingRow(
            title = "Default filter",
            description = "Original",
            onClick = {},
            trailing = { Icon(AppIcons.ChevronRight, contentDescription = null, tint = AppTheme.colors.onSurfaceVariant) },
        )
        RowDivider()
        SettingRow(title = "Version", trailing = { Text("0.1.0 (1)", style = AppTheme.typography.data) })
    }
}
