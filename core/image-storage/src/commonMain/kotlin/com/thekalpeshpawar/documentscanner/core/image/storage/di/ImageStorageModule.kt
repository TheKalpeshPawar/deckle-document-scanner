package com.thekalpeshpawar.documentscanner.core.image.storage.di

import org.koin.core.module.Module

/** Provides the `PageImageStore`; it needs a `DispatcherProvider`, and `AppDirectories` on Desktop. */
expect val imageStorageModule: Module
