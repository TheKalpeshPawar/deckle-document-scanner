package com.thekalpeshpawar.documentscanner.core.data

import androidx.room3.RoomDatabase
import com.thekalpeshpawar.documentscanner.core.database.DocumentScannerDatabase

/** Builder for an empty in-memory database. */
expect fun testDatabaseBuilder(): RoomDatabase.Builder<DocumentScannerDatabase>
