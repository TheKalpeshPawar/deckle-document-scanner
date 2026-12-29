package com.thekalpeshpawar.documentscanner.core.ocr

import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.common.getOrNull
import com.thekalpeshpawar.documentscanner.core.data.DocumentRepository
import com.thekalpeshpawar.documentscanner.core.data.OcrRepository
import com.thekalpeshpawar.documentscanner.core.imaging.render.PageRenderer
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.id.PageId
import com.thekalpeshpawar.documentscanner.core.model.ocr.OcrState
import com.thekalpeshpawar.documentscanner.core.processing.PageScheduler
import com.thekalpeshpawar.documentscanner.core.processing.WorkKind
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Longest edge in pixels of the page image that is recognised; an A4 page has about 260 dpi then. */
private const val OCR_MAX_EDGE = 3000

/** Waiting times before the second and the third attempt. */
private val retryDelays = listOf(2.seconds, 10.seconds)

/** Recognises the text of all pages that wait for it, in the background and in parallel. */
class OcrQueue(
    private val waiting: OcrRepository,
    private val documents: DocumentRepository,
    private val renderer: PageRenderer,
    private val scheduler: PageScheduler,
    private val engine: OcrEngine,
    private val clock: Clock,
) {
    /** Recognises waiting pages until the caller is cancelled. It must run only once at a time. */
    suspend fun run(): Nothing = coroutineScope {
        waiting.resetInterruptedPages()
        val active = MutableStateFlow(emptySet<PageId>())
        combine(waiting.waitingPages, active) { pages, current -> pages - current }.collect { pages ->
            active.update { it + pages }
            pages.forEach { page ->
                launch {
                    try {
                        recognize(page)
                    } finally {
                        active.update { it - page }
                    }
                }
            }
        }
        error("the waiting pages never end")
    }

    /** Tries to recognise the page [id] a few times. */
    private suspend fun recognize(id: PageId) {
        for (pause in retryDelays + null) {
            when (attempt(id)) {
                null -> return
                OcrError.PAGE_UNREADABLE -> return finish(id, OcrState.Failed)
                OcrError.RECOGNITION_FAILED -> {
                    if (pause == null) return finish(id, OcrState.Failed)
                    finish(id, OcrState.Pending)
                    delay(pause)
                }
            }
        }
    }

    /** Recognises the page [id] and saves its text; returns null when there is nothing left to do. */
    private suspend fun attempt(id: PageId): OcrError? {
        val page = documents.page(id).getOrNull()?.takeIf { it.ocr == OcrState.Pending } ?: return null
        val load = renderer.load(page, OCR_MAX_EDGE).getOrNull() ?: return OcrError.PAGE_UNREADABLE.also { start(id) }
        var isFinished = false
        try {
            val result = scheduler.run(WorkKind.OCR, load) {
                val started = start(id)
                if (started == null) Result.Success(null) else read(started)
            }
            isFinished = true
            return when (result) {
                is Result.Error -> result.error
                is Result.Success -> {
                    result.data?.let { finish(id, OcrState.Done(it)) }
                    null
                }
            }
        } finally {
            if (!isFinished) withContext(NonCancellable) { finish(id, OcrState.Pending) }
        }
    }

    private suspend fun read(page: Page): Result<String?, OcrError> = when (val image = renderer.render(page, OCR_MAX_EDGE)) {
        is Result.Error -> Result.Error(OcrError.PAGE_UNREADABLE)
        is Result.Success -> engine.recognize(image.data)
    }

    /** Marks the page as running and returns it, or null when it does not wait any more. */
    private suspend fun start(id: PageId): Page? {
        var started: Page? = null
        documents.updatePage(id) { page ->
            if (page.ocr == OcrState.Pending) page.withOcr(OcrState.Running, clock.now()).also { started = it } else page
        }
        return started
    }

    /** Saves [state] unless the page was edited in the meantime, which makes it wait again. */
    private suspend fun finish(id: PageId, state: OcrState) {
        documents.updatePage(id) { page -> if (page.ocr == OcrState.Running) page.withOcr(state, clock.now()) else page }
    }
}
