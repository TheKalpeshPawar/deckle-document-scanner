package com.thekalpeshpawar.documentscanner.core.export.di

import com.thekalpeshpawar.documentscanner.core.export.DocumentExporter
import com.thekalpeshpawar.documentscanner.core.export.FileDocumentExporter
import kotlin.time.Clock
import okio.Path
import org.koin.core.module.Module
import org.koin.core.scope.Scope
import org.koin.dsl.module

/** Provides the `DocumentExporter`; it needs the imaging and processing modules, and `AppDirectories` on Desktop. */
val exportModule: Module = module {
    single<DocumentExporter> { FileDocumentExporter(get(), get(), get(), get(), Clock.System, exportFolder()) }
}

/** Private folder for exported files that wait to be saved or shared. */
internal expect fun Scope.exportFolder(): Path
