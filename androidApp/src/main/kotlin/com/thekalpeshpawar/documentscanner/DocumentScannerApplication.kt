package com.thekalpeshpawar.documentscanner

import android.app.Application
import com.thekalpeshpawar.documentscanner.core.common.AppVersion
import com.thekalpeshpawar.documentscanner.core.data.SettingsRepository
import com.thekalpeshpawar.documentscanner.core.ocr.keepRecognizingInBackground
import com.thekalpeshpawar.documentscanner.core.sync.DriveSync
import com.thekalpeshpawar.documentscanner.core.sync.keepUploadingInBackground
import com.thekalpeshpawar.documentscanner.di.initKoin
import com.thekalpeshpawar.documentscanner.feature.conflict.notifyAboutConflicts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.android.ext.android.getKoin
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

/** Android application: starts Koin and the crash reports the user allowed, and loads the native imaging library. */
class DocumentScannerApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        initKoin {
            androidContext(this@DocumentScannerApplication)
            modules(
                module {
                    single { AppVersion("${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})") }
                    single<CrashReporter> { SentryCrashReporter(androidContext()) }
                },
            )
        }
        startCrashReporting()
        loadNativeLibraries()
        startTextRecognition()
        startSync()
        val koin = getKoin()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        scope.launch { keepRecognizingInBackground(this@DocumentScannerApplication, koin.get()) }
        scope.launch { keepUploadingInBackground(this@DocumentScannerApplication, koin.get(), koin.get<SettingsRepository>().appPreferences) }
        scope.launch { notifyAboutConflicts(this@DocumentScannerApplication, koin.get<DriveSync>().conflicts) }
    }
}
