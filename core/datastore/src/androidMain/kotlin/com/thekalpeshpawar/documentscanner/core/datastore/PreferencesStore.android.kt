package com.thekalpeshpawar.documentscanner.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences

/** Opens the preferences file in the app's private storage. */
fun createPreferencesStore(context: Context): DataStore<Preferences> =
    createPreferencesStore { context.filesDir.resolve(PREFERENCES_FILE_NAME).absolutePath }
