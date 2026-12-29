package com.thekalpeshpawar.documentscanner.core.sync.di

import com.thekalpeshpawar.documentscanner.core.data.SettingsRepository
import com.thekalpeshpawar.documentscanner.core.sync.ConnectionSyncGate
import com.thekalpeshpawar.documentscanner.core.sync.SyncGate
import okio.Path
import okio.Path.Companion.toOkioPath
import org.koin.android.ext.koin.androidContext
import org.koin.core.scope.Scope

internal actual fun Scope.downloadFolder(): Path = androidContext().cacheDir.resolve("downloads").toOkioPath()

internal actual fun Scope.syncGate(): SyncGate = ConnectionSyncGate(androidContext(), get<SettingsRepository>().appPreferences)
