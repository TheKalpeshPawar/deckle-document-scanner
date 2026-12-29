package com.thekalpeshpawar.documentscanner.core.database

import androidx.room3.RoomDatabase

actual fun testDatabaseBuilder(): RoomDatabase.Builder<DocumentScannerDatabase> =
    error("Database tests run on Desktop or on an Android device")
