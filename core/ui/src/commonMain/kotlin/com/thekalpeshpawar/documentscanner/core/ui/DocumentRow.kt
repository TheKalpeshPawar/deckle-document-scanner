package com.thekalpeshpawar.documentscanner.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppProgressBar
import com.thekalpeshpawar.documentscanner.core.designsystem.component.GroupCard
import com.thekalpeshpawar.documentscanner.core.designsystem.component.MissingPageImage
import com.thekalpeshpawar.documentscanner.core.designsystem.component.PageFrame
import com.thekalpeshpawar.documentscanner.core.designsystem.component.RowDivider
import com.thekalpeshpawar.documentscanner.core.designsystem.component.ThumbnailSizes
import com.thekalpeshpawar.documentscanner.core.designsystem.icon.AppIcons
import com.thekalpeshpawar.documentscanner.core.designsystem.preview.PreviewSurface
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSpacing
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.forScriptOf
import com.thekalpeshpawar.documentscanner.core.model.sync.Badge
import com.thekalpeshpawar.documentscanner.core.ui.resources.Res
import com.thekalpeshpawar.documentscanner.core.ui.resources.download
import com.thekalpeshpawar.documentscanner.core.ui.resources.draft
import com.thekalpeshpawar.documentscanner.core.ui.resources.on_google_drive
import com.thekalpeshpawar.documentscanner.core.ui.resources.on_this_device
import com.thekalpeshpawar.documentscanner.core.ui.resources.page_count
import com.thekalpeshpawar.documentscanner.core.ui.resources.sync_off
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Small icons showing where copies of a document exist. */
@Composable
fun LocationIcons(badges: Set<Badge>, modifier: Modifier = Modifier, tint: Color = AppTheme.colors.onSurfaceVariant) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        if (Badge.LOCAL in badges) {
            Icon(AppIcons.Smartphone, stringResource(Res.string.on_this_device), Modifier.size(16.dp), tint)
        }
        if (Badge.CLOUD in badges) {
            Icon(AppIcons.Cloud, stringResource(Res.string.on_google_drive), Modifier.size(16.dp), tint)
        }
        if (Badge.SYNC_OFF in badges) {
            Icon(AppIcons.CloudOff, stringResource(Res.string.sync_off), Modifier.size(16.dp), tint)
        }
    }
}

/**
 * One document of a list. [date] is the formatted time of the last change, such as "14m ago".
 * [isDownloading] is true while its Drive copy downloads, and [downloadProgress] from 0 to 1 when it is known.
 * [isDraft] adds a pencil icon. [thumbnail] draws the first page.
 */
@Composable
fun DocumentRow(
    name: String,
    pageCount: Int,
    date: String,
    badges: Set<Badge>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    downloadProgress: Float? = null,
    isDownloading: Boolean = false,
    isDraft: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    thumbnail: @Composable BoxScope.() -> Unit,
) {
    val colors = AppTheme.colors
    val isCloudOnly = Badge.LOCAL !in badges
    val content = if (selected) colors.onPrimaryContainer else colors.onSurface
    val secondary = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant
    Row(
        modifier = modifier
            .background(if (selected) colors.primaryContainer else colors.surface)
            .combinedClickable(onLongClick = onLongClick, onClick = onClick)
            .semantics { this.selected = selected }
            .fillMaxWidth()
            .heightIn(min = 88.dp)
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PageFrame(
            modifier = Modifier.size(ThumbnailSizes.row).alpha(if (isCloudOnly) 0.55f else 1f),
            image = thumbnail,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = name,
                color = content,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
                style = AppTheme.typography.titleSmall.forScriptOf(name),
            )
            Text(
                text = pluralStringResource(Res.plurals.page_count, pageCount, pageCount.toGroupedString()) + " · " + date,
                color = secondary,
                maxLines = 1,
                style = AppTheme.typography.data,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                if (isDraft) Icon(AppIcons.Pencil, stringResource(Res.string.draft), Modifier.size(16.dp), secondary)
                LocationIcons(badges = badges, tint = secondary)
            }
            if (isDownloading || downloadProgress != null) AppProgressBar(progress = downloadProgress)
        }
        if (isCloudOnly) {
            Icon(AppIcons.CloudDownload, contentDescription = stringResource(Res.string.download), tint = secondary)
        } else {
            Icon(AppIcons.ChevronRight, contentDescription = null, tint = secondary)
        }
    }
}

@Preview(name = "All kinds of rows")
@Composable
private fun RowsPreview() = PreviewSurface { SampleRows() }

@Preview(name = "Dark")
@Composable
private fun DarkPreview() = PreviewSurface(darkTheme = true) { SampleRows() }

@Preview(name = "Long and Hindi names", widthDp = 320)
@Composable
private fun LongNamePreview() = PreviewSurface {
    DocumentRow("Tax assessment and supporting statements", 1250, "31 Dec 2099", setOf(Badge.LOCAL), onClick = {}) {}
    DocumentRow("बिजली बिल मार्च २०२६", 2, "Yesterday", setOf(Badge.LOCAL, Badge.CLOUD), onClick = {}) {}
}

@Preview(name = "Draft")
@Composable
private fun DraftPreview() = PreviewSurface {
    DocumentRow("Electricity bill March", 2, "14m ago", setOf(Badge.LOCAL, Badge.CLOUD), onClick = {}, isDraft = true) {}
}

@Preview(name = "Downloading")
@Composable
private fun DownloadingPreview() = PreviewSurface {
    DocumentRow("Degree certificate", 1, "18 Nov", setOf(Badge.CLOUD), onClick = {}, downloadProgress = 0.62f) {}
}

@Composable
private fun SampleRows() {
    GroupCard {
        DocumentRow("Electricity bill March", 2, "14m ago", setOf(Badge.LOCAL, Badge.CLOUD), onClick = {}) {}
        RowDivider()
        DocumentRow("GST invoice 2026-114", 1, "22 Dec", setOf(Badge.LOCAL), onClick = {}, selected = true) {}
        RowDivider()
        DocumentRow("Degree certificate", 1, "18 Nov", setOf(Badge.CLOUD), onClick = {}) {}
        RowDivider()
        DocumentRow("Rent agreement", 8, "04 Oct", setOf(Badge.LOCAL), onClick = {}) { MissingPageImage() }
    }
}
