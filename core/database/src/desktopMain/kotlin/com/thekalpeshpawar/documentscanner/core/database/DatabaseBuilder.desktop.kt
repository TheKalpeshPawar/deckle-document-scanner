package com.thekalpeshpawar.documentscanner.core.database

import androidx.room3.Room
import androidx.room3.RoomDatabase
import com.thekalpeshpawar.documentscanner.core.common.AppDirectories

/** Builder for the database in the data folder of [directories]. */
fun databaseBuilder(directories: AppDirectories): RoomDatabase.Builder<DocumentScannerDatabase> =
    Room.databaseBuilder<DocumentScannerDatabase>(name = directories.data.apply { mkdirs() }.resolve(DATABASE_FILE_NAME).absolutePath)
