package com.thekalpeshpawar.documentscanner.core.image.storage.di

import com.thekalpeshpawar.documentscanner.core.common.AppDirectories
import com.thekalpeshpawar.documentscanner.core.image.storage.FilePageImageStore
import com.thekalpeshpawar.documentscanner.core.image.storage.PageImageStore
import okio.Path.Companion.toOkioPath
import org.koin.core.module.Module
import org.koin.dsl.module

actual val imageStorageModule: Module = module {
    single<PageImageStore> { FilePageImageStore(get<AppDirectories>().data.resolve("images").toOkioPath(), get()) }
}
