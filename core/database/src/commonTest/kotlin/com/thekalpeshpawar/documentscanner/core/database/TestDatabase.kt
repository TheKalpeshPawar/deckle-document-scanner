package com.thekalpeshpawar.documentscanner.core.database

import androidx.room3.RoomDatabase

/** Builder for an empty in-memory database. */
expect fun testDatabaseBuilder(): RoomDatabase.Builder<DocumentScannerDatabase>
