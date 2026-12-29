package com.thekalpeshpawar.documentscanner.core.data

import com.thekalpeshpawar.documentscanner.core.database.dao.DocumentDao
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The pages on this device whose text is not recognised yet. */
interface OcrRepository {
    /** Pages that wait for recognition, oldest first. */
    val waitingPages: Flow<List<PageId>>

    /** Number of pages that wait or are being recognised. */
    val unfinishedPageCount: Flow<Int>

    /** Makes pages wait again whose recognition was interrupted by the end of the app. */
    suspend fun resetInterruptedPages()
}

/** [OcrRepository] backed by the database. */
class RoomOcrRepository(private val dao: DocumentDao) : OcrRepository {
    override val waitingPages: Flow<List<PageId>> = dao.observeWaitingPages().distinctUntilChanged().map { it.map(::PageId) }

    override val unfinishedPageCount: Flow<Int> = dao.observeUnfinishedPageCount().distinctUntilChanged()

    override suspend fun resetInterruptedPages() = dao.resetInterruptedPages()
}
