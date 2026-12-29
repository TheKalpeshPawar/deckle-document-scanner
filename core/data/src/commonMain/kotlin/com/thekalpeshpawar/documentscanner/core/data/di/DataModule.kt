package com.thekalpeshpawar.documentscanner.core.data.di

import com.thekalpeshpawar.documentscanner.core.data.CloudEntryRepository
import com.thekalpeshpawar.documentscanner.core.data.DataStoreSettingsRepository
import com.thekalpeshpawar.documentscanner.core.data.DocumentRepository
import com.thekalpeshpawar.documentscanner.core.data.RoomCloudEntryRepository
import com.thekalpeshpawar.documentscanner.core.data.RoomDocumentRepository
import com.thekalpeshpawar.documentscanner.core.data.OcrRepository
import com.thekalpeshpawar.documentscanner.core.data.RoomOcrRepository
import com.thekalpeshpawar.documentscanner.core.data.RoomSearchRepository
import com.thekalpeshpawar.documentscanner.core.data.RoomSyncRepository
import com.thekalpeshpawar.documentscanner.core.data.SearchRepository
import com.thekalpeshpawar.documentscanner.core.data.SettingsRepository
import com.thekalpeshpawar.documentscanner.core.data.SyncRepository
import com.thekalpeshpawar.documentscanner.core.database.di.databaseModule
import com.thekalpeshpawar.documentscanner.core.datastore.di.datastoreModule
import com.thekalpeshpawar.documentscanner.core.image.storage.di.imageStorageModule
import kotlin.time.Clock
import org.koin.core.module.Module
import org.koin.dsl.module

/** Provides the repositories; it needs a `DispatcherProvider`, and `AppDirectories` on Desktop. */
val dataModule: Module = module {
    includes(databaseModule, datastoreModule, imageStorageModule)
    single<DocumentRepository> { RoomDocumentRepository(get(), get(), Clock.System, get()) }
    single<OcrRepository> { RoomOcrRepository(get()) }
    single<SyncRepository> { RoomSyncRepository(get(), get()) }
    single<SearchRepository> { RoomSearchRepository(get(), get()) }
    single<CloudEntryRepository> { RoomCloudEntryRepository(get()) }
    single<SettingsRepository> { DataStoreSettingsRepository(get()) }
}
