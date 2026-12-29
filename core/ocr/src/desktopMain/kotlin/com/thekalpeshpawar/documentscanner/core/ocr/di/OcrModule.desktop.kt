package com.thekalpeshpawar.documentscanner.core.ocr.di

import com.thekalpeshpawar.documentscanner.core.common.AppDirectories
import com.thekalpeshpawar.documentscanner.core.ocr.OcrEngine
import com.thekalpeshpawar.documentscanner.core.ocr.TesseractOcrEngine
import org.koin.core.scope.Scope

internal actual fun Scope.ocrEngine(): OcrEngine = TesseractOcrEngine(get<AppDirectories>().data.resolve("ocr"))
