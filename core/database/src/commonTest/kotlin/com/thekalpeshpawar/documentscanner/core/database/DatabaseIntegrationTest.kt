package com.thekalpeshpawar.documentscanner.core.database

import assertk.assertFailure
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.thekalpeshpawar.documentscanner.core.database.dao.MATCH_END
import com.thekalpeshpawar.documentscanner.core.database.dao.MATCH_START
import com.thekalpeshpawar.documentscanner.core.database.entity.CloudEntryEntity
import com.thekalpeshpawar.documentscanner.core.database.entity.QuadColumns
import com.thekalpeshpawar.documentscanner.core.database.entity.DocumentEntity
import com.thekalpeshpawar.documentscanner.core.database.entity.OcrStatus
import com.thekalpeshpawar.documentscanner.core.database.entity.PageEntity
import com.thekalpeshpawar.documentscanner.core.database.entity.TransformColumns
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class DatabaseIntegrationTest {
    private val database = testDatabaseBuilder().open()
    private val documents = database.documentDao()
    private val search = database.searchDao()
    private val cloudEntries = database.cloudEntryDao()
    private val fullPage = QuadColumns(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)

    @AfterTest
    fun closeDatabase() = database.close()

    @Test
    fun summaryHasPageCountAndFirstPage() = runTest {
        add("bill", "Bill", null, "second")
        val summary = documents.observeSummaries().first().single()
        assertThat(summary.pageCount).isEqualTo(2)
        assertThat(summary.firstPage.page.id).isEqualTo("bill-0")
    }

    @Test
    fun failedPageInsertLeavesNoDocument() = runTest {
        assertFailure { documents.insertDocumentWithPages(document("a", "A"), listOf(page("a", 0, null), page("a", 0, null))) }
        assertThat(documents.document("a")).isNull()
    }

    @Test
    fun deletingDocumentRemovesPagesAndSearchEntries() = runTest {
        add("bill", "Electricity", "total amount")
        documents.deleteDocument("bill")
        assertThat(documents.pages("bill")).isEmpty()
        assertThat(pagesMatching("total")).isEmpty()
        assertThat(namesMatching("electricity")).isEmpty()
    }

    @Test
    fun deletingPageRemovesOnlyItsSearchEntry() = runTest {
        add("bill", "Bill", "total one", "total two")
        documents.deletePage("bill-0")
        assertThat(pagesMatching("total")).containsExactly("bill-1")
    }

    @Test
    fun newTextReplacesOldText() = runTest {
        add("bill", "Bill", "oldword")
        val page = documents.page("bill-0")!!
        documents.updatePages(listOf(page.copy(ocrText = "newword")))
        assertThat(pagesMatching("oldword")).isEmpty()
        assertThat(pagesMatching("newword")).containsExactly("bill-0")
    }

    @Test
    fun resetTextIsNoLongerFound() = runTest {
        add("bill", "Bill", "oldword")
        val page = documents.page("bill-0")!!
        documents.updatePages(listOf(page.copy(ocrStatus = OcrStatus.PENDING, ocrText = null)))
        assertThat(pagesMatching("oldword")).isEmpty()
        assertThat(search.observeUnrecognisedPageCount().first()).isEqualTo(1)
    }

    @Test
    fun renamedDocumentIsFoundByNewNameOnly() = runTest {
        add("bill", "Before", null)
        documents.updateDocument(documents.document("bill")!!.copy(name = "After"))
        assertThat(namesMatching("before")).isEmpty()
        assertThat(namesMatching("aft")).containsExactly("bill")
    }

    @Test
    fun hindiVowelSignsArePartOfTheWord() = runTest {
        add("hindi", "बिजली बिल", "कुल राशि", "किताब")
        assertThat(namesMatching("बिज")).containsExactly("hindi")
        assertThat(namesMatching("जल")).isEmpty()
        assertThat(pagesMatching("कि")).containsExactly("hindi-1")
    }

    @Test
    fun accentsAndCaseAreIgnored() = runTest {
        add("cv", "Résumé", "CAFE\u0301")
        assertThat(namesMatching("resume")).containsExactly("cv")
        assertThat(pagesMatching("café")).containsExactly("cv-0")
    }

    @Test
    fun everyWordMustBeOnThePage() = runTest {
        add("bill", "Bill", "gst invoice", "gst only")
        assertThat(pagesMatching("gst inv")).containsExactly("bill-0")
    }

    @Test
    fun operatorsAndPunctuationDoNotBreakTheQuery() = runTest {
        add("bill", "Bill", "total ₹1,240.50")
        assertThat(pagesMatching("₹1,240")).containsExactly("bill-0")
        assertThat(pagesMatching("NOT AND \" ( :")).isEmpty()
    }

    @Test
    fun snippetMarksTheMatch() = runTest {
        add("bill", "Bill", "the total amount")
        val row = search.observePageMatches(matchExpression("tot")!!).first().single()
        assertThat(row.snippet).isEqualTo("the ${MATCH_START}total$MATCH_END amount")
        assertThat(row.position).isEqualTo(0)
    }

    @Test
    fun replacingCloudEntriesDropsOldOnes() = runTest {
        cloudEntries.replaceAll(listOf(CloudEntryEntity("a", 1, "A", 1)))
        cloudEntries.replaceAll(listOf(CloudEntryEntity("b", 2, "B", 3)))
        assertThat(cloudEntries.observeAll().first()).containsExactly(CloudEntryEntity("b", 2, "B", 3))
    }

    private suspend fun add(id: String, name: String, vararg texts: String?) =
        documents.insertDocumentWithPages(document(id, name), texts.mapIndexed { index, text -> page(id, index, text) })

    private suspend fun pagesMatching(query: String): List<String> =
        search.observePageMatches(matchExpression(query)!!).first().map { it.pageId }

    private suspend fun namesMatching(query: String): List<String> =
        search.observeNameMatches(matchExpression(query)!!).first().map { it.id }

    private fun document(id: String, name: String) = DocumentEntity(id = id, name = name, createdAt = 1, updatedAt = 1)

    private fun page(documentId: String, position: Int, text: String?) = PageEntity(
        id = "$documentId-$position",
        documentId = documentId,
        position = position,
        originalPath = "original.jpg",
        warpedPath = null,
        crop = fullPage,
        transform = TransformColumns(0, false, false, "ORIGINAL", 0f, fullPage),
        ocrStatus = if (text == null) OcrStatus.PENDING else OcrStatus.DONE,
        ocrText = text,
        createdAt = 1,
        updatedAt = 1,
    )
}
