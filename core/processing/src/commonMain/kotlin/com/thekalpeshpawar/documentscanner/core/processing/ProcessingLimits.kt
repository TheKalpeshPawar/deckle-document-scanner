package com.thekalpeshpawar.documentscanner.core.processing

/** Largest number of tasks that run at the same time. */
data class ProcessingLimits(
    /** Limit for all tasks together. */
    val tasks: Int,
    /** Limit for tasks on full-size pages. */
    val fullSizePages: Int = tasks,
)

/** Limits for a device with [cores] CPU cores, which leave one core free, and at most [maxFullSizePages] full-size pages. */
internal fun limitsFor(cores: Int, maxFullSizePages: Int = Int.MAX_VALUE): ProcessingLimits {
    val tasks = (cores - 1).coerceAtLeast(1)
    return ProcessingLimits(tasks, minOf(tasks, maxFullSizePages))
}

/** Reads how much memory is free for processing. */
fun interface MemoryGauge {
    /** Bytes that can be allocated now. */
    fun availableBytes(): Long
}
