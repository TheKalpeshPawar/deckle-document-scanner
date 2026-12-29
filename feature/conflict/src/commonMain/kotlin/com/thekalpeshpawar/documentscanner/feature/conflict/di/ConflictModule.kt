package com.thekalpeshpawar.documentscanner.feature.conflict.di

import com.thekalpeshpawar.documentscanner.feature.conflict.ConflictViewModel
import kotlinx.datetime.TimeZone
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Provides the prompt for conflicts; it needs the sync module. */
val conflictModule: Module = module { viewModel { ConflictViewModel(get(), TimeZone::currentSystemDefault) } }
