package com.thekalpeshpawar.documentscanner.core.export.di

import com.thekalpeshpawar.documentscanner.core.common.AppDirectories
import okio.Path
import okio.Path.Companion.toOkioPath
import org.koin.core.scope.Scope

internal actual fun Scope.exportFolder(): Path = get<AppDirectories>().data.resolve("exports").toOkioPath()
