package com.thekalpeshpawar.documentscanner.core.drive.auth

import android.app.Activity
import android.app.Application
import android.content.IntentSender
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult
import kotlin.coroutines.resume
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.suspendCancellableCoroutine

/** Opens windows of other apps on top of the visible activity of [application]. */
internal class CurrentActivity(application: Application) {
    private val current = MutableStateFlow<ComponentActivity?>(null)

    init {
        application.registerActivityLifecycleCallbacks(
            object : Application.ActivityLifecycleCallbacks {
                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                    if (activity is ComponentActivity) current.value = activity
                }

                override fun onActivityDestroyed(activity: Activity) {
                    current.compareAndSet(activity as? ComponentActivity, null)
                }

                override fun onActivityResumed(activity: Activity) {
                    if (activity is ComponentActivity) current.value = activity
                }

                override fun onActivityStarted(activity: Activity) = Unit
                override fun onActivityPaused(activity: Activity) = Unit
                override fun onActivityStopped(activity: Activity) = Unit
                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            },
        )
    }

    /** Opens [window] and waits for its result, also when the activity is recreated meanwhile; call it on the main thread. */
    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun open(window: IntentSender): ActivityResult {
        var isOpen = false
        return current.filterNotNull().mapLatest { activity ->
            activity.awaitResult {
                if (isOpen) null else window.also { isOpen = true }
            }
        }.first()
    }

    /** Waits for the result of a window; [windowToOpen] is null when it is open already. */
    private suspend fun ComponentActivity.awaitResult(windowToOpen: () -> IntentSender?): ActivityResult {
        var launcher: ActivityResultLauncher<IntentSenderRequest>? = null
        try {
            return suspendCancellableCoroutine { continuation ->
                launcher = activityResultRegistry.register(KEY, StartIntentSenderForResult()) { result ->
                    if (continuation.isActive) continuation.resume(result)
                }
                windowToOpen()?.let { launcher?.launch(IntentSenderRequest.Builder(it).build()) }
            }
        } finally {
            launcher?.unregister()
        }
    }

    private companion object {
        /** Name of the pending result, the same in a recreated activity. */
        const val KEY = "google-drive-sign-in"
    }
}
