package com.thekalpeshpawar.documentscanner.core.processing

import com.thekalpeshpawar.documentscanner.core.common.Error
import com.thekalpeshpawar.documentscanner.core.common.Result
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

/** Runs the work on pages in parallel, within the CPU and memory limits of the device. */
interface PageScheduler {
    /** True while a task waits because too little memory is free. */
    val isWaitingForMemory: StateFlow<Boolean>

    /**
     * Runs [work] on a background thread once the limits allow it, and returns its result.
     * Cancelling the caller cancels the work. [work] must not call [run] itself.
     */
    suspend fun <T, E : Error> run(kind: WorkKind, load: ImageLoad, work: suspend () -> Result<T, E>): Result<T, E>
}

/** Progress of the same work on several pages. */
data class PagesProgress<out T, out E : Error>(
    /** Result of each page in page order; null until the page is finished. */
    val results: List<Result<T, E>?>,
) {
    /** Number of pages that are finished, including failed ones. */
    val finished: Int get() = results.count { it != null }

    val total: Int get() = results.size

    val isComplete: Boolean get() = finished == total
}

/**
 * Runs [work] on all [pages] and emits the progress at the start and after each page.
 * A page that returns an error does not stop the others. Cancelling the collection stops the remaining pages.
 */
fun <P, T, E : Error> PageScheduler.runAll(
    kind: WorkKind,
    pages: List<P>,
    load: (P) -> ImageLoad,
    work: suspend (P) -> Result<T, E>,
): Flow<PagesProgress<T, E>> = flow {
    coroutineScope {
        val finished = Channel<IndexedValue<Result<T, E>>>()
        val results = MutableList<Result<T, E>?>(pages.size) { null }
        emit(PagesProgress(results.toList()))
        pages.forEachIndexed { index, page ->
            launch { finished.send(IndexedValue(index, run(kind, load(page)) { work(page) })) }
        }
        repeat(pages.size) {
            val (index, result) = finished.receive()
            results[index] = result
            emit(PagesProgress(results.toList()))
        }
    }
}
