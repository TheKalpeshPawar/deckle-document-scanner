package com.thekalpeshpawar.documentscanner.core.common

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

/** Coroutine dispatchers injected into classes that switch threads, replaceable in tests. */
interface DispatcherProvider {
    /** Dispatcher for UI work. */
    val main: CoroutineDispatcher

    /** Dispatcher for CPU-bound work such as image processing. */
    val default: CoroutineDispatcher

    /** Dispatcher for blocking file access. */
    val io: CoroutineDispatcher
}

/** The production [DispatcherProvider]. */
class DefaultDispatcherProvider : DispatcherProvider {
    override val main: CoroutineDispatcher = Dispatchers.Main
    override val default: CoroutineDispatcher = Dispatchers.Default
    override val io: CoroutineDispatcher = Dispatchers.IO
}
