package com.thekalpeshpawar.documentscanner.core.data

import androidx.sqlite.SQLiteException
import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.Result

/** Runs a database call and turns its failure into a [DataError.Local]. */
internal suspend fun <T> localResult(block: suspend () -> Result<T, DataError.Local>): Result<T, DataError.Local> = try {
    block()
} catch (exception: SQLiteException) {
    val isFull = exception.message.orEmpty().contains("disk is full", ignoreCase = true)
    Result.Error(if (isFull) DataError.Local.DISK_FULL else DataError.Local.UNKNOWN)
}
