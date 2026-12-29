package com.thekalpeshpawar.documentscanner.feature.scan

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppButton
import com.thekalpeshpawar.documentscanner.core.designsystem.component.PageThumbnail
import com.thekalpeshpawar.documentscanner.core.designsystem.component.RowDivider
import com.thekalpeshpawar.documentscanner.core.designsystem.component.SkeletonBlock
import com.thekalpeshpawar.documentscanner.core.designsystem.component.ThumbnailSizes
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSizes
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSpacing
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.ui.PagePreviewImage
import com.thekalpeshpawar.documentscanner.feature.scan.resources.Res
import com.thekalpeshpawar.documentscanner.feature.scan.resources.done
import com.thekalpeshpawar.documentscanner.feature.scan.resources.importing_page
import com.thekalpeshpawar.documentscanner.feature.scan.resources.remove_page
import org.jetbrains.compose.resources.stringResource

/** One place in the page strip. */
private sealed interface StripItem {
    val number: Int

    /** A saved page. */
    data class Saved(val page: ScanPageUi) : StripItem {
        override val number get() = page.number
    }

    /** An image that is being imported. */
    data class Pending(override val number: Int) : StripItem
}

private fun ScanState.stripItems(): List<StripItem> = pages.map { StripItem.Saved(it) } + pendingNumbers.map { StripItem.Pending(it) }

/** Page strip with the Done button, below the import area. */
@Composable
internal fun SessionBar(
    state: ScanState,
    onAction: (ScanAction) -> Unit,
    thumbnail: suspend (Page) -> ImageBitmap?,
    onPageClick: (ScanPageUi) -> Unit,
) {
    val items = state.stripItems()
    val listState = rememberLazyListState()
    LaunchedEffect(items.last().number) { listState.animateScrollToItem(items.lastIndex) }
    Column(modifier = Modifier.background(AppTheme.colors.surface)) {
        RowDivider()
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LazyRow(modifier = Modifier.weight(1f), state = listState, horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                items(items, key = { it.number }) { StripPage(it, ThumbnailSizes.strip, !state.isImporting, onAction, thumbnail, onPageClick) }
            }
            DoneButton(state, onAction)
        }
    }
}

/** Page grid with the Done button, beside the import area on wide windows. */
@Composable
internal fun SessionSidebar(
    state: ScanState,
    onAction: (ScanAction) -> Unit,
    thumbnail: suspend (Page) -> ImageBitmap?,
    onPageClick: (ScanPageUi) -> Unit,
) {
    val items = state.stripItems()
    val gridState = rememberLazyGridState()
    LaunchedEffect(items.last().number) { gridState.animateScrollToItem(items.lastIndex) }
    Column(
        modifier = Modifier.width(256.dp).fillMaxHeight().background(AppTheme.colors.surface).padding(AppSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.weight(1f),
            state = gridState,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            items(items, key = { it.number }) { StripPage(it, ThumbnailSizes.large, !state.isImporting, onAction, thumbnail, onPageClick) }
        }
        DoneButton(state, onAction, Modifier.fillMaxWidth())
    }
}

@Composable
private fun DoneButton(state: ScanState, onAction: (ScanAction) -> Unit, modifier: Modifier = Modifier) {
    AppButton(
        text = stringResource(Res.string.done),
        onClick = { onAction(ScanAction.OnDoneClick) },
        modifier = modifier,
        enabled = state.canFinish,
    )
}

@Composable
private fun StripPage(
    item: StripItem,
    size: DpSize,
    canRemove: Boolean,
    onAction: (ScanAction) -> Unit,
    thumbnail: suspend (Page) -> ImageBitmap?,
    onPageClick: (ScanPageUi) -> Unit,
) {
    when (item) {
        is StripItem.Pending -> PendingPage(item.number, size)
        is StripItem.Saved -> SavedPage(
            page = item.page,
            size = size,
            canRemove = canRemove,
            onClick = { onPageClick(item.page) },
            onRemove = { onAction(ScanAction.OnRemovePageClick(item.page)) },
            thumbnail = thumbnail,
        )
    }
}

/** A saved page whose menu opens on a long press or right click. */
@Composable
private fun SavedPage(
    page: ScanPageUi,
    size: DpSize,
    canRemove: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    thumbnail: suspend (Page) -> ImageBitmap?,
) {
    var isMenuOpen by remember { mutableStateOf(false) }
    Box(contentAlignment = Alignment.TopCenter) {
        PageThumbnail(page.number, selected = false, onClick = onClick, size = size, onOpenMenu = { isMenuOpen = true }) {
            PagePreviewImage(page.page, thumbnail)
        }
        DropdownMenu(expanded = isMenuOpen, onDismissRequest = { isMenuOpen = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.remove_page), style = AppTheme.typography.body) },
                onClick = {
                    isMenuOpen = false
                    onRemove()
                },
                enabled = canRemove,
            )
        }
    }
}

/** Placeholder of an image that is being imported. */
@Composable
private fun PendingPage(number: Int, size: DpSize) {
    val label = stringResource(Res.string.importing_page, number)
    Column(
        modifier = Modifier.widthIn(min = AppSizes.touch).clearAndSetSemantics { contentDescription = label },
        verticalArrangement = Arrangement.spacedBy(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SkeletonBlock(Modifier.size(size))
        Text(text = number.toString(), color = AppTheme.colors.onSurfaceVariant, style = AppTheme.typography.dataSmall)
    }
}
