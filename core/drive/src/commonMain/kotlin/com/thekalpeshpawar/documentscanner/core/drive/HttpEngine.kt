package com.thekalpeshpawar.documentscanner.core.drive

import io.ktor.client.engine.HttpClientEngine

/** Creates the network engine of this platform. */
internal expect fun httpEngine(): HttpClientEngine
