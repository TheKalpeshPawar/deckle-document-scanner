package com.thekalpeshpawar.documentscanner.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.thekalpeshpawar.documentscanner.core.common.AppDirectories

/** Opens the preferences file in the config folder of [directories]. */
fun createPreferencesStore(directories: AppDirectories): DataStore<Preferences> =
    createPreferencesStore { directories.config.apply { mkdirs() }.resolve(PREFERENCES_FILE_NAME).absolutePath }
