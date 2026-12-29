package com.thekalpeshpawar.documentscanner.core.sync.di

import com.thekalpeshpawar.documentscanner.core.sync.DriveSync
import com.thekalpeshpawar.documentscanner.core.sync.EngineDriveSync
import com.thekalpeshpawar.documentscanner.core.sync.PendingUploads
import com.thekalpeshpawar.documentscanner.core.sync.SyncEngine
import com.thekalpeshpawar.documentscanner.core.sync.SyncGate
import com.thekalpeshpawar.documentscanner.core.sync.SyncRunner
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okio.Path
import org.koin.core.module.Module
import org.koin.core.scope.Scope
import org.koin.dsl.module

/** Provides the sync; it needs the data, Drive and export modules, and `AppDirectories` on Desktop. */
val syncModule: Module = module {
    single { SyncEngine(get(), get(), get(), get(), get(), get(), get(), get(), Clock.System, downloadFolder()) }
    single { syncGate() }
    single { SyncRunner(get(), get(), get(), get(), get()) }
    single<PendingUploads> { get<SyncRunner>() }
    single<DriveSync> { EngineDriveSync(get(), get(), get(), get(), get(), get(), CoroutineScope(SupervisorJob() + Dispatchers.Default)) }
}

/** Private folder for files that are being downloaded. */
internal expect fun Scope.downloadFolder(): Path

/** Decides over which connections this platform syncs. */
internal expect fun Scope.syncGate(): SyncGate
