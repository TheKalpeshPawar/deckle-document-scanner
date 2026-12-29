package com.thekalpeshpawar.documentscanner.core.database

import android.content.Context
import androidx.room3.Room
import androidx.room3.RoomDatabase

/** Builder for the database in the app's private storage. */
fun databaseBuilder(context: Context): RoomDatabase.Builder<DocumentScannerDatabase> =
    Room.databaseBuilder<DocumentScannerDatabase>(
        context = context.applicationContext,
        name = context.getDatabasePath(DATABASE_FILE_NAME).absolutePath,
    )
