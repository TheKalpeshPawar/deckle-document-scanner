package com.thekalpeshpawar.documentscanner.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import okio.Path.Companion.toPath

internal const val PREFERENCES_FILE_NAME = "settings.preferences_pb"

/** Opens the preferences file at [path]; an unreadable file is replaced by an empty one. */
fun createPreferencesStore(path: () -> String): DataStore<Preferences> = PreferenceDataStoreFactory.createWithPath(
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
    produceFile = { path().toPath() },
)
