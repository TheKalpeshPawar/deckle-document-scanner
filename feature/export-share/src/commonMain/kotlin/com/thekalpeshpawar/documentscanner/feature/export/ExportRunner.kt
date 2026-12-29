package com.thekalpeshpawar.documentscanner.feature.export

import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.export.DocumentExporter
import com.thekalpeshpawar.documentscanner.core.export.ExportProgress
import com.thekalpeshpawar.documentscanner.core.export.ExportedFile
import com.thekalpeshpawar.documentscanner.core.model.document.Document
import com.thekalpeshpawar.documentscanner.core.model.document.Page
import com.thekalpeshpawar.documentscanner.core.model.id.DocumentId
import com.thekalpeshpawar.documentscanner.core.model.settings.ExportFormat
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Time after which an export counts as long. */
private val LONG_EXPORT = 5.seconds

/** State of the export of one document. */
sealed interface ExportJob {
    data class Running(
        val finished: Int,
        val total: Int,
        /** True when the files are shared afterwards instead of saved. */
        val isForSharing: Boolean,
        val isLong: Boolean = false,
    ) : ExportJob

    data class Saved(val export: SavedExport) : ExportJob

    /** The [files] can be shared. */
    data class ReadyToShare(val files: List<ExportedFile>) : ExportJob

    data class Failed(val error: DataError.Local) : ExportJob
}

/** Runs exports in [scope], so that they continue when their screen is closed. */
class ExportRunner(private val exporter: DocumentExporter, private val scope: CoroutineScope) {
    /** The latest export of each document until it is cancelled or forgotten. */
    private val runs = MutableStateFlow(emptyMap<DocumentId, Run>())

    /** The export of the document [id], or null when there is none. */
    fun observe(id: DocumentId): Flow<ExportJob?> = runs.map { it[id]?.state }.distinctUntilChanged()

    /** Exports [pages] to [destination], or for sharing when it is null. Nothing happens while the document is already exported. */
    fun start(document: Document, pages: List<Page>, format: ExportFormat, destination: ExportDestination?) {
        val id = document.id
        if (runs.value[id]?.state is ExportJob.Running) return
        val job = scope.launch(start = CoroutineStart.LAZY) { run(coroutineContext.job, document, pages, format, destination) }
        runs.update { it + (id to Run(job, ExportJob.Running(0, pages.size, isForSharing = destination == null))) }
        job.start()
    }

    /** Stops the export of the document [id]; nothing of it is left. */
    fun cancel(id: DocumentId) {
        val job = runs.value[id]?.job
        runs.update { it - id }
        job?.cancel()
    }

    /** Forgets the result of a finished export. */
    fun forget(id: DocumentId) = runs.update { if (it[id]?.state is ExportJob.Running) it else it - id }

    private suspend fun run(
        job: Job,
        document: Document,
        pages: List<Page>,
        format: ExportFormat,
        destination: ExportDestination?,
    ) = coroutineScope {
        val id = document.id
        val timer = launch {
            delay(LONG_EXPORT)
            progress(id, job) { it.copy(isLong = true) }
        }
        var files = emptyList<ExportedFile>()
        var result: ExportJob = ExportJob.Failed(DataError.Local.UNKNOWN)
        try {
            exporter.export(document.name, pages, format).collect { progress ->
                when (progress) {
                    is ExportProgress.Failed -> result = ExportJob.Failed(progress.error)
                    is ExportProgress.Finished -> files = progress.files
                    is ExportProgress.Running -> progress(id, job) { it.copy(finished = progress.finished) }
                }
            }
            if (files.isNotEmpty()) {
                result = if (destination == null) {
                    ExportJob.ReadyToShare(files)
                } else {
                    when (val saved = destination.save(files)) {
                        is Result.Error -> ExportJob.Failed(saved.error)
                        is Result.Success -> ExportJob.Saved(saved.data)
                    }
                }
            }
        } finally {
            timer.cancel()
            withContext(NonCancellable) {
                if (destination != null) exporter.discard(files)
                if (result is ExportJob.Failed) destination?.discard()
                if (!finish(id, job, result) && result !is ExportJob.Failed) destination?.discard() ?: exporter.discard(files)
            }
        }
    }

    /** Changes the progress of the export that [job] runs, unless it was cancelled. */
    private fun progress(id: DocumentId, job: Job, change: (ExportJob.Running) -> ExportJob) = runs.update { all ->
        val state = all[id]?.takeIf { it.job == job }?.state
        if (state is ExportJob.Running) all + (id to Run(job, change(state))) else all
    }

    /** Publishes the [result] of the export that [job] runs, and returns false when it was cancelled before. */
    private fun finish(id: DocumentId, job: Job, result: ExportJob): Boolean =
        runs.updateAndGet { all -> if (all[id]?.job == job) all + (id to Run(job, result)) else all }[id]?.job == job

    private class Run(val job: Job, val state: ExportJob)
}
