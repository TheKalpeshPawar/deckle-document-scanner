package com.thekalpeshpawar.documentscanner.core.processing.di

import com.thekalpeshpawar.documentscanner.core.processing.MemoryGauge
import com.thekalpeshpawar.documentscanner.core.processing.limitsFor
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual val processingPlatformModule: Module = module {
    single { limitsFor(Runtime.getRuntime().availableProcessors()) }
    single { heapMemory() }
}

/** Reads the part of the Java heap that is not in use. */
private fun heapMemory(): MemoryGauge {
    val runtime = Runtime.getRuntime()
    return MemoryGauge { runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory()) }
}
