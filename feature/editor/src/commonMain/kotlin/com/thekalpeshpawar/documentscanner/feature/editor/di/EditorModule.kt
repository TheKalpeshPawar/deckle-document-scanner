package com.thekalpeshpawar.documentscanner.feature.editor.di

import com.thekalpeshpawar.documentscanner.feature.editor.EditorPreviews
import com.thekalpeshpawar.documentscanner.feature.editor.EditorViewModel
import com.thekalpeshpawar.documentscanner.feature.editor.StoredEditorPreviews
import kotlin.time.Clock
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Provides the document editor; it needs the data and imaging modules. */
val editorModule: Module = module {
    factory<EditorPreviews> { StoredEditorPreviews(get(), get()) }
    viewModel { EditorViewModel(get(), get(), get(), Clock.System, get()) }
}
