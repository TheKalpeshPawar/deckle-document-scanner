package com.thekalpeshpawar.documentscanner.core.data

import android.content.Context
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.thekalpeshpawar.documentscanner.core.database.DocumentScannerDatabase

actual fun testDatabaseBuilder(): RoomDatabase.Builder<DocumentScannerDatabase> =
    Room.inMemoryDatabaseBuilder<DocumentScannerDatabase>(ApplicationProvider.getApplicationContext<Context>())
