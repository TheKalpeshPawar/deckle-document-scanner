package com.thekalpeshpawar.documentscanner

import com.thekalpeshpawar.documentscanner.core.common.appLogger
import com.thekalpeshpawar.documentscanner.core.imaging.loadOpenCv
import com.thekalpeshpawar.documentscanner.core.ocr.OcrQueue
import com.thekalpeshpawar.documentscanner.core.sync.SyncRunner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.mp.KoinPlatform

/** Work that runs as long as the app. */
private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

/** Follows the user's consent to crash reports with the `CrashReporter` of the platform while the app runs. */
fun startCrashReporting() {
    val koin = KoinPlatform.getKoin()
    appScope.launch { followConsent(koin.get(), koin.get()) }
}

/** Uploads changed documents whose sync is on while the app runs. */
fun startSync() {
    appScope.launch { KoinPlatform.getKoin().get<SyncRunner>().run() }
}

/** Recognises the text of waiting pages while the app runs; the native libraries must be loaded. */
fun startTextRecognition() {
    appScope.launch { KoinPlatform.getKoin().get<OcrQueue>().run() }
}

/** Loads the native imaging library at app start and logs its version. */
fun loadNativeLibraries() {
    val version = loadOpenCv()
    appLogger("Startup").i { "OpenCV $version loaded" }
}
