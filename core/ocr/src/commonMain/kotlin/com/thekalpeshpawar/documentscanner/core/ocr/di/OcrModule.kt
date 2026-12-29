package com.thekalpeshpawar.documentscanner.core.ocr.di

import com.thekalpeshpawar.documentscanner.core.ocr.OcrEngine
import com.thekalpeshpawar.documentscanner.core.ocr.OcrQueue
import kotlin.time.Clock
import org.koin.core.module.Module
import org.koin.core.scope.Scope
import org.koin.dsl.module

/** Provides the `OcrQueue`; it needs the data, imaging and processing modules, and `AppDirectories` on Desktop. */
val ocrModule: Module = module {
    single { ocrEngine() }
    single { OcrQueue(get(), get(), get(), get(), get(), Clock.System) }
}

/** The recognition of the platform. */
internal expect fun Scope.ocrEngine(): OcrEngine
