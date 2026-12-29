package com.thekalpeshpawar.documentscanner.di

import com.thekalpeshpawar.documentscanner.core.common.DefaultDispatcherProvider
import com.thekalpeshpawar.documentscanner.core.common.DispatcherProvider
import com.thekalpeshpawar.documentscanner.core.data.di.dataModule
import com.thekalpeshpawar.documentscanner.core.drive.di.driveModule
import com.thekalpeshpawar.documentscanner.core.export.di.exportModule
import com.thekalpeshpawar.documentscanner.core.imaging.di.imagingModule
import com.thekalpeshpawar.documentscanner.core.ocr.di.ocrModule
import com.thekalpeshpawar.documentscanner.core.processing.di.processingModule
import com.thekalpeshpawar.documentscanner.core.sync.di.syncModule
import com.thekalpeshpawar.documentscanner.feature.conflict.di.conflictModule
import com.thekalpeshpawar.documentscanner.feature.crop.di.cropModule
import com.thekalpeshpawar.documentscanner.feature.editor.di.editorModule
import com.thekalpeshpawar.documentscanner.feature.export.di.exportShareModule
import com.thekalpeshpawar.documentscanner.feature.library.di.libraryModule
import com.thekalpeshpawar.documentscanner.feature.scan.di.scanModule
import com.thekalpeshpawar.documentscanner.feature.search.di.searchModule
import com.thekalpeshpawar.documentscanner.feature.settings.di.settingsModule
import org.koin.core.context.startKoin
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.module

/** Bindings shared by every platform. */
val appModule = module {
    single<DispatcherProvider> { DefaultDispatcherProvider() }
}

/** Starts Koin with the shared modules; [config] adds platform setup such as the Android context. */
fun initKoin(config: KoinAppDeclaration? = null) {
    startKoin {
        config?.invoke(this)
        modules(
            appModule,
            dataModule,
            driveModule,
            exportModule,
            imagingModule,
            ocrModule,
            processingModule,
            syncModule,
            scanModule,
            conflictModule,
            cropModule,
            editorModule,
            exportShareModule,
            libraryModule,
            searchModule,
            settingsModule,
        )
    }
}
