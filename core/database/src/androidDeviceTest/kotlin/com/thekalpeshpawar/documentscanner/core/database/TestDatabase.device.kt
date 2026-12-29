package com.thekalpeshpawar.documentscanner.core.database

import android.content.Context
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.test.core.app.ApplicationProvider

actual fun testDatabaseBuilder(): RoomDatabase.Builder<DocumentScannerDatabase> =
    Room.inMemoryDatabaseBuilder<DocumentScannerDatabase>(ApplicationProvider.getApplicationContext<Context>())
