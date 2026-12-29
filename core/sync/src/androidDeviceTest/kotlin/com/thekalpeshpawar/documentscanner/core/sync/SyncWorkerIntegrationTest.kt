package com.thekalpeshpawar.documentscanner.core.sync

import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkInfo
import androidx.work.WorkManager
import assertk.assertThat
import assertk.assertions.isEqualTo
import com.thekalpeshpawar.documentscanner.core.common.EmptyResult
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.model.settings.AppPreferences
import com.thekalpeshpawar.documentscanner.core.model.settings.SyncConnection
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module

/** Runs the worker with the real scheduler of the device, which needs Wi-Fi and mobile data. */
class SyncWorkerIntegrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val work = WorkManager.getInstance(context)
    private val preferences = MutableStateFlow(AppPreferences())
    private val gate = ConnectionSyncGate(context, preferences)

    private val uploads = object : PendingUploads {
        override val isWaiting = MutableStateFlow(false)
        val count = MutableStateFlow(0)
        var result: EmptyResult<SyncError> = Result.Success(Unit)

        override suspend fun upload(): EmptyResult<SyncError> {
            if (result is Result.Success) isWaiting.value = false
            count.value++
            return result
        }
    }

    @BeforeTest
    fun start() {
        work.cancelUniqueWork(SYNC_WORK).result.get()
        work.pruneWork().result.get()
        startKoin { modules(module { single<PendingUploads> { uploads } }) }
    }

    @AfterTest
    fun stop() {
        shell("svc wifi enable")
        work.cancelUniqueWork(SYNC_WORK).result.get()
        stopKoin()
    }

    private fun shell(command: String) {
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes() }
    }

    private suspend fun setWifi(isOn: Boolean) {
        shell(if (isOn) "svc wifi enable" else "svc wifi disable")
        val wifiOnly = ConnectionSyncGate(context, MutableStateFlow(AppPreferences()))
        withTimeout(30.seconds) { wifiOnly.isOpen.first { it == isOn } }
    }

    private fun states() = work.getWorkInfosForUniqueWork(SYNC_WORK).get().map { it.state }

    private fun test(startDelay: Duration = 100.milliseconds, block: suspend CoroutineScope.() -> Unit) = runBlocking {
        setWifi(true)
        val scheduler = launch { keepUploadingInBackground(context, uploads, preferences, startDelay) }
        try {
            block()
        } finally {
            scheduler.cancel()
        }
    }

    private suspend fun awaitUploads(count: Int) = withTimeout(30.seconds) { uploads.count.first { it >= count } }

    private suspend fun awaitState(state: WorkInfo.State) = withTimeout(10.seconds) { while (states().lastOrNull() != state) delay(50) }

    @Test
    fun everyNewChangeIsUploaded() = test {
        uploads.isWaiting.value = true
        awaitUploads(1)
        uploads.isWaiting.value = true
        awaitUploads(2)
        awaitState(WorkInfo.State.SUCCEEDED)
    }

    @Test
    fun wifiOnlyWaitsOnMobileDataAndUploadsWhenWifiIsBack() = test {
        setWifi(false)
        uploads.isWaiting.value = true
        delay(4.seconds)
        assertThat(states()).isEqualTo(listOf(WorkInfo.State.ENQUEUED))
        assertThat(uploads.count.value).isEqualTo(0)
        setWifi(true)
        awaitUploads(1)
    }

    @Test
    fun allowingMobileDataUploadsAtOnce() = test {
        setWifi(false)
        uploads.isWaiting.value = true
        awaitState(WorkInfo.State.ENQUEUED)
        assertThat(gate.isOpen.first()).isEqualTo(false)
        preferences.value = AppPreferences(syncConnection = SyncConnection.WIFI_AND_MOBILE_DATA)
        assertThat(gate.isOpen.first()).isEqualTo(true)
        awaitUploads(1)
    }

    @Test
    fun failedUploadIsTriedAgainLaterUnlessTheUserMustSignIn() = test {
        uploads.result = Result.Error(SyncError.DRIVE_UNAVAILABLE)
        uploads.isWaiting.value = true
        awaitUploads(1)
        awaitState(WorkInfo.State.ENQUEUED)
        uploads.isWaiting.value = false
        delay(200)
        work.cancelUniqueWork(SYNC_WORK).result.get()
        uploads.result = Result.Error(SyncError.SIGN_IN_REQUIRED)
        uploads.isWaiting.value = true
        awaitUploads(2)
        awaitState(WorkInfo.State.FAILED)
    }
}
