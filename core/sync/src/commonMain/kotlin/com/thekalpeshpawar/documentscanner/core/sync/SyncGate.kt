package com.thekalpeshpawar.documentscanner.core.sync

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapLatest

/** Tells whether documents may be synced over the connection that the device uses now. */
interface SyncGate {
    /** True when the user can choose the connections, because the device may use mobile data. */
    val isChoosable: Boolean

    /** True while syncing is allowed, also when there is no connection at all. */
    val isOpen: Flow<Boolean>
}

/** Allows syncing over every connection. */
internal object OpenSyncGate : SyncGate {
    override val isChoosable = false
    override val isOpen = flowOf(true)
}

/** Runs [work] while the gate is open; returns null when it is closed or closes before [work] is done. */
@OptIn(ExperimentalCoroutinesApi::class)
internal suspend fun <T : Any> SyncGate.whileOpen(work: suspend () -> T): T? =
    isOpen.distinctUntilChanged().mapLatest { isOpen -> if (isOpen) work() else null }.first()
