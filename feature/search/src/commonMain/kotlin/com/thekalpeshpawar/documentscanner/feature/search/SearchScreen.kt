package com.thekalpeshpawar.documentscanner.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppButton
import com.thekalpeshpawar.documentscanner.core.designsystem.component.AppIconButton
import com.thekalpeshpawar.documentscanner.core.designsystem.component.ButtonStyle
import com.thekalpeshpawar.documentscanner.core.designsystem.component.Callout
import com.thekalpeshpawar.documentscanner.core.designsystem.component.CalloutKind
import com.thekalpeshpawar.documentscanner.core.designsystem.component.MessageState
import com.thekalpeshpawar.documentscanner.core.designsystem.component.PageFrame
import com.thekalpeshpawar.documentscanner.core.designsystem.component.RowDivider
import com.thekalpeshpawar.documentscanner.core.designsystem.component.SearchField
import com.thekalpeshpawar.documentscanner.core.designsystem.component.ThumbnailSizes
import com.thekalpeshpawar.documentscanner.core.designsystem.icon.AppIcons
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppShapes
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppSpacing
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.DocumentScannerTheme
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.forScriptOf
import com.thekalpeshpawar.documentscanner.core.model.document.Document
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.search.HighlightedText
import com.thekalpeshpawar.documentscanner.core.model.search.PageMatch
import com.thekalpeshpawar.documentscanner.core.model.search.SearchResult
import com.thekalpeshpawar.documentscanner.core.model.sync.SyncState
import com.thekalpeshpawar.documentscanner.core.model.text.DocumentName
import com.thekalpeshpawar.documentscanner.core.ui.PagePreviewImage
import com.thekalpeshpawar.documentscanner.core.ui.toGroupedString
import com.thekalpeshpawar.documentscanner.feature.search.resources.Res
import com.thekalpeshpawar.documentscanner.feature.search.resources.before_body
import com.thekalpeshpawar.documentscanner.feature.search.resources.before_title
import com.thekalpeshpawar.documentscanner.feature.search.resources.clear_search
import com.thekalpeshpawar.documentscanner.feature.search.resources.counts
import com.thekalpeshpawar.documentscanner.feature.search.resources.document_count
import com.thekalpeshpawar.documentscanner.feature.search.resources.failed_body
import com.thekalpeshpawar.documentscanner.feature.search.resources.failed_title
import com.thekalpeshpawar.documentscanner.feature.search.resources.go_back
import com.thekalpeshpawar.documentscanner.feature.search.resources.more_pages
import com.thekalpeshpawar.documentscanner.feature.search.resources.none_body
import com.thekalpeshpawar.documentscanner.feature.search.resources.none_title
import com.thekalpeshpawar.documentscanner.feature.search.resources.open_page
import com.thekalpeshpawar.documentscanner.feature.search.resources.page_chip
import com.thekalpeshpawar.documentscanner.feature.search.resources.page_count
import com.thekalpeshpawar.documentscanner.feature.search.resources.search_hint
import com.thekalpeshpawar.documentscanner.feature.search.resources.source_both
import com.thekalpeshpawar.documentscanner.feature.search.resources.source_name
import com.thekalpeshpawar.documentscanner.feature.search.resources.source_text
import com.thekalpeshpawar.documentscanner.feature.search.resources.waiting_body
import com.thekalpeshpawar.documentscanner.feature.search.resources.waiting_title
import kotlin.time.Instant
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Widest the content becomes on large windows. */
private val CONTENT_WIDTH = 720.dp

/** Most pages of one document that are offered as single buttons. */
private const val MAX_PAGE_CHIPS = 6

/** Connects the Search screen to its ViewModel. */
@Composable
fun SearchRoot(onClose: () -> Unit, onOpen: (DocumentId, PageId?) -> Unit, viewModel: SearchViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SearchScreen(state, viewModel.initialQuery, viewModel::onQueryChange, onClose, onOpen, viewModel::pageOf, viewModel::thumbnail)
}

