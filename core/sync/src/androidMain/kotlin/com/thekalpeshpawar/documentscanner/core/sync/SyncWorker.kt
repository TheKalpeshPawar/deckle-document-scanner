package com.thekalpeshpawar.documentscanner.core.sync

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.thekalpeshpawar.documentscanner.core.common.Result as SyncResult
import com.thekalpeshpawar.documentscanner.core.common.appLogger
import com.thekalpeshpawar.documentscanner.core.model.settings.AppPreferences
import com.thekalpeshpawar.documentscanner.core.model.settings.SyncConnection
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import org.koin.mp.KoinPlatform

internal const val SYNC_WORK = "sync"
private const val CHANNEL = "uploads"
private const val NOTIFICATION = 2

/** Time that the [SyncRunner] of an open app has to upload a change before a worker that is not expedited does. */
private val START_DELAY = 15.seconds

/** Uploads the [PendingUploads] of the app, also when the app is closed, and shows a notification meanwhile. */
class SyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val uploads = KoinPlatform.getKoin().get<PendingUploads>()
        if (!uploads.isWaiting.first()) return Result.success()
        showNotification()
        return when (val result = uploads.upload()) {
            is SyncResult.Success -> if (uploads.isWaiting.first()) Result.retry() else Result.success()
            is SyncResult.Error -> if (result.error == SyncError.SIGN_IN_REQUIRED) Result.failure() else Result.retry()
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val notification = uploadNotification(applicationContext)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION, notification)
        }
    }

    /** Turns this work into a foreground service. The system refuses that when the app is not visible; the upload then runs without it. */
    private suspend fun showNotification() {
        try {
            setForeground(getForegroundInfo())
        } catch (exception: IllegalStateException) {
            currentCoroutineContext().ensureActive()
            appLogger("Sync").i { "The upload runs without a notification: ${exception.message}" }
        }
    }
}

/** Notification of a running upload; it opens the app. */
private fun uploadNotification(context: Context): Notification {
    context.getSystemService(NotificationManager::class.java).createNotificationChannel(
        NotificationChannel(CHANNEL, context.getString(R.string.upload_channel), NotificationManager.IMPORTANCE_LOW),
    )
    val open = context.packageManager.getLaunchIntentForPackage(context.packageName)
    return Notification.Builder(context, CHANNEL)
        .setSmallIcon(android.R.drawable.stat_sys_upload)
        .setContentTitle(context.getString(R.string.upload_title))
        .setProgress(0, 0, true)
        .setOngoing(true)
        .apply { if (open != null) setContentIntent(PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE)) }
        .build()
}

/**
 * Asks the system to run a [SyncWorker] whenever [uploads] has changes, over the connections chosen in [preferences],
 * and until the caller is cancelled.
 */
suspend fun keepUploadingInBackground(
    context: Context,
    uploads: PendingUploads,
    preferences: Flow<AppPreferences>,
    startDelay: Duration = START_DELAY,
) {
    val isExpedited = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    var isFirst = true
    var scheduled: SyncConnection? = null
    combine(uploads.isWaiting, preferences) { isWaiting, preferences -> preferences.syncConnection.takeIf { isWaiting } }
        .distinctUntilChanged()
        .collect { connection ->
            val policy = when {
                isFirst -> ExistingWorkPolicy.KEEP
                scheduled == null -> ExistingWorkPolicy.APPEND_OR_REPLACE
                else -> ExistingWorkPolicy.REPLACE
            }
            isFirst = false
            scheduled = connection
            if (connection != null) {
                val request = OneTimeWorkRequestBuilder<SyncWorker>().setConstraints(connection.toConstraints(isExpedited))
                if (isExpedited) {
                    request.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                } else {
                    request.setInitialDelay(startDelay.toJavaDuration())
                }
                WorkManager.getInstance(context).enqueueUniqueWork(SYNC_WORK, policy, request.build())
            }
        }
}

private fun SyncConnection.toConstraints(isExpedited: Boolean): Constraints {
    val constraints = Constraints.Builder().setRequiresBatteryNotLow(!isExpedited)
    when (this) {
        SyncConnection.WIFI -> {
            val network = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            WIFI_TRANSPORTS.forEach(network::addTransportType)
            constraints.setRequiredNetworkRequest(network.build(), NetworkType.UNMETERED)
        }
        SyncConnection.WIFI_AND_MOBILE_DATA -> constraints.setRequiredNetworkType(NetworkType.CONNECTED)
    }
    return constraints.build()
}
