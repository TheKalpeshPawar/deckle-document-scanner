package com.thekalpeshpawar.documentscanner.core.export.di

import okio.Path
import okio.Path.Companion.toOkioPath
import org.koin.android.ext.koin.androidContext
import org.koin.core.scope.Scope

internal actual fun Scope.exportFolder(): Path = androidContext().cacheDir.resolve("exports").toOkioPath()
