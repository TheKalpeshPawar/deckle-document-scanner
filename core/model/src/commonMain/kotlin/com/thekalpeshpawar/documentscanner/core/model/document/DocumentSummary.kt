package com.thekalpeshpawar.documentscanner.core.model.document

/** A document as shown in the library; [firstPage] is drawn as its thumbnail. */
data class DocumentSummary(val document: Document, val pageCount: Int, val firstPage: Page)
