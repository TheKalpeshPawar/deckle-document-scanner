package com.thekalpeshpawar.documentscanner.core.ocr

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.thekalpeshpawar.documentscanner.core.data.OcrRepository
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.koin.mp.KoinPlatform

private const val WORK_NAME = "text-recognition"

/** Keeps the app process alive, or starts it again, while the [OcrQueue] of the app has pages left. */
class OcrWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        KoinPlatform.getKoin().get<OcrRepository>().unfinishedPageCount.first { it == 0 }
        return Result.success()
    }
}

/** Asks the system to run an [OcrWorker] whenever [waiting] has pages, and until the caller is cancelled. */
suspend fun keepRecognizingInBackground(context: Context, waiting: OcrRepository) {
    val request = OneTimeWorkRequestBuilder<OcrWorker>()
        .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
    waiting.unfinishedPageCount.map { it > 0 }.distinctUntilChanged().collect { hasPages ->
        if (hasPages) WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request.build())
    }
}