/** Finds documents and pages while the user types. [pageOf] returns the page drawn for a result, and [thumbnail] its small copy. */
@Composable
fun SearchScreen(
    state: SearchState,
    initialQuery: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    onOpen: (DocumentId, PageId?) -> Unit,
    pageOf: suspend (SearchResult) -> Page?,
    thumbnail: suspend (Page) -> ImageBitmap?,
) {
    var query by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initialQuery, TextRange(initialQuery.length)))
    }
    fun change(value: TextFieldValue) {
        val isTyped = value.text != query.text
        query = value
        if (isTyped) onQueryChange(value.text)
    }
    Column(modifier = Modifier.fillMaxSize()) {
        SearchBar(query, ::change, onClose)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            val results = state.results
            Column(modifier = Modifier.widthIn(max = CONTENT_WIDTH)) {
                if (state.unsearchablePages > 0) CoverageNotice(state)
                when {
                    results == null -> MessageState(
                        title = stringResource(Res.string.before_title),
                        body = stringResource(Res.string.before_body),
                        modifier = Modifier.fillMaxSize(),
                    )
                    results.isEmpty() -> MessageState(
                        title = stringResource(Res.string.none_title, state.searched),
                        body = stringResource(Res.string.none_body),
                        modifier = Modifier.fillMaxSize(),
                        action = {
                            AppButton(stringResource(Res.string.clear_search), { change(TextFieldValue()) }, style = ButtonStyle.OUTLINE)
                        },
                    )
                    else -> ResultList(results, onOpen, pageOf, thumbnail)
                }
            }
        }
    }
}

@Composable
private fun SearchBar(query: TextFieldValue, onQueryChange: (TextFieldValue) -> Unit, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (query.text.isEmpty()) focus.requestFocus() }
    Column(
        modifier = Modifier
            .background(AppTheme.colors.surface)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = AppSpacing.xs, end = AppSpacing.lg, top = AppSpacing.sm, bottom = AppSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIconButton(AppIcons.ArrowLeft, stringResource(Res.string.go_back), onClick = onClose)
            SearchField(
                query = query,
                onQueryChange = onQueryChange,
                placeholder = stringResource(Res.string.search_hint),
                onClear = {
                    onQueryChange(TextFieldValue())
                    focus.requestFocus()
                },
                modifier = Modifier.weight(1f).focusRequester(focus),
            )
        }
        RowDivider()
    }
}

/** Tells that some pages cannot be found, so that a missing result is not misunderstood. */
@Composable
private fun CoverageNotice(state: SearchState) {
    val count = state.unsearchablePages
    val title = if (state.isRecognizing) Res.plurals.waiting_title else Res.plurals.failed_title
    Callout(
        kind = if (state.isRecognizing) CalloutKind.INFO else CalloutKind.WARNING,
        title = pluralStringResource(title, count, count.toGroupedString()),
        modifier = Modifier.padding(start = AppSpacing.lg, top = AppSpacing.lg, end = AppSpacing.lg),
        body = stringResource(if (state.isRecognizing) Res.string.waiting_body else Res.string.failed_body),
    )
}

@Composable
private fun ResultList(
    results: List<SearchResult>,
    onOpen: (DocumentId, PageId?) -> Unit,
    pageOf: suspend (SearchResult) -> Page?,
    thumbnail: suspend (Page) -> ImageBitmap?,
) {
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = AppSpacing.lg)) {
        item {
            val pageCount = results.sumOf { it.pages.size }
            val documents = pluralStringResource(Res.plurals.document_count, results.size, results.size.toGroupedString())
            val pages = pluralStringResource(Res.plurals.page_count, pageCount, pageCount.toGroupedString())
            Text(
                text = if (pageCount == 0) documents else stringResource(Res.string.counts, documents, pages),
                modifier = Modifier.padding(AppSpacing.lg),
                color = AppTheme.colors.onSurfaceVariant,
                style = AppTheme.typography.data,
            )
        }
        items(results, key = { it.document.id.value }) { result ->
            ResultRow(result, onOpen, pageOf, thumbnail)
            RowDivider()
        }
    }
}

