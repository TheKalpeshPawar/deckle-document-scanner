package com.thekalpeshpawar.documentscanner.core.data

import androidx.room3.RoomDatabase
import com.thekalpeshpawar.documentscanner.core.database.DocumentScannerDatabase

actual fun testDatabaseBuilder(): RoomDatabase.Builder<DocumentScannerDatabase> =
    error("Database tests run on Desktop or on an Android device")
