package com.thekalpeshpawar.documentscanner.core.data

import com.thekalpeshpawar.documentscanner.core.model.search.SearchResult
import kotlinx.coroutines.flow.Flow

/** Searches the documents on this device. */
interface SearchRepository {
    /** Documents matching every word of [query], best matches first and name matches before text matches. */
    fun search(query: String): Flow<List<SearchResult>>

    /** Number of pages that search cannot find yet, because their text is not recognised. */
    val unrecognisedPageCount: Flow<Int>
}
