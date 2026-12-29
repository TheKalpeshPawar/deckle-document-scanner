package com.thekalpeshpawar.documentscanner.core.sync.di

import com.thekalpeshpawar.documentscanner.core.common.AppDirectories
import com.thekalpeshpawar.documentscanner.core.sync.OpenSyncGate
import com.thekalpeshpawar.documentscanner.core.sync.SyncGate
import okio.Path
import okio.Path.Companion.toOkioPath
import org.koin.core.scope.Scope

internal actual fun Scope.downloadFolder(): Path = get<AppDirectories>().data.resolve("downloads").toOkioPath()

internal actual fun Scope.syncGate(): SyncGate = OpenSyncGate
