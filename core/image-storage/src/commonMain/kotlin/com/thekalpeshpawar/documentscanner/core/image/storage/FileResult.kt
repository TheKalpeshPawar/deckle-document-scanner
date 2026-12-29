package com.thekalpeshpawar.documentscanner.core.image.storage

import com.thekalpeshpawar.documentscanner.core.common.DataError
import com.thekalpeshpawar.documentscanner.core.common.Result
import okio.IOException

/** The result of [block], which works with files; a failure of the storage becomes an error. */
inline fun <T> fileResult(block: () -> Result<T, DataError.Local>): Result<T, DataError.Local> =
    try {
        block()
    } catch (exception: IOException) {
        val isFull = exception.message.orEmpty().contains("space", ignoreCase = true)
        Result.Error(if (isFull) DataError.Local.DISK_FULL else DataError.Local.UNKNOWN)
    }
