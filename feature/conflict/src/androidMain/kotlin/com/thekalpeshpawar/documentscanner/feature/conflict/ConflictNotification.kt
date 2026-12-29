package com.thekalpeshpawar.documentscanner.feature.conflict

import android.Manifest
import android.app.ActivityManager
import android.app.ActivityManager.RunningAppProcessInfo
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.lifecycle.lifecycleScope
import com.thekalpeshpawar.documentscanner.core.sync.DriveSync
import com.thekalpeshpawar.documentscanner.core.sync.SyncConflict
import com.thekalpeshpawar.documentscanner.feature.conflict.resources.Res
import com.thekalpeshpawar.documentscanner.feature.conflict.resources.notification_channel
import com.thekalpeshpawar.documentscanner.feature.conflict.resources.notification_text
import com.thekalpeshpawar.documentscanner.feature.conflict.resources.notification_text_many
import com.thekalpeshpawar.documentscanner.feature.conflict.resources.notification_title
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString

private const val CHANNEL = "conflicts"
private const val NOTIFICATION = 1

/** Shows a notification for [conflicts] that are found while the app is not visible, until the caller is cancelled. */
suspend fun notifyAboutConflicts(context: Context, conflicts: Flow<List<SyncConflict>>) {
    val manager = context.getSystemService(NotificationManager::class.java)
    conflicts.dropWhile { it.isEmpty() }.collect { current ->
        if (current.isEmpty()) {
            manager.cancel(NOTIFICATION)
        } else if (!isAppVisible()) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, getString(Res.string.notification_channel), NotificationManager.IMPORTANCE_DEFAULT),
            )
            manager.notify(NOTIFICATION, notification(context, current))
        }
    }
}

private fun isAppVisible(): Boolean {
    val process = RunningAppProcessInfo().also(ActivityManager::getMyMemoryState)
    return process.importance == RunningAppProcessInfo.IMPORTANCE_FOREGROUND
}

/** Notification that opens the app, where the question is asked. */
private suspend fun notification(context: Context, conflicts: List<SyncConflict>): Notification {
    val open = checkNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName))
    val text = when (val conflict = conflicts.singleOrNull()) {
        null -> getString(Res.string.notification_text_many, conflicts.size.toString())
        else -> getString(Res.string.notification_text, conflict.onThisDevice.name)
    }
    return Notification.Builder(context, CHANNEL)
        .setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
        .setContentTitle(getString(Res.string.notification_title))
        .setContentText(text)
        .setContentIntent(PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE))
        .setAutoCancel(true)
        .setOnlyAlertOnce(true)
        .build()
}

/** Asks for the permission to show notifications as soon as an account is connected; call it while the activity is created. */
fun ComponentActivity.askForNotifications(sync: DriveSync) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val permission = Manifest.permission.POST_NOTIFICATIONS
    val request = registerForActivityResult(RequestPermission()) {}
    lifecycleScope.launch {
        sync.account.filterNotNull().first()
        val isAnswered = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED || shouldShowRequestPermissionRationale(permission)
        if (!isAnswered) request.launch(permission)
    }
}