/** One document; the row opens its first matching page, and each button one page. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ResultRow(
    result: SearchResult,
    onOpen: (DocumentId, PageId?) -> Unit,
    pageOf: suspend (SearchResult) -> Page?,
    thumbnail: suspend (Page) -> ImageBitmap?,
) {
    val document = result.document
    val page by produceState<Page?>(null, result) { value = pageOf(result) }
    Row(
        modifier = Modifier
            .background(AppTheme.colors.surface)
            .clickable { onOpen(document.id, result.pages.firstOrNull()?.pageId) }
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        PageFrame(modifier = Modifier.size(ThumbnailSizes.row)) { page?.let { PagePreviewImage(it, thumbnail) } }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
            Text(
                text = document.name.value,
                color = AppTheme.colors.onSurface,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
                style = AppTheme.typography.titleSmall.forScriptOf(document.name.value),
            )
            result.pages.firstOrNull()?.snippet?.let { snippet ->
                Text(
                    text = snippet.annotated(AppTheme.colors.primaryContainer, AppTheme.colors.onPrimaryContainer),
                    color = AppTheme.colors.onSurface,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 2,
                    style = AppTheme.typography.bodySmall.forScriptOf(snippet.text),
                )
            }
            Text(
                text = stringResource(
                    when {
                        result.pages.isEmpty() -> Res.string.source_name
                        result.matchesName -> Res.string.source_both
                        else -> Res.string.source_text
                    },
                ),
                color = AppTheme.colors.onSurfaceVariant,
                style = AppTheme.typography.caption,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                result.pages.take(MAX_PAGE_CHIPS).forEach { match -> PageChip(match.index + 1) { onOpen(document.id, match.pageId) } }
                val more = result.pages.size - MAX_PAGE_CHIPS
                if (more > 0) {
                    Text(
                        text = stringResource(Res.string.more_pages, more.toGroupedString()),
                        color = AppTheme.colors.onSurfaceVariant,
                        style = AppTheme.typography.data,
                    )
                }
            }
        }
    }
}

/** Button that opens the page [number]. */
@Composable
private fun PageChip(number: Int, onClick: () -> Unit) {
    val label = stringResource(Res.string.open_page, number.toGroupedString())
    Surface(
        onClick = onClick,
        modifier = Modifier.semantics { contentDescription = label },
        shape = AppShapes.small,
        color = AppTheme.colors.surfaceContainer,
        contentColor = AppTheme.colors.onSurface,
    ) {
        Text(
            text = stringResource(Res.string.page_chip, number.toGroupedString()),
            modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
            style = AppTheme.typography.data,
        )
    }
}

/** This text on one line, with its matches marked by [background] and [color]. */
private fun HighlightedText.annotated(background: Color, color: Color): AnnotatedString = AnnotatedString(
    text = text.map { if (it.isWhitespace()) ' ' else it }.joinToString(""),
    spanStyles = highlights.filterNot { it.isEmpty() }.map { range ->
        AnnotatedString.Range(SpanStyle(color = color, fontWeight = FontWeight.SemiBold, background = background), range.first, range.last + 1)
    },
)

@Preview(name = "Results", widthDp = 400, heightDp = 800)
@Composable
private fun ResultsPreview() = SampleSearch(SearchState(sampleResults(), "gst"))

@Preview(name = "Not searchable yet, dark", widthDp = 400, heightDp = 800)
@Composable
private fun PartialPreview() =
    SampleSearch(SearchState(sampleResults(), "gst", unsearchablePages = 12, isRecognizing = true), darkTheme = true)

@Preview(name = "Before typing", widthDp = 400, heightDp = 800)
@Composable
private fun BeforePreview() = SampleSearch(SearchState())

@Preview(name = "No results", widthDp = 400, heightDp = 800)
@Composable
private fun NonePreview() = SampleSearch(SearchState(emptyList(), "gsst"))

@Composable
private fun SampleSearch(state: SearchState, darkTheme: Boolean = false) {
    DocumentScannerTheme(darkTheme = darkTheme) {
        Surface(color = AppTheme.colors.background) {
            SearchScreen(state, state.searched, {}, {}, { _, _ -> }, pageOf = { null }, thumbnail = { null })
        }
    }
}

private fun sampleResults(): List<SearchResult> {
    val time = Instant.fromEpochSeconds(0)
    fun document(name: String) = Document(DocumentId(name), checkNotNull(DocumentName.create("Document $name").getOrNull()), time, time, SyncState.LocalOnly)
    val snippet = HighlightedText("…18% GST on ₹6,890, total GST ₹1,240.20 payable by…", listOf(5..7, 26..28))
    return listOf(
        SearchResult(document("a"), matchesName = true, pages = listOf(PageMatch(PageId("1"), 0, snippet))),
        SearchResult(document("b"), matchesName = false, pages = List(9) { PageMatch(PageId("$it"), it * 140, snippet) }),
        SearchResult(document("c"), matchesName = true, pages = emptyList()),
    )
}
