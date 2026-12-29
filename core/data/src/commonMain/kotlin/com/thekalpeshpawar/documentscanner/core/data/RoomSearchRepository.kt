package com.thekalpeshpawar.documentscanner.core.data

import com.thekalpeshpawar.documentscanner.core.common.DispatcherProvider
import com.thekalpeshpawar.documentscanner.core.database.dao.MATCH_END
import com.thekalpeshpawar.documentscanner.core.database.dao.MATCH_START
import com.thekalpeshpawar.documentscanner.core.database.dao.PageMatchRow
import com.thekalpeshpawar.documentscanner.core.database.dao.SearchDao
import com.thekalpeshpawar.documentscanner.core.database.entity.DocumentEntity
import com.thekalpeshpawar.documentscanner.core.database.matchExpression
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.search.HighlightedText
import com.thekalpeshpawar.documentscanner.core.model.search.PageMatch
import com.thekalpeshpawar.documentscanner.core.model.search.SearchResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn

/** [SearchRepository] backed by the search index of the local database. */
class RoomSearchRepository(
    private val dao: SearchDao,
    private val dispatchers: DispatcherProvider,
) : SearchRepository {
    override val unrecognisedPageCount: Flow<Int> = dao.observeUnrecognisedPageCount().distinctUntilChanged()

    override fun search(query: String): Flow<List<SearchResult>> {
        val match = matchExpression(query) ?: return flowOf(emptyList())
        return combine(dao.observeNameMatches(match), dao.observePageMatches(match), ::groupByDocument)
            .distinctUntilChanged()
            .flowOn(dispatchers.default)
    }

    private fun groupByDocument(names: List<DocumentEntity>, pages: List<PageMatchRow>): List<SearchResult> {
        val pagesByDocument = pages.groupBy { it.document.id }
        val documents = (names + pages.map { it.document }).distinctBy { it.id }
        val nameMatches = names.mapTo(HashSet()) { it.id }
        return documents.map { document ->
            SearchResult(
                document = document.toModel(),
                matchesName = document.id in nameMatches,
                pages = pagesByDocument[document.id].orEmpty().sortedBy { it.position }.map { row ->
                    PageMatch(PageId(row.pageId), row.position, highlightedText(row.snippet))
                },
            )
        }
    }
}

/** Text of [marked] without its match markers, and the ranges they enclosed. */
internal fun highlightedText(marked: String): HighlightedText {
    val text = StringBuilder()
    val highlights = mutableListOf<IntRange>()
    var start = 0
    marked.forEach { character ->
        when (character) {
            MATCH_START -> start = text.length
            MATCH_END -> highlights += start until text.length
            else -> text.append(character)
        }
    }
    return HighlightedText(text.toString(), highlights)
}
