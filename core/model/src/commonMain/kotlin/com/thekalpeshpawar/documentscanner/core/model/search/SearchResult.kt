package com.thekalpeshpawar.documentscanner.core.model.search

import com.thekalpeshpawar.documentscanner.core.model.document.Document
import com.thekalpeshpawar.documentscanner.core.model.id.PageId

/** A document that matches a search by name, by page text, or both; [pages] are in page order. */
data class SearchResult(val document: Document, val matchesName: Boolean, val pages: List<PageMatch>)

/** A page whose text matches a search; [index] counts from zero. */
data class PageMatch(val pageId: PageId, val index: Int, val snippet: HighlightedText)

/** Text around a match; [highlights] are the ranges of [text] to emphasise. */
data class HighlightedText(val text: String, val highlights: List<IntRange>)
