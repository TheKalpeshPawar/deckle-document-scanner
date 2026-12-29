package com.thekalpeshpawar.documentscanner.core.ocr.di

import com.thekalpeshpawar.documentscanner.core.ocr.MlKitOcrEngine
import com.thekalpeshpawar.documentscanner.core.ocr.OcrEngine
import org.koin.core.scope.Scope

internal actual fun Scope.ocrEngine(): OcrEngine = MlKitOcrEngine()
