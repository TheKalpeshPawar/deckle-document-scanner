package com.thekalpeshpawar.documentscanner.core.processing.di

import android.app.ActivityManager
import android.content.Context
import com.thekalpeshpawar.documentscanner.core.processing.MemoryGauge
import com.thekalpeshpawar.documentscanner.core.processing.limitsFor
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module

/** Largest number of full-size pages processed at once on Android. */
private const val MAX_FULL_SIZE_PAGES = 2

internal actual val processingPlatformModule: Module = module {
    single { limitsFor(Runtime.getRuntime().availableProcessors(), MAX_FULL_SIZE_PAGES) }
    single { systemMemory(androidContext()) }
}

/** Reads the free memory of the whole device, where Android keeps the pixels of bitmaps. */
private fun systemMemory(context: Context): MemoryGauge {
    val activityManager = context.getSystemService(ActivityManager::class.java)
    return MemoryGauge { ActivityManager.MemoryInfo().also(activityManager::getMemoryInfo).availMem }
}
