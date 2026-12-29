package com.thekalpeshpawar.documentscanner.feature.search

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.data.DocumentRepository
import com.thekalpeshpawar.documentscanner.core.data.OcrRepository
import com.thekalpeshpawar.documentscanner.core.data.SearchRepository
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.search.SearchResult
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Pause in typing after which the search runs. */
private val TYPING_PAUSE = 200.milliseconds

/** Longest text that is searched, in characters. */
private const val MAX_QUERY_LENGTH = 200

/** Content of the Search screen. */
data class SearchState(
    /** The documents found for [searched]; null before the first search and after the text was cleared. */
    val results: List<SearchResult>? = null,
    /** The text that [results] belong to. */
    val searched: String = "",
    /** Number of pages that cannot be found, because their text is not recognised. */
    val unsearchablePages: Int = 0,
    /** True while the recognition of these pages goes on, false when it failed. */
    val isRecognizing: Boolean = false,
)

/** Searches while the user types; [loadThumbnail] returns a small copy of a page. */
class SearchViewModel(
    private val savedState: SavedStateHandle,
    private val search: SearchRepository,
    private val documents: DocumentRepository,
    recognition: OcrRepository,
    private val loadThumbnail: suspend (Page) -> ImageBitmap?,
) : ViewModel() {
    private val query = MutableStateFlow(savedState.get<String>(QUERY).orEmpty())

    @OptIn(ExperimentalCoroutinesApi::class)
    private val found: Flow<SearchState> = query.map { it.trim() }.distinctUntilChanged().flatMapLatest { text ->
        flow {
            if (text.isEmpty()) {
                emit(SearchState())
            } else {
                delay(TYPING_PAUSE)
                emitAll(search.search(text).map { SearchState(results = it, searched = text) })
            }
        }
    }

    val state: StateFlow<SearchState> =
        combine(found, search.unrecognisedPageCount, recognition.unfinishedPageCount) { found, unrecognised, unfinished ->
            found.copy(unsearchablePages = if (unfinished > 0) unfinished else unrecognised, isRecognizing = unfinished > 0)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, SearchState())

    /** The text to show in the search field when the screen opens. */
    val initialQuery: String = query.value

    fun onQueryChange(text: String) {
        query.value = text.take(MAX_QUERY_LENGTH)
        savedState[QUERY] = query.value
    }

    /** The page to show for [result]: the first one that matches, or the first of the document. */
    suspend fun pageOf(result: SearchResult): Page? = when (val match = result.pages.firstOrNull()) {
        null -> documents.observePages(result.document.id).first().firstOrNull()
        else -> documents.page(match.pageId).getOrNull()
    }

    /** A small copy of [page], or null when it cannot be read. */
    suspend fun thumbnail(page: Page): ImageBitmap? = loadThumbnail(page)

    private companion object {
        const val QUERY = "query"
    }
}
