package com.thekalpeshpawar.documentscanner.core.database

import androidx.room3.Room
import androidx.room3.RoomDatabase

actual fun testDatabaseBuilder(): RoomDatabase.Builder<DocumentScannerDatabase> =
    Room.inMemoryDatabaseBuilder<DocumentScannerDatabase>()
